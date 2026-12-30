package fx.stay5g.app.about

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import fx.stay5g.designsystem.StayTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AboutScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `one-tap setup is only there where it can work`() {
        var setUp by mutableStateOf<(() -> Unit)?>({})
        compose.setContent { StayTheme { AboutScreen({}, {}, setUp, {}) } }
        compose.onNodeWithText("One-tap setup").assertExists()
        setUp = null
        compose.onNodeWithText("One-tap setup").assertDoesNotExist()
    }
}
