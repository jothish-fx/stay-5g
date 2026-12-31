package fx.stay5g.network

import fx.stay5g.network.FakePhone.Companion.LTE_NR
import fx.stay5g.network.FakePhone.Companion.WIDE
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NetworkModeTest {
    private val store = FakeStore()

    /** Standalone 5G appears [after] this many milliseconds. Null means never. */
    private fun TestScope.mode(phone: FakePhone, after: Long? = 0) =
        NetworkMode(phone, store) { after != null && currentTime >= after }

    private fun TestScope.phone(mode: String = LTE_NR) = FakePhone(backgroundScope, mode)

    @Test fun `starts the timer before switching`() = runTest {
        val phone = phone()
        mode(phone).stayOn5g(0)
        val timer = phone.commands.indexOfFirst { it.startsWith("setsid") }
        val switch = phone.commands.indexOfFirst { it.startsWith("cmd phone set-allowed") }
        assertTrue("timer $timer, switch $switch", timer in 0..<switch)
    }

    @Test fun `no timer means no switch`() = runTest {
        val phone = phone().apply { canStartTimers = false }
        assertEquals(SwitchResult.LostControl, mode(phone).stayOn5g(0))
        assertTrue(phone.commands.none { it.startsWith("cmd phone set-allowed") })
        assertEquals(LTE_NR, phone.mode)
    }

    @Test fun `confirmed once standalone 5G has lasted`() = runTest {
        val phone = phone()
        assertEquals(SwitchResult.Confirmed, mode(phone, after = 3_000).stayOn5g(0))
        assertEquals(8_000, currentTime)
        assertFalse(phone.timerRunning())
        advanceTimeBy(60_000)
        assertEquals("NR", phone.mode)
    }

    @Test fun `service that never becomes 5G is not success`() = runTest {
        val phone = phone()
        assertEquals(SwitchResult.NoService, mode(phone, after = null).stayOn5g(0))
        assertEquals(25_000, currentTime)
        assertEquals(LTE_NR, phone.mode)
        assertFalse(phone.timerRunning())
    }

    @Test fun `5G from before the switch that then drops is not success`() = runTest {
        val phone = phone()
        val mode = NetworkMode(phone, store) { currentTime < 2_000 }
        assertEquals(SwitchResult.NoService, mode.stayOn5g(0))
        assertEquals(LTE_NR, phone.mode)
    }

    @Test fun `5G that comes and goes has to last from the start again`() = runTest {
        val phone = phone()
        val mode = NetworkMode(phone, store) { currentTime < 3_000 || currentTime >= 6_000 }
        assertEquals(SwitchResult.Confirmed, mode.stayOn5g(0))
        assertEquals(11_000, currentTime)
    }

    @Test fun `a phone that ignores the switch says so`() = runTest {
        val phone = phone().apply { ignoresChanges = true }
        assertEquals(SwitchResult.Ignored, mode(phone).stayOn5g(0))
        assertFalse(phone.timerRunning())
    }

    @Test fun `losing the shell mid-check still restores`() = runTest {
        val phone = phone()
        launch { kotlinx.coroutines.delay(2_000); phone.reachable = false }
        assertEquals(SwitchResult.LostControl, mode(phone, after = 3_000).stayOn5g(0))
        assertEquals("NR", phone.mode)
        advanceTimeBy(28_000)
        assertEquals(LTE_NR, phone.mode)
    }

    @Test fun `already 5G only keeps the setting saved before`() = runTest {
        store.saved[0] = NetworkTypes.parse(LTE_NR)!!
        val phone = phone("NR")
        val mode = mode(phone)
        assertEquals(SwitchResult.Confirmed, mode.stayOn5g(0))
        assertEquals(SwitchResult.Restored, mode.automatic(0))
        assertEquals(LTE_NR, phone.mode)
    }

    @Test fun `already 5G only with nothing saved allows everything`() = runTest {
        val phone = phone("NR")
        assertEquals(SwitchResult.Restored, mode(phone).automatic(0))
        assertEquals(WIDE, phone.mode)
    }

    @Test fun `a mode it cannot read is left alone`() = runTest {
        val phone = phone("LTE|6G")
        assertEquals(SwitchResult.Unreadable, mode(phone).stayOn5g(0))
        assertEquals(1, phone.commands.size)
    }

    @Test fun `a second tap leaves no old timer behind`() = runTest {
        val phone = phone()
        val mode = mode(phone, after = 5_000)
        val first = async { mode.stayOn5g(0) }
        advanceTimeBy(2_000)
        assertEquals(SwitchResult.Confirmed, mode.stayOn5g(0))
        assertEquals(SwitchResult.Cancelled, first.await())
        advanceTimeBy(60_000)
        assertEquals("NR", phone.mode)
        assertEquals("10000001000000000000", store.saved.getValue(0).toBinary())
    }

    @Test fun `automatic during a check restores at once`() = runTest {
        val phone = phone()
        val mode = mode(phone, after = null)
        val check = async { mode.stayOn5g(0) }
        advanceTimeBy(4_000)
        val tapped = currentTime
        assertEquals(SwitchResult.Restored, mode.automatic(0))
        assertEquals(tapped, currentTime)
        assertEquals(SwitchResult.Cancelled, check.await())
        assertEquals(LTE_NR, phone.mode)
        assertFalse(phone.timerRunning())
    }

    @Test fun `a timer that fired first is not success`() = runTest {
        val phone = phone()
        val mode = NetworkMode(phone, store) {
            if (currentTime >= 3_000) phone.mode = LTE_NR
            currentTime >= 3_000
        }
        assertEquals(SwitchResult.SwitchUndone, mode.stayOn5g(0))
    }

    @Test fun `a failed restore keeps the timer`() = runTest {
        val phone = phone()
        val mode = NetworkMode(phone, store) { phone.ignoresChanges = phone.mode == "NR"; false }
        assertEquals(SwitchResult.LostControl, mode.stayOn5g(0))
        assertTrue(phone.timerRunning())
    }

    @Test fun `a phone that trims the restored mode is fine`() = runTest {
        val phone = phone("NR").apply { trimsTo = LTE_NR }
        assertEquals(SwitchResult.Restored, mode(phone).automatic(0))
    }

    @Test fun `no phone permission changes nothing`() = runTest {
        val phone = phone()
        assertEquals(SwitchResult.NeedsPermission, NetworkMode(phone, store) { null }.stayOn5g(0))
        assertTrue(phone.commands.isEmpty())
    }

    @Test fun `no shell needs setup`() = runTest {
        val phone = phone().apply { reachable = false }
        assertEquals(SwitchResult.NeedsSetup, mode(phone).stayOn5g(0))
        assertEquals(SwitchResult.NeedsSetup, mode(phone).automatic(0))
    }

    @Test fun `the second SIM uses its own slot everywhere`() = runTest {
        val phone = phone()
        mode(phone).stayOn5g(1)
        assertTrue(phone.commands.joinToString("\n"), phone.commands.all { "-s 1 " in "$it " || "restore-1" in it })
        assertTrue(phone.commands.none { "-s 0" in it || "restore-0" in it })
        assertEquals(setOf(1), store.saved.keys)
    }

    @Test fun `nothing is touched during a call`() = runTest {
        val phone = phone()
        assertEquals(SwitchResult.InCall, NetworkMode(phone, store, isInCall = { true }) { true }.stayOn5g(0))
        assertTrue(phone.commands.isEmpty())
    }

    @Test fun `a refusal is reported at once and undone`() = runTest {
        listOf(false, true).forEach { saves ->
            val phone = phone().apply { refuses = { it == NR }; savesRefused = saves }
            assertEquals(SwitchResult.Refused, mode(phone, after = null).stayOn5g(0))
            assertEquals(0, currentTime)
            assertEquals(LTE_NR, phone.mode)
            assertFalse(phone.timerRunning())
        }
    }

    @Test fun `a refusal that passes is tried once more, and reaches the modem`() = runTest {
        listOf(false, true).forEach { saves ->
            var tries = 0
            val phone = phone().apply { refuses = { it == NR && tries++ == 0 }; savesRefused = saves }
            assertEquals(SwitchResult.Confirmed, mode(phone).stayOn5g(0))
            assertEquals("NR", phone.modem)
            assertFalse(phone.timerRunning())
        }
    }

    @Test fun `a call that starts just before the switch is the reason given`() = runTest {
        var inCall = false
        val phone = phone().apply { refuses = { inCall = true; it == NR } }
        assertEquals(SwitchResult.InCall, NetworkMode(phone, store, isInCall = { inCall }) { true }.stayOn5g(0))
        assertEquals(LTE_NR, phone.mode)
        assertFalse(phone.timerRunning())
    }

    @Test fun `a refused restore is left to the timer, which keeps trying`() = runTest {
        val phone = phone().apply { refuses = { it != NR && currentTime < 42_000 }; savesRefused = true }
        assertEquals(SwitchResult.Retrying, mode(phone, after = null).stayOn5g(0))
        assertTrue(phone.timerRunning())
        advanceTimeBy(15_000)
        assertEquals("NR", phone.modem)
        assertTrue(phone.timerRunning())
        advanceTimeBy(10_000)
        assertFalse(phone.timerRunning())
        assertEquals(LTE_NR, phone.modem)
    }

    @Test fun `the timer repeats a restore until it is accepted`() = runTest {
        val phone = phone()
        mode(phone).stayOn5g(0)
        val timer = phone.commands.single { it.startsWith("setsid") }
        assertTrue(timer, "| grep -q completed && break; sleep 5; done" in timer)
    }

    @Test fun `automatic refused is left to a timer, and a second tap reaches the modem`() = runTest {
        listOf(false, true).forEach { saves ->
            var refusing = true
            val phone = phone("NR").apply { refuses = { refusing }; savesRefused = saves }
            assertEquals(SwitchResult.Retrying, mode(phone).automatic(0))
            assertTrue(phone.timerRunning())
            assertEquals("NR", phone.modem)
            refusing = false
            assertEquals(SwitchResult.Restored, mode(phone).automatic(0))
            assertEquals(WIDE, phone.modem)
            assertFalse(phone.timerRunning())
        }
    }

    private companion object {
        val NR = NetworkTypes.FiveGOnly.toBinary()
    }
}
