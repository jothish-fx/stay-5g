package fx.stay5g.designsystem

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ModeControlTest {
    @get:Rule val compose = createComposeRule()
    private val picked = mutableListOf<ModeChoice>()

    private fun show(selected: ModeChoice?) = compose.setContent {
        StayTheme { ModeControl(selected, "Automatic", "5G only", { picked += it }) }
    }

    @Test fun `shows which side is on and reports every tap`() {
        show(ModeChoice.Automatic)
        compose.onNodeWithText("Automatic").assertIsOn().performClick()
        compose.onNodeWithText("5G only").assertIsOff().assertHeightIsAtLeast(56.dp).performClick()
        assertEquals(ModeChoice.entries, picked)
    }

    @Test fun `with nothing known neither side is on and both work`() {
        show(null)
        compose.onNodeWithText("Automatic").assertIsOff().performClick()
        compose.onNodeWithText("5G only").assertIsOff().performClick()
        assertEquals(ModeChoice.entries, picked)
    }

    @Test fun `the chosen side has a check`() {
        show(ModeChoice.FiveGOnly)
        compose.onNodeWithTag("chosen", useUnmergedTree = true).assertExists()
    }

    @Test fun `with large text the words need the room of the check`() {
        RuntimeEnvironment.setFontScale(2f)
        show(ModeChoice.FiveGOnly)
        compose.onNodeWithTag("chosen", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun `with nothing chosen there is no check`() {
        show(null)
        compose.onNodeWithTag("chosen", useUnmergedTree = true).assertDoesNotExist()
    }
}
