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
import fx.stay5g.app.setup.SetupState
import fx.stay5g.app.speed.FloatingSpeed
import fx.stay5g.app.speed.Side
import fx.stay5g.app.speed.Speed
import fx.stay5g.app.speed.SpeedScreen
import fx.stay5g.app.speed.SpeedState
import fx.stay5g.designsystem.ModeChoice
import fx.stay5g.designsystem.StayTheme
import fx.stay5g.network.Connection
import fx.stay5g.network.HelperState
import fx.stay5g.network.ShizukuState
import fx.stay5g.network.adb.Pairing
import fx.stay5g.network.Sim
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

private typealias Look = ParameterizedRobolectricTestRunner.Parameters

// One class per part, so that they can run side by side.
class LightScreensTest(look: String, screen: String) : ScreenScreenshotTest(look, screen) {
    companion object { @JvmStatic @Look(name = "{0} {1}") fun pictures() = picturesOf("light") }
}

class DarkAndLargeScreensTest(look: String, screen: String) : ScreenScreenshotTest(look, screen) {
    companion object { @JvmStatic @Look(name = "{0} {1}") fun pictures() = picturesOf("dark", "large-text") }
}

class WideScreensTest(look: String, screen: String) : ScreenScreenshotTest(look, screen) {
    companion object { @JvmStatic @Look(name = "{0} {1}") fun pictures() = picturesOf("unfolded", "landscape") }
}

@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class ScreenScreenshotTest(private val look: String, private val screen: String) {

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
        private val speeds = mapOf(Side.Standalone5g to Speed(412_000_000, 38_000_000), Side.With4g to Speed(86_000_000, 41_000_000))
        private val oneTap = HomeState(Connection.FiveGWith4g, Route.OneTap, held = false)

        private val looks = mapOf(
            "light" to "w360dp-h800dp-notnight-xhdpi",
            "dark" to "w360dp-h800dp-night-xhdpi",
            "large-text" to "w360dp-h800dp-notnight-xhdpi",
            "unfolded" to "w700dp-h840dp-notnight-xhdpi",
            "landscape" to "w800dp-h360dp-land-notnight-xhdpi",
        )

        private fun home(state: HomeState): @Composable () -> Unit = { HomeScreen(state, {}, {}, {}, {}, {}) }

        private fun setup(state: SetupState): @Composable () -> Unit = { SetupScreen(state, {}, { true }, {}) }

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
            "setup" to setup(SetupState(canPair = true)),
            "speed" to { SpeedScreen(SpeedState(results = speeds), {}, {}, {}, {}, {}) },
            "speed-floating" to { Box(Modifier.size(180.dp, 120.dp)) { FloatingSpeed(SpeedState(measuring = true, now = Speed(412_000_000, 3_400_000))) } },
            "about" to { AboutScreen({}, {}, {}, {}) },
        )

        /** Taken in light only. They differ from the ones above just in words. */
        private val lightOnly: Map<String, @Composable () -> Unit> =
            mapOf<String, @Composable () -> Unit>(
                "setup-phone" to setup(SetupState(needsPhone = true)),
                "setup-notifications" to setup(SetupState(canPair = true, canNotify = false)),
                "setup-developer" to setup(SetupState(canPair = true, hasDeveloperOptions = false)),
                "setup-wrong-code" to setup(SetupState(canPair = true, pairing = Pairing.WrongCode)),
                "setup-stuck" to setup(SetupState(helper = HelperState.Stuck)),
                "setup-done" to setup(SetupState(helper = HelperState.On)),
                "setup-icon" to setup(SetupState(helper = HelperState.On, showsIcon = true)),
                "setup-on-demand" to setup(SetupState(helper = HelperState.OnDemand, shizuku = ShizukuState.Ready)),
                "helper" to home(HomeState(Connection.Standalone5g, Route.Helper, notice = Notice.Confirmed, showCallWarning = true)),
                "helper-checking" to home(HomeState(Connection.FourG, Route.Helper, checking = true, showCallWarning = true)),
                "weak" to home(oneTap.copy(Connection.Standalone5g, held = true, showCallWarning = true, weak5g = true, callsOver5g = true)),
                "other-sim" to home(oneTap.copy(Connection.FourG, sims = twoSims, slot = 1, alsoOn = twoSims[0])),
                "speed-next" to { SpeedScreen(SpeedState(results = speeds - Side.With4g), {}, {}, {}, {}, {}) },
                "speed-empty" to { SpeedScreen(SpeedState(needsPhonePermission = true, cannotFloat = true), {}, {}, {}, {}, {}) },
                "speed-measuring" to { SpeedScreen(SpeedState(measuring = true, now = Speed(412_000_000, 3_400_000), results = mapOf(Side.Standalone5g to Speed(412_000_000))), {}, {}, {}, {}, {}) },
                "speed-wifi" to { Box(Modifier.size(180.dp, 120.dp)) { FloatingSpeed(SpeedState(measuring = true, onWifi = true)) } },
                "no-way-to-switch" to home(HomeState(Connection.FourG, canSetUpOneTap = false, notice = Notice.NoHiddenScreen)),
            ) + (Notice.entries - Notice.Confirmed).associate { "notice-$it" to home(oneTap.copy(notice = it)) } +
                ShizukuState.entries.associate { "setup-$it" to setup(SetupState(shizuku = it)) }

        private val screens = main + lightOnly

        fun picturesOf(vararg looks: String) = looks.flatMap { look ->
            (if (look == "light") screens else main).keys.map { arrayOf(look, it) }
        }
    }
}
