package fx.stay5g.app.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import fx.stay5g.designsystem.StayTheme
import fx.stay5g.network.Connection
import fx.stay5g.network.Sim
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The switch is the way out of 5G only, so nothing may push it off the screen. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class HomeLayoutTest(private val screen: String, private val fontScale: Float) {
    @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = object : MotionDurationScale { override val scaleFactor = 0f }))

    private val sims = listOf(Sim(0, "Jio"), Sim(1, "Airtel"))
    private val worst = HomeState(Connection.Standalone5g, Route.OneTap, held = true, showCallWarning = true, sims = sims, alsoOn = sims[1], callsOver5g = false)
    private var state by mutableStateOf(worst)

    private fun show() {
        RuntimeEnvironment.setQualifiers("$screen-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        compose.setContent { StayTheme { HomeScreen(state, {}, {}, {}, {}, {}) } }
    }

    private fun check(what: String, left: String, right: String) {
        compose.waitForIdle()
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        listOf(left, right).forEach {
            val side = compose.onNodeWithText(it).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("$what: “$it” ends at ${side.bottom} of ${root.bottom}", side.bottom <= root.bottom && side.top >= root.top)
        }
    }

    @Test fun `the switch is on screen with every message`() {
        show()
        Notice.entries.forEach {
            state = worst.copy(notice = it)
            check("$it", "Automatic", "5G only")
        }
        state = worst.copy(blocked5g = true)
        check("blocked", "Automatic", "5G only")
        OneTap.entries.forEach {
            state = worst.copy(route = Route.HiddenScreen, held = null, oneTap = it)
            check("$it", "Back to Automatic", "Set 5G only")
        }
    }

    @Test fun `what just happened comes into view`() {
        show()
        state = worst.copy(notice = Notice.InCall)
        compose.onNodeWithText("OK").assertIsDisplayed()
    }

    @Test fun `every call warning can be read`() {
        show()
        listOf("Calls over 5G is off. Calls may not work", "Airtel may still be on 5G only").forEach {
            compose.onNodeWithText(it, substring = true).performScrollTo().assertIsDisplayed()
        }
        state = worst.copy(alsoOn = null, callsOver5g = null)
        compose.onNodeWithText("Calls may not work, including emergency calls.").assertIsDisplayed()
    }

    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0} at {1}")
        fun screens() = listOf("w360dp-h640dp", "w360dp-h800dp", "w640dp-h360dp-land", "w800dp-h360dp-land", "w700dp-h840dp")
            .flatMap { screen -> listOf(1f, 2f).map { arrayOf<Any>(screen, it) } }
    }
}
