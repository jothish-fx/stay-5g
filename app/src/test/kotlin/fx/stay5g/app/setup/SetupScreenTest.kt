package fx.stay5g.app.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import fx.stay5g.designsystem.StayTheme
import fx.stay5g.network.HelperState
import fx.stay5g.network.ShizukuState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class SetupScreenTest {
    @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = object : MotionDurationScale { override val scaleFactor = 0f }))
    private var state by mutableStateOf(SetupState())
    private val done = mutableListOf<String>()

    private fun show(first: SetupState) {
        state = first
        compose.setContent {
            StayTheme {
                SetupScreen(state, { done += "phone" }, { done += "switch" }, { done += "shizuku" }, { true }, { done += "back" })
            }
        }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun `a new person allows phone access, turns on one switch and is done`() {
        show(SetupState(needsPhone = true))
        tap("Allow")
        state = state.copy(needsPhone = false)
        tap("Open the switch")
        state = state.copy(helper = HelperState.On)
        assertEquals(true, shows("One-tap is ready"))
        tap("Done")
        assertEquals(listOf("phone", "switch", "back"), done)
    }

    @Test fun `Shizuku isn't mentioned on the way, only offered as an extra`() {
        show(SetupState())
        assertEquals(false, shows("Install Shizuku"))
        tap("Show how")
        assertEquals(true, shows("Install Shizuku"))
    }

    @Test fun `coming back with the switch still off explains how to unblock it`() {
        show(SetupState())
        assertEquals(false, shows("restricted"))
        tap("Open the switch")
        assertEquals(true, shows("Allow restricted settings"))
        assertEquals(true, shows("App info"))
        state = state.copy(showsIcon = true)
        assertEquals(false, shows("Allow restricted settings"))
        state = state.copy(showsIcon = false)
        state = state.copy(helper = HelperState.On)
        assertEquals(false, shows("Allow restricted settings"))
    }

    @Test fun `a stuck helper has to be turned off and on again`() {
        show(SetupState(helper = HelperState.Stuck))
        assertEquals(true, shows("off, then on again"))
        assertEquals(false, shows("One-tap is ready"))
        tap("Open the switch")
        assertEquals(listOf("switch"), done)
    }

    @Test fun `the floating icon can be taken away`() {
        show(SetupState(helper = HelperState.On, showsIcon = true))
        assertEquals(true, shows("floating icon"))
        tap("Remove the icon")
        assertEquals(listOf("switch"), done)
        state = state.copy(showsIcon = false)
        assertEquals(false, shows("floating icon"))
    }

    @Test fun `Shizuku alone is enough too`() {
        show(SetupState(shizuku = ShizukuState.Ready))
        assertEquals(true, shows("One-tap is ready"))
    }

    @Test fun `phones too old for Shizuku aren't offered it`() {
        show(SetupState(shizuku = ShizukuState.Unsupported))
        assertEquals(false, shows("Shizuku"))
    }
}
