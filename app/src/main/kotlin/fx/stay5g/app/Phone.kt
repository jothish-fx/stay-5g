package fx.stay5g.app

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import fx.stay5g.network.Connection
import fx.stay5g.network.NetworkMode
import fx.stay5g.network.PhoneConnection
import fx.stay5g.network.RestoreStore
import fx.stay5g.network.Shell
import fx.stay5g.network.Sim
import fx.stay5g.network.SwitchResult
import fx.stay5g.network.activeSims
import fx.stay5g.network.adb.OwnShell
import fx.stay5g.network.adb.Pairing
import fx.stay5g.network.canReadPhone
import fx.stay5g.network.openHiddenScreen
import fx.stay5g.network.selfhost.SelfHostedShell
import fx.stay5g.network.selfhost.ServerState
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Longer than the restore timer. The phone can refuse to switch back for a while, such as during a call. */
val USUALLY_UNDONE_AFTER = 35.seconds

/** Everything the screens need from the phone. */
interface Phone {
    /** Whether the self-hosted privileged server is paired and bound (one-tap), needs setup, or isn't supported. */
    val server: StateFlow<ServerState>

    /** Whether this version of Android lets the app pair with its own phone. */
    val canPair: Boolean

    /** Whether the key from a setup is kept, so the server can start again without a code. */
    val hasKey: StateFlow<Boolean>

    /** As [hasKey], but read now: a process that has only just started may not have read it yet. */
    suspend fun keepsKey(): Boolean

    /** How the latest try to start it again ended. Null until one has. */
    val lastReArm: StateFlow<Pairing?>

    /** Pairs with this phone over wireless debugging and leaves the privileged server running. */
    suspend fun setUpWithCode(code: String): Pairing

    /** Starts the server again with the key kept from setup, unless it is alive. Never pairs. True when it runs. */
    suspend fun reArm(): Boolean

    /** Turns wireless debugging back off. Bank apps can refuse to open while it is on. */
    fun turnDebuggingOff()

    fun canRead(): Boolean
    fun sims(): List<Sim>
    fun connection(slot: Int): Flow<Connection>
    fun weak5g(slot: Int): Flow<Boolean>

    fun isInCall(): Boolean
    fun isLocked(): Boolean

    /** False in airplane mode and without that SIM, when having no service means nothing. */
    fun canSearch(slot: Int): Boolean

    /** Waits, and keeps the phone awake for it and for a moment after. Otherwise the time stands still while it sleeps. */
    suspend fun waitAwake(time: Duration)

    /** The SIM that mobile data goes through. */
    fun dataSlot(): Int

    /** Null when it can't be read. */
    suspend fun isFiveGOnly(slot: Int): Boolean?
    /** Whether an unconfirmed switch is still going to be undone. Null when it can't be read. */
    suspend fun willSwitchBack(slot: Int): Boolean?
    suspend fun stayOn5g(slot: Int): SwitchResult
    suspend fun automatic(slot: Int): SwitchResult

    /** Whether the phone itself blocks 5G to save battery. Null when it can't be read. */
    suspend fun is5gBlocked(slot: Int): Boolean?

    /** Lifts that block until battery saver turns on again. False when it stays, null when the server can't be reached. */
    suspend fun allow5g(slot: Int): Boolean?

    /** Whether calls may use 5G, which the phone's own settings can hide. Null when it can't be read. */
    suspend fun callsOver5g(slot: Int): Boolean?

    /** Whether it is on afterwards. Null when the server can't be reached. */
    suspend fun setCallsOver5g(slot: Int, on: Boolean): Boolean?

    /** False when this phone has none. */
    fun openHiddenScreen(): Boolean
}

/**
 * Calls [reconnect] only when no server reports in. A live one pushes its binder to a fresh app process just every
 * 5 seconds, so a new app waits for that before starting a second one. One at a time, so that two of them can't both
 * find none and start two.
 */
internal suspend fun reArmUnlessAlive(server: StateFlow<ServerState>, lock: Mutex, reconnect: suspend () -> Pairing): Boolean =
    lock.withLock { withTimeoutOrNull(6.seconds) { server.first { it == ServerState.Ready } } != null || reconnect() == Pairing.Done }

/** Without Wi-Fi, adbd has no port whatever the settings say, so it waits for Wi-Fi rather than blame them. */
internal suspend fun reconnectOrWaitForWifi(reconnect: suspend () -> Pairing, hasWifi: () -> Boolean, waitForWifi: () -> Unit): Pairing {
    val result = reconnect()
    if (result != Pairing.DebuggingOff || hasWifi()) return result
    waitForWifi()
    return Pairing.NoWifi
}

// adb_enabled goes last: stopping adbd kills the helper that runs these, so anything after it would be lost.
internal const val TURN_DEBUGGING_OFF =
    "settings put global development_settings_enabled 0; settings put global adb_wifi_enabled 0; settings put global adb_enabled 0"

/**
 * For a setup only, never a re-arm, so that whoever switches the limit back on isn't overruled. Without it Android drops
 * the key a week after pairing, however often it is used. A phone that refuses this still gets its server.
 */
internal suspend fun setUpThrough(paired: Shell, start: suspend (Shell) -> Boolean): Boolean {
    if (!start(paired)) return false
    // Android's own "Disable adb authorization timeout". Last, so that a setup that fails changes nothing.
    paired.run("settings put global adb_allowed_connection_time 0")
    return true
}

/** How an earlier try ended says nothing about a server that runs now. */
internal suspend fun forgetReArmWhenReady(server: StateFlow<ServerState>, lastReArm: MutableStateFlow<Pairing?>): Nothing =
    server.collect { if (it == ServerState.Ready) lastReArm.value = null }

/** Launches the detached server through the just-paired shell, then waits for it to hand its binder back. */
internal suspend fun startServer(paired: Shell, command: String, server: StateFlow<ServerState>): Boolean {
    paired.run(command) ?: return false
    repeat(16) {
        if (server.value == ServerState.Ready) return true
        delay(500)
    }
    return server.value == ServerState.Ready
}

class RealPhone(private val context: Context, store: RestoreStore) : Phone {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val shell = SelfHostedShell(context, scope)
    private val ownShell = OwnShell.ofThisPhone()
    private val connection = PhoneConnection(context)
    private val mode = NetworkMode(shell, store, connection::isInCall, connection::isOnStandalone5g)

    override val server = shell.state

    override val hasKey = MutableStateFlow(false)
    override val lastReArm = MutableStateFlow<Pairing?>(null)

    init {
        scope.launch { readKey() }
        scope.launch { forgetReArmWhenReady(server, lastReArm) }
    }

    /** Not read while pairing, because the key is made before the code has proven right. */
    private suspend fun readKey() {
        hasKey.value = ownShell?.hasKey() == true
    }

    private val reArming = Mutex()

    override suspend fun keepsKey() = ownShell?.hasKey() == true

    override val canPair = ownShell != null
    override suspend fun setUpWithCode(code: String): Pairing {
        val result = ownShell?.borrow(code) { setUpThrough(it, ::start) } ?: Pairing.Failed
        if (result == Pairing.Done) lastReArm.value = result
        readKey()
        return result
    }

    override suspend fun reArm() = reArmUnlessAlive(server, reArming) {
        // Not kept when the server reported in meanwhile.
        reconnectOrWaitForWifi({ ownShell?.reconnect(::start) ?: Pairing.Failed }, context::hasWifi, context::reArmWhenWifi)
            .also { if (server.value != ServerState.Ready) lastReArm.value = it }
    }

    private suspend fun start(paired: Shell) = startServer(paired, shell.launchCommand(), server)

    override fun turnDebuggingOff() {
        // The server is the only thing here with the privilege to do it, so it runs the change.
        scope.launch { shell.run(TURN_DEBUGGING_OFF) }
    }

    override fun canRead() = canReadPhone(context)
    override fun sims() = activeSims(context)
    override fun connection(slot: Int) = connection.observe(slot)
    override fun weak5g(slot: Int) = connection.weak5g(slot)
    override fun isInCall() = connection.isInCall()
    override fun dataSlot() = fx.stay5g.network.dataSlot()

    override suspend fun isFiveGOnly(slot: Int) = mode.read(slot)?.isFiveGOnly
    override suspend fun willSwitchBack(slot: Int) = mode.timerIsRunning(slot)
    override suspend fun automatic(slot: Int) = mode.automatic(slot)

    override suspend fun is5gBlocked(slot: Int) = shell.batteryRule(slot)?.allows5g?.not()

    override suspend fun allow5g(slot: Int): Boolean? {
        val rule = shell.batteryRule(slot) ?: return null
        shell.setBatteryRule(slot, rule.with5g()) ?: return null
        // The answer also says no when the modem refuses the user's own setting, so the rule is read again.
        return shell.batteryRule(slot)?.allows5g
    }

    override suspend fun callsOver5g(slot: Int) = shell.callsOver5g(slot)

    override suspend fun setCallsOver5g(slot: Int, on: Boolean): Boolean? {
        shell.setCallsOver5g(slot, on) ?: return null
        // Phones can accept this and still ignore it, so it is read again.
        return shell.callsOver5g(slot)
    }

    /** Keeps the phone awake, because the restore timer stands still while it sleeps. */
    override suspend fun stayOn5g(slot: Int): SwitchResult {
        val awake = stayAwake(USUALLY_UNDONE_AFTER)
        // After losing control, or when stopped halfway, the timer may still have to run, so the lock ends by itself.
        return mode.stayOn5g(slot).also { if (it != SwitchResult.LostControl) awake.release() }
    }

    override fun openHiddenScreen() = openHiddenScreen(context)

    override fun canSearch(slot: Int) = sims().any { it.slot == slot } &&
        Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 0

    override suspend fun waitAwake(time: Duration) {
        val awake = stayAwake(time + 20.seconds)
        try {
            delay(time)
        } catch (e: CancellationException) {
            awake.release()
            throw e
        }
    }

    private fun stayAwake(atMost: Duration) = context.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "stay5g:check")
        .apply {
            setReferenceCounted(false)
            acquire(atMost.inWholeMilliseconds)
        }

    override fun isLocked() = context.getSystemService(KeyguardManager::class.java).isKeyguardLocked ||
        !context.getSystemService(PowerManager::class.java).isInteractive
}
