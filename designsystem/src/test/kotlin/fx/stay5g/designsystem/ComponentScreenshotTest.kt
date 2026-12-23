package fx.stay5g.designsystem

import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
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
    /** Otherwise the checking shape turns forever. Also proves nothing moves when animations are off. */
    @Before fun animationsOff() {
        Settings.Global.putFloat(RuntimeEnvironment.getApplication().contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    }

    private fun capture(name: String, content: @Composable () -> Unit) = captureRoboImage("src/test/screenshots/$name.png") {
        StayTheme { Surface { Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) { content() } } }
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
    }

    @Test fun light() = everyComponent("components-light")

    @Test @Config(qualifiers = "+night") fun dark() = everyComponent("components-dark")

    @Test @Config(qualifiers = "+h900dp") fun largeText() {
        RuntimeEnvironment.setFontScale(2f)
        everyComponent("components-large-text")
    }
}
