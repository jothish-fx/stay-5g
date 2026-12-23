package fx.stay5g.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h700dp-xhdpi")
class ComponentScreenshotTest {
    /** Animations are off, or the checking shape would turn forever. */
    @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = object : MotionDurationScale { override val scaleFactor = 0f }))

    private fun capture(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            StayTheme { Surface { Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) { content() } } }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private fun everyComponent(name: String) = capture(name) {
        ShapeState.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                pair.forEach { StateShape(it, if (it == ShapeState.Soft) "4G" else "5G", Modifier.size(150.dp)) }
            }
        }
        ModeControl(ModeChoice.Automatic, "Automatic", "5G only", {})
        ModeControl(ModeChoice.FiveGOnly, "Automatic", "5G only", {})
        ModeControl(null, "Back to automatic", "Set 5G only", {})
        CautionNote("Calls may not work, including emergency calls.")
        CompareBar("On standalone 5G", "412 Mbps", 1f, highlighted = true)
        CompareBar("With 4G", "86 Mbps", .21f, highlighted = false)
    }

    @Test fun light() = everyComponent("components-light")

    @Test @Config(qualifiers = "+night") fun dark() = everyComponent("components-dark")

    @Test @Config(qualifiers = "+h900dp") fun largeText() {
        RuntimeEnvironment.setFontScale(2f)
        everyComponent("components-large-text")
    }
}
