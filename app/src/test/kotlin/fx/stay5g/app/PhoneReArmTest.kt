package fx.stay5g.app

import fx.stay5g.network.adb.Pairing
import fx.stay5g.network.selfhost.ServerState
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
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

    private suspend fun reArm(result: Pairing) = reArmUnlessAlive(server) { result.also { reconnects++ } }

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
}
