package fx.stay5g.app

import android.content.Intent
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class MainActivityTest {
    @get:Rule val compose = createEmptyComposeRule()

    /** The check and the call warning are only there. */
    @Test fun `the tile opens Home, whatever page was open`() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Privacy").assertExists()
        activity.newIntent(Intent())
        compose.onNodeWithText("Privacy").assertDoesNotExist()
        compose.onNodeWithContentDescription("Compare speed").assertExists()
    }

    /** Returning from Android's own settings brings the app back to the page it left. */
    @Test fun `coming back from Android's settings stays on the page`() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        compose.onNodeWithText("Set up one-tap").performClick()
        activity.newIntent(Intent(Intent.ACTION_MAIN))
        compose.onNodeWithText("A small helper on your phone", substring = true).assertExists()
    }
}
