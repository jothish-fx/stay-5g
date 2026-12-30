package fx.stay5g.network.adb

import android.net.ssl.SSLSockets
import android.os.Build
import fx.stay5g.network.Shell
import fx.stay5g.network.ShellResult
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.ProviderException
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import javax.net.ssl.SSLSocket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

enum class Pairing {
    Done,

    /** It paired, but the phone refused what that was for. */
    Refused,

    /** The dialog stays open, so the person can try again. */
    WrongCode,

    /** The dialog with the code has been closed. Android listens only while it is open. */
    CodeGone,

    /** Nothing of adb was found on this phone. */
    DebuggingOff,

    /** A kept key found nothing of adb, and there is no Wi-Fi for it to listen on. */
    NoWifi,

    /** This phone can't make the key for it, or a kept key didn't work. */
    Failed,
}

/**
 * Android's shell on this very phone, without a computer.
 *
 * Android's "Wireless debugging" lets a computer in after a six-digit code. This app takes the computer's place, from
 * the phone itself. Nothing leaves the phone.
 */
class OwnShell internal constructor(
    private val makeKey: () -> AdbKey,
    private val exportKey: (SSLSocket) -> ByteArray,
    private val openPorts: () -> List<Int>,
    private val loadKey: () -> AdbKey? = AdbKey::load,
) {
    /**
     * Pairs with [code] and lends the shell to [use], which says whether it worked out. The key is kept only if it
     * did, and is gone otherwise.
     *
     * Call it from a foreground service: Android can cut the connections of an app in the background, even these.
     */
    suspend fun borrow(code: String, use: suspend (Shell) -> Boolean): Pairing = withContext(Dispatchers.IO) {
        val digits = code.filterNot(Char::isWhitespace)
        if (!SIX_DIGITS.matches(digits)) return@withContext Pairing.WrongCode
        val (adb, others) = openPorts().partition(::isAdb)
        if (adb.isEmpty()) return@withContext Pairing.DebuggingOff
        if (others.isEmpty()) return@withContext Pairing.CodeGone

        val key = try {
            makeKey()
        } catch (_: GeneralSecurityException) {
            return@withContext Pairing.Failed
        } catch (_: ProviderException) {
            return@withContext Pairing.Failed
        }
        var keep = false
        try {
            // All at once, because one that never answers would hold up the rest.
            val answers = others.map { port -> async { tryPairing(port, digits, key) } }.awaitAll()
            when {
                true in answers -> {
                    keep = use(shellOn(adb, key))
                    if (keep) Pairing.Done else Pairing.Refused
                }
                false in answers -> Pairing.WrongCode
                else -> Pairing.CodeGone
            }
        } finally {
            if (!keep) withContext(NonCancellable) { key.forget() }
        }
    }

    /** Whether a key from [borrow] is kept. */
    suspend fun hasKey() = withContext(Dispatchers.IO) { keptKey() != null }

    /** Any keystore fault counts as no key. This runs unattended at app start, so it must not throw. */
    private fun keptKey() = try {
        loadKey()
    } catch (_: Exception) {
        null
    }

    /**
     * Lends the shell to [use] with the key kept from [borrow], so no code is needed. [Pairing.Failed] means there is
     * no key, or it didn't work out: pair again. The key is never made or forgotten here.
     */
    suspend fun reconnect(use: suspend (Shell) -> Boolean): Pairing = withContext(Dispatchers.IO) {
        val key = keptKey() ?: return@withContext Pairing.Failed
        val adb = openPorts().filter(::isAdb)
        if (adb.isEmpty()) return@withContext Pairing.DebuggingOff
        // Nobody asked for this run, so a key that breaks while signing must not crash the app.
        try {
            if (use(shellOn(adb, key))) Pairing.Done else Pairing.Failed
        } catch (_: GeneralSecurityException) {
            Pairing.Failed
        } catch (_: ProviderException) {
            Pairing.Failed
        }
    }

    private fun shellOn(adb: List<Int>, key: AdbKey) =
        Shell { command -> adb.firstNotNullOfOrNull { port -> run(port, command, key) } }

    /** Null when the port belongs to something else. */
    private fun tryPairing(port: Int, code: String, key: AdbKey): Boolean? = try {
        pair(port, code, key, exportKey)
    } catch (_: IOException) {
        null
    }

    /** Android saves a new key a moment after pairing, so the first try can come too early. */
    private suspend fun run(port: Int, command: String, key: AdbKey): ShellResult? {
        repeat(TRIES) {
            try {
                return runOnAdb(port, command, key)
            } catch (_: IOException) {
                delay(300)
            }
        }
        return null
    }

    companion object {
        private val SIX_DIGITS = Regex("[0-9]{6}")
        private const val TRIES = 4

        /** Android takes a free port from this range, and shows it only as text on the screen. */
        private val ADB_PORTS = 32768..60999

        /** Null before Android 12, which doesn't let an app tie the code to the connection. */
        fun ofThisPhone(): OwnShell? = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) null else OwnShell(
            makeKey = AdbKey::create,
            exportKey = { SSLSockets.exportKeyingMaterial(it, "adb-label\u0000", null, 64) ?: throw IOException("No key") },
            openPorts = { openPorts(ADB_PORTS) },
        )
    }
}

/** Asks for each port whether something listens. The announcement over Wi-Fi would need one more permission. */
internal fun openPorts(range: IntRange): List<Int> {
    val workers = Executors.newFixedThreadPool(16)
    try {
        return workers.invokeAll(range.chunked(500) { ports -> ports.toList() }.map { ports -> Callable { ports.filter(::isOpen) } })
            .flatMap { it.get() }
    } finally {
        workers.shutdownNow()
    }
}

private fun isOpen(port: Int) = try {
    connectToThisPhone(port).close()
    true
} catch (_: IOException) {
    false
}
