package fx.stay5g.app

import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import fx.stay5g.app.about.AboutScreen
import fx.stay5g.app.home.FloatingStepsContent
import fx.stay5g.app.home.HiddenScreenSteps
import fx.stay5g.app.home.HomeScreen
import fx.stay5g.app.home.HomeState
import fx.stay5g.app.home.Notice
import fx.stay5g.app.home.Route
import fx.stay5g.app.setup.SetupScreen
import fx.stay5g.designsystem.ModeChoice
import fx.stay5g.designsystem.StayTheme
import fx.stay5g.network.Connection
import fx.stay5g.network.ShizukuState
import fx.stay5g.network.Sim
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenScreenshotTest(private val look: String, private val screen: String) {

    /** Animations are off, or the checking shape would turn forever. */
    @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = object : MotionDurationScale { override val scaleFactor = 0f }))

    @Test fun picture() {
        RuntimeEnvironment.setQualifiers(looks.getValue(look))
        if (look == "large-text") RuntimeEnvironment.setFontScale(2f)
        compose.setContent { StayTheme { Surface { screens.getValue(screen)() } } }
        val file = "src/test/screenshots/$look/$screen.png"
        compose.onRoot().captureRoboImage(file)
        BitmapFactory.decodeFile(file)?.let { assertNotEquals("$file is blank", 0, it.getPixel(it.width / 2, 2)) }
    }

    companion object {
        private val twoSims = listOf(Sim(0, "Jio"), Sim(1, "Airtel"))
        private val oneTap = HomeState(Connection.FiveGWith4g, Route.OneTap, held = false)

        private val looks = mapOf(
            "light" to "w360dp-h800dp-notnight-xhdpi",
            "dark" to "w360dp-h800dp-night-xhdpi",
            "large-text" to "w360dp-h800dp-notnight-xhdpi",
            "unfolded" to "w700dp-h840dp-notnight-xhdpi",
            "landscape" to "w800dp-h360dp-land-notnight-xhdpi",
        )

        private fun home(state: HomeState): @Composable () -> Unit = { HomeScreen(state, {}, {}, {}, {}) }

        /** Taken in every look. */
        private val main: Map<String, @Composable () -> Unit> = mapOf(
            "automatic" to home(oneTap.copy(sims = twoSims)),
            "checking" to home(oneTap.copy(checking = true, showCallWarning = true)),
            "confirmed" to home(oneTap.copy(Connection.Standalone5g, held = true, notice = Notice.Confirmed, showCallWarning = true)),
            "blocked" to home(oneTap.copy(Connection.FourG, sims = twoSims, slot = 1, blocked5g = true)),
            "calls-off" to home(oneTap.copy(Connection.Standalone5g, held = true, showCallWarning = true, sims = twoSims, callsOver5g = false)),
            "calls-on" to home(oneTap.copy(callsOver5g = true)),
            "hidden" to home(HomeState(Connection.FourG)),
            "hidden-set" to home(HomeState(Connection.NoService, showCallWarning = true, sims = twoSims)),
            "no-permission" to home(HomeState(needsPhonePermission = true)),
            "sheet" to { HiddenScreenSteps(ModeChoice.FiveGOnly, Sim(1, "Jio")) {} },
            "sheet-back" to { HiddenScreenSteps(ModeChoice.Automatic, Sim(1, "Jio")) {} },
            "floating" to { Box(Modifier.size(180.dp, 120.dp)) { FloatingStepsContent(ModeChoice.FiveGOnly, Sim(1, "Jio eSIM")) } },
            "floating-back" to { Box(Modifier.size(180.dp, 120.dp)) { FloatingStepsContent(ModeChoice.Automatic, null) } },
            "setup" to { SetupScreen(ShizukuState.NotRunning, {}, {}) },
            "about" to { AboutScreen({}, {}) },
        )

        /** Taken in light only. They differ from the ones above just in words. */
        private val lightOnly: Map<String, @Composable () -> Unit> =
            Notice.entries.associate { "notice-$it" to home(oneTap.copy(notice = it)) } +
                ShizukuState.entries.associate { "setup-$it" to { SetupScreen(it, {}, {}) } }

        private val screens = main + lightOnly

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} {1}")
        fun pictures() = looks.keys.flatMap { look -> main.keys.map { arrayOf(look, it) } } +
            lightOnly.keys.map { arrayOf("light", it) }
    }
}
