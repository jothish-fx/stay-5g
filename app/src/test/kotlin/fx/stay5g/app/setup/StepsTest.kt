package fx.stay5g.app.setup

import fx.stay5g.network.selfhost.ServerState
import org.junit.Assert.assertEquals
import org.junit.Test

class StepsTest {
    private val nothing = SetupState(needsPhone = true, canPair = true, canNotify = false, hasDeveloperOptions = false, usbDebugging = false, onWifi = false)
    private fun open(state: SetupState) = stepsFor(state.canPair, beforeAndroid17 = true).firstOrNull { !state.isDone(it) }

    @Test fun `USB debugging is only a step before Android 17`() {
        assertEquals(SetupStep.entries, stepsFor(canPair = true, beforeAndroid17 = true))
        assertEquals(SetupStep.entries - SetupStep.Usb, stepsFor(canPair = true, beforeAndroid17 = false))
    }

    @Test fun `phones that can't pair only need phone access`() =
        assertEquals(listOf(SetupStep.Phone), stepsFor(canPair = false, beforeAndroid17 = true))

    @Test fun `one step leads to the next`() {
        var state = nothing
        val seen = listOf<(SetupState) -> SetupState>(
            { it.copy(needsPhone = false) },
            { it.copy(canNotify = true) },
            { it.copy(hasDeveloperOptions = true) },
            { it.copy(usbDebugging = true) },
            { it.copy(onWifi = true) },
            { it.copy(server = ServerState.Ready) },
        ).map { next -> open(state).also { state = next(state) } }
        assertEquals(SetupStep.entries, seen)
        assertEquals(null, open(state))
    }

    @Test fun `losing Wi-Fi opens that step again`() =
        assertEquals(SetupStep.Wifi, open(SetupState(canPair = true, onWifi = false)))
}
