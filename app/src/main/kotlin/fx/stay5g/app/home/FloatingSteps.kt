package fx.stay5g.app.home

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import fx.stay5g.app.R
import fx.stay5g.designsystem.ModeChoice
import fx.stay5g.designsystem.Space
import fx.stay5g.network.Sim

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
