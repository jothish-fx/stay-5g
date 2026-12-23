package fx.stay5g.designsystem

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ModeControlTest {
    @get:Rule val compose = createComposeRule()
    private val picked = mutableListOf<ModeChoice>()

    private fun show(selected: ModeChoice?) = compose.setContent {
        StayTheme { ModeControl(selected, "Automatic", "5G only", { picked += it }) }
    }

    @Test fun `shows which side is on and only reports a change`() {
        show(ModeChoice.Automatic)
        compose.onNodeWithText("Automatic").assertIsOn().performClick()
        compose.onNodeWithText("5G only").assertIsOff().assertHeightIsAtLeast(56.dp).performClick()
        assertEquals(listOf(ModeChoice.FiveGOnly), picked)
    }

    @Test fun `with nothing known neither side is on and both work`() {
        show(null)
        compose.onNodeWithText("Automatic").assertIsOff().performClick()
        compose.onNodeWithText("5G only").assertIsOff().performClick()
        assertEquals(ModeChoice.entries, picked)
    }
}
