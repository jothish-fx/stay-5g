package fx.stay5g.app.home

import android.app.PictureInPictureParams
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fx.stay5g.app.R
import fx.stay5g.designsystem.ModeChoice
import fx.stay5g.designsystem.Space
import fx.stay5g.network.Sim
import kotlinx.coroutines.flow.StateFlow

/**
 * Shrinks the app to a small window with the steps when the hidden screen opens over it.
 * Where picture-in-picture is missing or turned off, nothing happens.
 */
@Composable
fun FloatingSteps(state: StateFlow<HomeState>, onClosed: () -> Unit) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    var small by remember { mutableStateOf(activity.isInPictureInPictureMode) }
    DisposableEffect(activity) {
        val leaving = Runnable {
            if (state.value.floating != null && !activity.enterPictureInPictureMode(params)) onClosed()
        }
        val changed = Consumer<PictureInPictureModeChangedInfo> {
            small = it.isInPictureInPictureMode
            if (!small) onClosed()
        }
        activity.addOnUserLeaveHintListener(leaving)
        activity.addOnPictureInPictureModeChangedListener(changed)
        onDispose {
            activity.removeOnUserLeaveHintListener(leaving)
            activity.removeOnPictureInPictureModeChangedListener(changed)
        }
    }
    val now by state.collectAsStateWithLifecycle()
    val purpose = now.floating
    if (small && purpose != null) FloatingStepsContent(purpose, now.sims.find { it.slot == now.slot })
}

private val params = PictureInPictureParams.Builder().setAspectRatio(Rational(3, 2)).build()

/** Few words, sized to fit, because the window is tiny and can't scroll. */
@Composable
fun FloatingStepsContent(purpose: ModeChoice, sim: Sim?) = Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.primaryContainer) {
    val steps = listOf(
        if (sim == null) stringResource(R.string.floating_sim) else stringResource(R.string.floating_this_sim, sim.slot, sim.name),
        stringResource(R.string.floating_find),
        stringResource(if (purpose == ModeChoice.FiveGOnly) R.string.floating_nr else R.string.floating_all),
        stringResource(R.string.floating_return),
    )
    Text(
        steps.withIndex().joinToString("\n") { (index, step) -> "${index + 1}. $step" },
        Modifier.padding(Space.small).wrapContentHeight(),
        autoSize = TextAutoSize.StepBased(minFontSize = 4.sp, maxFontSize = 24.sp),
        lineHeight = 1.4.em,
        softWrap = false,
    )
}
