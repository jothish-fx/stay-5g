package fx.stay5g.network.adb

import fx.stay5g.network.Shell
import fx.stay5g.network.ShellResult
import java.security.KeyException
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.security.ProviderException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OwnShellTest {
    private val adbd = FakeAdbd(code = "123456")
    private var forgotten = 0
    private var ports: List<Int> = listOf(adbd.pairingPort, adbd.connectPort)
    private val shell = OwnShell(makeKey = { testKey { forgotten++ } }, exportKey = ::exportTestKey, openPorts = { ports })

    @After
    fun close() = adbd.close()

    @Test
    fun aKeystoreThatCannotBeReadCountsAsNoKey() {
        val broken = OwnShell(makeKey = { error("unused") }, exportKey = ::exportTestKey, openPorts = { ports }, loadKey = { throw IOException() })

        runBlocking {
            assertFalse(broken.hasKey())
            assertEquals(Pairing.Failed, broken.reconnect { error("must not run") })
        }
    }

    @Test
    fun runsACommandAfterPairing() {
        adbd.answer = { "granted\n|3\n" }
        var result: ShellResult? = null

        assertEquals(Pairing.Done, borrow("123456") { result = it.run("pm grant") })

        assertEquals("granted", result?.output?.trim())
        assertEquals(3, result?.exitCode)
        assertEquals(listOf("(pm grant); echo \"|\$?\""), adbd.commands)
        assertEquals("the name in Android's list of paired devices", listOf("Stay-5G"), adbd.pairedNames)
    }

    @Test
    fun runsManyCommandsInOneGo() {
        adbd.answer = { "|0" }

        borrow("123456") { shell -> repeat(3) { shell.run("$it") } }

        assertEquals(3, adbd.commands.size)
    }

    @Test
    fun saysWhenTheCodeIsWrong() {
        assertEquals(Pairing.WrongCode, borrow("654321") { error("must not run") })
        assertTrue(adbd.pairedNames.isEmpty())
    }

    @Test
    fun theSameDialogTakesAnotherTry() {
        borrow("654321")

        assertEquals(Pairing.Done, borrow("123456"))
    }

    @Test
    fun aCodeThatIsNotSixDigitsIsNotEvenTried() {
        ports = emptyList()

        listOf("", "12345", "1234567", "12345a", "١٢٣٤٥٦").forEach { assertEquals(it, Pairing.WrongCode, borrow(it)) }
    }

    @Test
    fun aCodeTypedWithSpacesIsFine() {
        assertEquals(Pairing.Done, borrow(" 123 456 "))
    }

    @Test
    fun saysWhenTheCodeIsNoLongerOnTheScreen() {
        adbd.closeDialog()
        ports = listOf(adbd.connectPort)

        assertEquals(Pairing.CodeGone, borrow("123456"))
    }

    @Test
    fun saysWhenWirelessDebuggingIsOff() {
        ports = emptyList()

        assertEquals(Pairing.DebuggingOff, borrow("123456"))
    }

    @Test
    fun portsOfOtherAppsDoNoHarm() {
        val silent = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val closed = ServerSocket(0).run { close(); localPort }
        ports = listOf(silent.localPort, closed) + ports

        silent.use { assertEquals(Pairing.Done, borrow("123456")) }
    }

    @Test
    fun waitsUntilThePhoneHasSavedTheKey() {
        adbd.answer = { "|0" }
        adbd.refusesFirst = 1
        var result: ShellResult? = null

        borrow("123456") { result = it.run("id") }

        assertEquals(0, result?.exitCode)
    }

    @Test
    fun aShellThatIsGoneGivesNothing() {
        var result: ShellResult? = ShellResult(0, "")

        borrow("123456") {
            adbd.close()
            result = it.run("id")
        }

        assertNull(result)
    }

    @Test
    fun successfulBorrowKeepsKey() {
        borrow("123456")

        assertEquals(0, forgotten)
    }

    @Test
    fun failedBorrowForgetsKey() {
        runBlocking { shell.borrow("123456") { false } }

        assertEquals(1, forgotten)
    }

    @Test
    fun forgetsTheKeyWhenPairingOrItsUseFails() {
        borrow("654321")
        assertEquals(1, forgotten)
        assertThrows(IllegalStateException::class.java) { borrow("123456") { error("something went wrong") } }
        assertEquals(2, forgotten)
    }

    /** Some makers keep Android's shell from giving permissions. */
    @Test
    fun saysWhenThePhoneRefusesWhatItWasPairedFor() {
        assertEquals(Pairing.Refused, runBlocking { shell.borrow("123456") { false } })
    }

    @Test
    fun reconnectRunsWithoutPairing() {
        adbd.answer = { "|0" }
        borrow("123456")
        var result: ShellResult? = null

        val done = runBlocking {
            rearm { testKey { forgotten++ } }.reconnect {
                result = it.run("x")
                result != null
            }
        }

        assertEquals(Pairing.Done, done)
        assertEquals(0, result?.exitCode)
        assertEquals(listOf("(x); echo \"|\$?\""), adbd.commands)
        assertEquals("only the first setup paired", 1, adbd.pairedNames.size)
        assertEquals(0, forgotten)
    }

    @Test
    fun reconnectDebuggingOff() {
        ports = emptyList()

        assertEquals(Pairing.DebuggingOff, runBlocking { rearm { testKey { forgotten++ } }.reconnect { error("must not run") } })
    }

    @Test
    fun reconnectNoKey() {
        assertEquals(Pairing.Failed, runBlocking { rearm { null }.reconnect { error("must not run") } })
    }

    /** This runs on its own, on each app open, so nothing may get through to crash the app. */
    @Test
    fun reconnectSurvivesAKeyThatBreaksInUse() {
        for (broken in listOf(ProviderException(), KeyException())) {
            assertEquals(Pairing.Failed, runBlocking { rearm { testKey { forgotten++ } }.reconnect { throw broken } })
        }
        assertEquals(0, forgotten)
    }

    @Test
    fun reconnectKeepsAKeyThatIsRefused() {
        val refused = runBlocking { rearm { testKey { forgotten++ } }.reconnect { it.run("x") != null } }

        assertEquals(Pairing.Failed, refused)
        assertTrue(adbd.commands.isEmpty())
        assertEquals(0, forgotten)
    }

    @Test
    fun saysWhenThePhoneCannotMakeAKey() {
        val broken = OwnShell(makeKey = { throw ProviderException() }, exportKey = ::exportTestKey, openPorts = { ports })

        assertEquals(Pairing.Failed, runBlocking { broken.borrow("123456") { true } })
    }

    /** What the privacy text promises. */
    @Test
    fun nothingElseInTheAppConnectsAnywhere() {
        val connects = Regex("""\bSocket\(|SocketFactory|URL\(|HttpURLConnection|DatagramSocket|SocketChannel|WebView""")
        val sources = listOf("../app", "../network", "../designsystem").flatMap { module ->
            File(module, "src/main").walk().filter { it.extension in listOf("kt", "java") }
        }

        assertEquals(listOf("AdbKey.kt"), sources.filter { connects.containsMatchIn(it.readText()) }.map { it.name })
    }

    @Test
    fun findsOnlyPortsThatAreOpen() {
        val port = adbd.connectPort

        assertEquals(listOf(port), openPorts(port..port))
        adbd.close()
        assertEquals(emptyList<Int>(), openPorts(port..port))
    }

    /** Fails the test if it makes a key or pairs. */
    @Test
    fun hasKeyOnlyWhenOneLoads() = runBlocking {
        assertTrue(rearm { testKey {} }.hasKey())
        assertFalse(rearm { null }.hasKey())
        assertFalse(rearm { throw ProviderException() }.hasKey())
    }

    private fun rearm(loadKey: () -> AdbKey?) = OwnShell(
        makeKey = { error("must not make a key") },
        exportKey = { error("must not pair") },
        openPorts = { ports },
        loadKey = loadKey,
    )

    private fun borrow(code: String, use: suspend (Shell) -> Unit = {}) = runBlocking {
        shell.borrow(code) {
            use(it)
            true
        }
    }
}
