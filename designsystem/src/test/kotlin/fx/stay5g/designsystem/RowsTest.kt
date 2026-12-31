package fx.stay5g.designsystem

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasStateDescription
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
class RowsTest {
    @get:Rule val compose = createComposeRule()
    private val reported = mutableListOf<Any>()

    private fun show(content: @Composable () -> Unit) = compose.setContent { StayTheme { content() } }

    @Test fun `a closed row hides its text, says so, and opens and closes`() {
        show { OpeningRow(R.drawable.ic_help, "If it does not work") { Text("Try again.") } }
        compose.onNodeWithText("Try again.").assertDoesNotExist()
        compose.onNodeWithText("If it does not work").assert(hasStateDescription("Closed")).assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Try again.").assertExists()
        compose.onNodeWithText("If it does not work").assert(hasStateDescription("Open")).performClick()
        compose.onNodeWithText("Try again.").assertDoesNotExist()
    }

    @Test fun `a row can start open`() {
        show { OpeningRow(R.drawable.ic_computer, "With a computer", startsOpen = true) { Text("Run this.") } }
        compose.onNodeWithText("Run this.").assertExists()
    }

    @Test fun `a switch row is one target with its state`() {
        show { SwitchRow(R.drawable.ic_call, "Calls over 5G", "Off.", on = false, enabled = true) { reported += it } }
        compose.onNodeWithText("Calls over 5G").assertIsOff().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf<Any>(true), reported)
    }

    @Test fun `a switch row can wait`() {
        show { SwitchRow(R.drawable.ic_call, "Calls over 5G", "Off.", on = false, enabled = false) { reported += it } }
        compose.onNodeWithText("Calls over 5G").assertIsNotEnabled()
    }

    @Test fun `a row reports its tap`() {
        show { ActionRow(R.drawable.ic_bolt, "One-tap", "Ready") { reported += "tap" } }
        compose.onNodeWithText("Ready").performClick()
        assertEquals(listOf<Any>("tap"), reported)
    }

    @Test fun `a caution can have a button`() {
        show { CautionNote("Calls over 5G is off.", action = "Turn on", onAction = { reported += "on" }) }
        compose.onNodeWithText("Turn on").performClick()
        assertEquals(listOf<Any>("on"), reported)
    }
}
