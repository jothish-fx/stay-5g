package fx.stay5g.app

import fx.stay5g.app.home.OneTap
import fx.stay5g.app.home.oneTap
import fx.stay5g.network.Shell
import fx.stay5g.network.ShellResult
import fx.stay5g.network.adb.Pairing
import fx.stay5g.network.selfhost.ServerState
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneReArmTest {
    private val server = MutableStateFlow(ServerState.NeedsSetup)
    private var reconnects = 0
    private val lock = Mutex()
    private var scheduled = 0
    private var last: Pairing? = null

    /** A try as the app makes it, with [found] as what the kept key met. */
    private suspend fun reArm(found: Pairing, wifi: Boolean) = reArmUnlessAlive(server, lock) {
        reconnectOrWaitForWifi({ found }, { wifi }, { scheduled++ }).also { last = it }
    }

    private suspend fun reArm(result: Pairing) = reArmUnlessAlive(server, lock) { result.also { reconnects++ } }

    @Test
    fun reArmNoOpWhenServerAlive() = runTest {
        server.value = ServerState.Ready
        assertTrue(reArm(Pairing.Done))
        assertEquals(0, reconnects)
    }

    @Test
    fun reArmReconnectsWhenDown() = runTest {
        assertTrue(reArm(Pairing.Done))
        assertEquals(1, reconnects)
    }

    @Test
    fun reArmDoesNothingWithoutKey() = runTest {
        assertFalse(reArm(Pairing.Failed))
    }

    @Test
    fun startServerGivesUpAtOnceWhenTheShellRefuses() = runTest {
        assertFalse(startServer({ null }, "launch", server))
        assertEquals(0, testScheduler.currentTime)
    }

    /** Or an old refusal would decide what the next death looks like. */
    @Test
    fun aReadyServerForgetsTheLastTry() = runTest {
        val last = MutableStateFlow<Pairing?>(Pairing.Failed)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { forgetReArmWhenReady(server, last) }
        assertEquals(Pairing.Failed, last.value)
        server.value = ServerState.Ready
        assertNull(last.value)
    }

    /** A live server pushes its binder to a fresh app process only every 5 seconds. */
    @Test
    fun reArmWaitsForALiveServerToReport() = runTest {
        launch {
            delay(5.seconds)
            server.value = ServerState.Ready
        }
        assertTrue(reArm(Pairing.Done))
        assertEquals(0, reconnects)
    }

    @Test
    fun withoutWifiItWaitsForIt() = runTest {
        assertFalse(reArm(Pairing.DebuggingOff, wifi = false))
        assertEquals(1, scheduled)
        assertEquals(OneTap.NoWifi, oneTap(server.value, hasKey = true, last))
    }

    @Test
    fun withWifiItIsWirelessDebuggingAndNothingWaits() = runTest {
        assertFalse(reArm(Pairing.DebuggingOff, wifi = true))
        assertEquals(0, scheduled)
        assertEquals(OneTap.DebuggingOff, oneTap(server.value, hasKey = true, last))
    }

    @Test
    fun withoutAKeyNothingWaits() = runTest {
        reArm(Pairing.Failed, wifi = false)
        assertEquals(0, scheduled)
    }

    @Test
    fun aReadyServerSchedulesNothing() = runTest {
        server.value = ServerState.Ready
        reArm(Pairing.DebuggingOff, wifi = false)
        assertEquals(0, scheduled)
    }

    /** Boot, focus, a death and the Wi-Fi job can come at once. */
    @Test
    fun twoAtOnceStartOneHelper() = runTest {
        var running = 0
        var most = 0
        val reconnect: suspend () -> Pairing = {
            most = maxOf(most, ++running)
            reconnects++
            delay(10.seconds)
            running--
            server.value = ServerState.Ready
            Pairing.Done
        }
        val first = async { reArmUnlessAlive(server, lock, reconnect) }
        val second = async { reArmUnlessAlive(server, lock, reconnect) }
        assertTrue(first.await())
        assertTrue(second.await())
        assertEquals(1, most)
        assertEquals(1, reconnects)
    }

    /** Stopping adbd kills the helper that runs these, so what comes after is lost. */
    @Test
    fun usbDebuggingGoesOffLast() {
        assertEquals(
            listOf("development_settings_enabled", "adb_wifi_enabled", "adb_enabled"),
            TURN_DEBUGGING_OFF.split("; ").map { it.removeSuffix(" 0").substringAfterLast(' ') },
        )
    }

    private val ran = mutableListOf<String>()

    private fun shell(refuses: String = "nothing") = Shell { command ->
        ran += command
        ShellResult(0, "").takeUnless { command.startsWith(refuses) }
    }

    /** Or Android drops the key a week after pairing, however often it is used. */
    @Test
    fun setupTurnsTheKeyLimitOff() = runTest {
        server.value = ServerState.Ready
        assertTrue(setUpThrough(shell()) { startServer(it, "launch", server) })
        assertEquals(listOf("launch", "settings put global adb_allowed_connection_time 0"), ran)
    }

    @Test
    fun aRefusedKeyLimitDoesNotStopSetup() = runTest {
        server.value = ServerState.Ready
        assertTrue(setUpThrough(shell(refuses = "settings")) { startServer(it, "launch", server) })
        assertEquals("launch", ran.first())
    }

    /** Setup says that nothing changed then, and computers allowed earlier would stay allowed for nothing. */
    @Test
    fun aFailedSetupLeavesTheKeyLimitAlone() = runTest {
        assertFalse(setUpThrough(shell(refuses = "launch")) { startServer(it, "launch", server) })
        assertEquals(listOf("launch"), ran)
    }

    /** Whoever switches the limit back on isn't overruled. Re-arming only starts the server. */
    @Test
    fun startingAgainLeavesTheKeyLimitAlone() = runTest {
        server.value = ServerState.Ready
        startServer(shell(), "launch", server)
        assertEquals(listOf("launch"), ran)
    }
}
