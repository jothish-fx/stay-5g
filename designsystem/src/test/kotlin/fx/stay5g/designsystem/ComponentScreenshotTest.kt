package fx.stay5g.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
@Config(qualifiers = "w360dp-h1300dp-xhdpi")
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
        ShapeState.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach {
                    Box(Modifier.background(stateColors(it).area).padding(4.dp)) {
                        when (it) {
                            ShapeState.Pentagon -> StateShape(it, "5G", Modifier.size(96.dp))
                            ShapeState.With4g -> StateShape(it, "5G", Modifier.size(96.dp), note = "+4G")
                            ShapeState.Checking -> StateShape(it, null, Modifier.size(96.dp), icon = R.drawable.ic_sync)
                            ShapeState.Plain -> StateShape(it, "3G/2G", Modifier.size(96.dp))
                            ShapeState.Hollow -> StateShape(it, null, Modifier.size(96.dp), icon = R.drawable.ic_no_signal)
                        }
                    }
                }
            }
        }
        ModeControl(ModeChoice.Automatic, "Automatic", "5G only", {})
        ModeControl(ModeChoice.FiveGOnly, "Automatic", "5G only", {})
        ModeControl(null, "Back to Automatic", "Set 5G only", {})
        CautionNote("Calls may not work, including emergency calls.", more = "If a call fails, choose Automatic and call again.")
        CautionNote("Calls over 5G is off. Calls may not work, including emergency calls.", action = "Turn on")
        MessageCard(R.drawable.ic_wifi, "Connect to Wi-Fi, and one-tap starts by itself.", title = "One-tap is waiting for Wi-Fi", container = MaterialTheme.colorScheme.surfaceContainer) {
            TextButton({}) { Text("OK") }
        }
        RowGroup {
            ActionRow(R.drawable.ic_bolt, "One-tap", "Ready") {}
            SwitchRow(R.drawable.ic_call, "Calls over 5G", "On.", on = true, enabled = true) {}
            OpeningRow(R.drawable.ic_lock, "Privacy", "No ads", startsOpen = true) { Text("Nothing leaves your phone.") }
        }
        CompareBar("5G without 4G", "412 Mbps", 1f, highlighted = true)
        CompareBar("With 4G", "86 Mbps", .21f, highlighted = false)
    }

    @Test fun light() = everyComponent("components-light")

    @Test @Config(qualifiers = "+night") fun dark() = everyComponent("components-dark")

    @Test @Config(qualifiers = "+h1900dp") fun largeText() {
        RuntimeEnvironment.setFontScale(2f)
        everyComponent("components-large-text")
    }
}
