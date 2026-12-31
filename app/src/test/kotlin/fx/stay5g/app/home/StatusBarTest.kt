package fx.stay5g.app.home

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.view.WindowCompat
import fx.stay5g.designsystem.StayTheme
import fx.stay5g.network.Connection
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The clock and battery are drawn on the state's colour. */
@RunWith(RobolectricTestRunner::class)
class StatusBarTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>(ComposeUiTestConfig(effectContext = object : MotionDurationScale { override val scaleFactor = 0f }))

    private val bars get() = compose.activity.window.let { WindowCompat.getInsetsController(it, it.decorView) }
    private var shown by mutableStateOf<Connection?>(Connection.FourG)

    private fun show(darkBefore: Boolean) {
        compose.runOnUiThread { bars.isAppearanceLightStatusBars = darkBefore }
        compose.setContent { StayTheme { shown?.let { HomeScreen(HomeState(it), {}, {}, {}, {}, {}) } } }
    }

    private fun darkIcons(connection: Connection?): Boolean {
        shown = connection
        compose.waitForIdle()
        return compose.runOnUiThread { bars.isAppearanceLightStatusBars }
    }

    @Test @Config(qualifiers = "w360dp-h800dp-notnight") fun `they are light on the dark green only, and go back when Home closes`() {
        show(darkBefore = true)
        assertEquals(true, darkIcons(Connection.FourG))
        assertEquals(false, darkIcons(Connection.Standalone5g))
        assertEquals(true, darkIcons(Connection.FiveGWith4g))
        assertEquals(false, darkIcons(Connection.Standalone5g))
        assertEquals(true, darkIcons(null))
    }

    @Test @Config(qualifiers = "w800dp-h360dp-land-notnight") fun `side by side, the bar is above the colour`() {
        show(darkBefore = false)
        assertEquals(true, darkIcons(Connection.Standalone5g))
    }
}
