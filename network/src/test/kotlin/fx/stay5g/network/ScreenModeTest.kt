package fx.stay5g.network

import fx.stay5g.network.NetworkScreen.Companion.SIM
import fx.stay5g.network.NetworkScreen.Companion.TYPE
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScreenModeTest {
    private val longest = "NR/LTE/TDSCDMA/CDMA/EvDo/GSM/WCDMA"

    /** Like Android's own screen: choosing what is already shown does nothing. */
    private class FakeScreen(var sim: String = "Phone 0", var type: String = "NR only", val sims: List<String> = listOf("Phone 0", "Phone 1")) : NetworkScreen {
        var types = listOf("LTE only", "NR only", "NR/LTE", "NR/LTE/WCDMA", "NR/LTE/TDSCDMA/CDMA/EvDo/GSM/WCDMA", "Unknown")
        var opens: String? = null
        var ignoresSim = false
        var ignoresType = false
        /** What really reached the phone, with the SIM it was for. */
        val sent = mutableListOf<Pair<String, String>>()

        /** An open dropdown hides everything behind it. */
        override suspend fun shown(dropdown: String) = (if (dropdown == SIM) sim else type).takeIf { it.isNotEmpty() && opens == null }
        override suspend fun open(dropdown: String) = (if (dropdown == SIM) sims else types).also { opens = dropdown }
        override suspend fun settle() = Unit
        override suspend fun tap(option: String): Boolean {
            val dropdown = opens.also { opens = null }
            if (option !in if (dropdown == SIM) sims else types) return false
            if (dropdown == SIM) {
                if (!ignoresSim) sim = option
            } else if (option != type && !ignoresType) {
                type = option
                sent += sim to option
            }
            return true
        }
    }

    @Test fun `picks 5G only for the right SIM`() = runTest {
        val screen = FakeScreen(type = "LTE only")
        assertEquals(Picked.Yes, screen.pick(1, fiveGOnly = true))
        assertEquals(listOf("Phone 1" to "NR only"), screen.sent)
    }

    @Test fun `goes through another option when the wanted one is already shown`() = runTest {
        val on = FakeScreen(type = "NR only")
        assertEquals(Picked.Yes, on.pick(0, fiveGOnly = true))
        assertEquals(listOf("Phone 0" to "NR/LTE", "Phone 0" to "NR only"), on.sent)
        val off = FakeScreen(type = longest)
        assertEquals(Picked.Yes, off.pick(0, fiveGOnly = false))
        assertEquals(listOf("Phone 0" to "NR/LTE", "Phone 0" to longest), off.sent)
    }

    @Test fun `automatic is the longest option with 4G, whatever this phone calls it`() = runTest {
        val screen = FakeScreen(type = "NR only")
        screen.types = listOf("NR only", "NR/LTE", "NR/LTE/TDSCDMA/GSM/WCDMA", "NR/LTE/GSM/WCDMA", "LTE/TDSCDMA/CDMA/EvDo/GSM/WCDMA/more")
        assertEquals(Picked.Yes, screen.pick(0, fiveGOnly = false))
        assertEquals("NR/LTE/TDSCDMA/GSM/WCDMA", screen.type)
    }

    @Test fun `never changes another SIM`() = runTest {
        val missing = FakeScreen(sims = listOf("Phone 0"))
        assertEquals(Picked.No, missing.pick(1, fiveGOnly = true))
        val stuck = FakeScreen().apply { ignoresSim = true }
        assertEquals(Picked.No, stuck.pick(1, fiveGOnly = true))
        val ten = FakeScreen(sim = "Phone 10", sims = listOf("Phone 10"))
        assertEquals(Picked.No, ten.pick(0, fiveGOnly = true))
        assertTrue((missing.sent + stuck.sent + ten.sent).isEmpty())
    }

    @Test fun `an unknown screen changes nothing`() = runTest {
        val noDropdowns = FakeScreen(sim = "", type = "")
        assertEquals(Picked.No, noDropdowns.pick(0, fiveGOnly = true))
        val otherOptions = FakeScreen().apply { types = listOf("Auto", "LTE only") }
        assertEquals(Picked.No, otherOptions.pick(0, fiveGOnly = true))
        assertTrue(otherOptions.sent.isEmpty())
    }

    @Test fun `a choice that doesn't show afterwards is unsure`() = runTest {
        val screen = FakeScreen(type = "LTE only").apply { ignoresType = true }
        assertEquals(Picked.Unsure, screen.pick(0, fiveGOnly = true))
    }

    private val asked = mutableListOf<Boolean>()
    private var picked: (Boolean) -> Picked = { Picked.Yes }
    private var locked = false
    private var inCall = false

    private fun TestScope.mode(after: Long? = 0) = ScreenMode(
        { _, on -> asked += on; picked(on) },
        { locked },
        { inCall },
        { after != null && currentTime >= after },
    )

    @Test fun `confirmed once standalone 5G has lasted`() = runTest {
        assertEquals(SwitchResult.Confirmed, mode(after = 3_000).stayOn5g(0))
        assertEquals(8_000, currentTime)
        assertEquals(listOf(true), asked)
    }

    @Test fun `without 5G it switches back`() = runTest {
        assertEquals(SwitchResult.NoService, mode(after = null).stayOn5g(0))
        assertEquals(listOf(true, false), asked)
    }

    @Test fun `switching back waits for the phone to be unlocked and the call to end`() = runTest {
        val mode = mode(after = null)
        val result = async { mode.stayOn5g(0) }
        advanceTimeBy(1_000)
        locked = true
        advanceTimeBy(60_000)
        assertEquals(listOf(true), asked)
        inCall = true
        locked = false
        advanceTimeBy(60_000)
        assertEquals(listOf(true), asked)
        inCall = false
        assertEquals(SwitchResult.NoService, result.await())
        assertEquals(listOf(true, false), asked)
    }

    @Test fun `switching back is tried again before giving up`() = runTest {
        picked = { on -> if (on || asked.size > 2) Picked.Yes else Picked.No }
        assertEquals(SwitchResult.NoService, mode(after = null).stayOn5g(0))
        assertEquals(listOf(true, false, false), asked)
    }

    @Test fun `not being able to switch back is said`() = runTest {
        picked = { on -> if (on) Picked.Yes else Picked.No }
        assertEquals(SwitchResult.ScreenUnsure, mode(after = null).stayOn5g(0))
    }

    @Test fun `nothing is touched during a call or without phone access`() = runTest {
        inCall = true
        assertEquals(SwitchResult.InCall, mode().stayOn5g(0))
        assertEquals(SwitchResult.InCall, mode().automatic(0))
        inCall = false
        assertEquals(SwitchResult.NeedsPermission, ScreenMode({ _, _ -> Picked.Yes }, { false }, { false }, { null }).stayOn5g(0))
        assertTrue(asked.isEmpty())
    }

    @Test fun `failing on the screen is told apart from not knowing`() = runTest {
        picked = { Picked.No }
        assertEquals(SwitchResult.ScreenFailed, mode().stayOn5g(0))
        assertEquals(SwitchResult.ScreenFailed, mode().automatic(0))
        picked = { Picked.Unsure }
        assertEquals(SwitchResult.ScreenUnsure, mode().stayOn5g(0))
        assertEquals(SwitchResult.ScreenUnsure, mode().automatic(0))
        picked = { Picked.Yes }
        assertEquals(SwitchResult.Restored, mode().automatic(0))
        assertFalse(asked.last())
    }

    /** Phones refuse the change then, but their screen shows it all the same. */
    @Test fun `a call that starts while switching back isn't taken for success`() = runTest {
        picked = { inCall = true; Picked.Yes }
        assertEquals(SwitchResult.ScreenUnsure, mode().automatic(0))
        inCall = false
        picked = { on -> if (!on && asked.size == 3) inCall = true; Picked.Yes }
        val mode = mode(after = null)
        val result = async { mode.stayOn5g(0) }
        advanceTimeBy(60_000)
        assertTrue(result.isActive)
        inCall = false
        assertEquals(SwitchResult.NoService, result.await())
        assertEquals(listOf(true, false, false), asked.drop(1))
    }
}
