package fx.stay5g.app.speed

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import fx.stay5g.app.Page
import fx.stay5g.app.R
import fx.stay5g.designsystem.CompareBar
import fx.stay5g.designsystem.Space
import fx.stay5g.designsystem.StayTheme
import java.text.NumberFormat

/** Runs in the person's own browser, by itself and without an account. Any other test works too. */
const val SPEED_TEST = "https://fast.com"

@Composable
fun SpeedScreen(
    state: SpeedState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onClear: () -> Unit,
    onAskPermission: () -> Unit,
    onBack: () -> Unit,
) =
    Page(stringResource(R.string.speed_title), onBack) {
        Text(stringResource(R.string.speed_intro), style = MaterialTheme.typography.bodyLarge)
        Comparison(R.string.speed_download, state.results) { it.down }
        Comparison(R.string.speed_upload, state.results) { it.up }
        if (state.cannotFloat) Text(stringResource(R.string.speed_cannot_float), style = MaterialTheme.typography.bodyLarge)
        when {
            state.measuring -> {
                Text(speedWords(state), style = MaterialTheme.typography.headlineSmallEmphasized)
                FilledTonalButton(onStop, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.speed_stop)) }
            }
            state.needsPhonePermission -> {
                Text(stringResource(R.string.speed_permission), style = MaterialTheme.typography.bodyLarge)
                Button(onAskPermission, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.allow_phone_access)) }
            }
            else -> {
                nextStep(state.results.keys)?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyLargeEmphasized) }
                Text(
                    stringResource(R.string.speed_before),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                    Button(onStart, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.speed_start)) }
                    if (state.results.isNotEmpty()) TextButton(onClear) { Text(stringResource(R.string.speed_clear)) }
                }
            }
        }
    }

/** What is still missing for a comparison. */
private fun nextStep(measured: Set<Side>) = when (measured.singleOrNull()) {
    Side.Standalone5g -> R.string.speed_next_4g
    Side.With4g -> R.string.speed_next_5g
    null -> null
}

@Composable
private fun Comparison(@StringRes title: Int, results: Map<Side, Speed>, of: (Speed) -> Long) =
    Column(verticalArrangement = Arrangement.spacedBy(Space.medium)) {
        Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLargeEmphasized)
        val most = results.values.maxOfOrNull(of)?.coerceAtLeast(1) ?: 1
        Side.entries.forEach { side ->
            val speed = results[side]?.let(of)?.takeIf { it > 0 }
            CompareBar(
                stringResource(if (side == Side.Standalone5g) R.string.speed_standalone else R.string.speed_with_4g),
                if (speed == null) stringResource(R.string.speed_none) else stringResource(R.string.mbps, megabits(speed)),
                (speed ?: 0) / most.toFloat(),
                highlighted = side == Side.Standalone5g,
            )
        }
    }

/** Floats over the speed test. Few words, sized to fit, because the window is tiny. */
@Composable
fun FloatingSpeed(state: SpeedState) = Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.primaryContainer) {
    Text(
        speedWords(state),
        Modifier.padding(Space.small).wrapContentHeight(),
        autoSize = TextAutoSize.StepBased(minFontSize = 4.sp, maxFontSize = 24.sp),
        lineHeight = 1.4.em,
        softWrap = false,
    )
}

@Composable
private fun speedWords(state: SpeedState) =
    if (state.onWifi) stringResource(R.string.speed_on_wifi)
    else stringResource(R.string.speed_now, megabits(state.now.down), megabits(state.now.up))

/** One decimal, but only where it says something. */
internal fun megabits(bits: Long): String {
    val megabits = bits / 1_000_000.0
    return NumberFormat.getInstance().apply { maximumFractionDigits = if (megabits < 10) 1 else 0 }.format(megabits)
}

@PreviewLightDark
@Composable
private fun SpeedPreview() = StayTheme {
    SpeedScreen(
        SpeedState(results = mapOf(Side.Standalone5g to Speed(412_000_000, 38_000_000), Side.With4g to Speed(86_000_000, 21_000_000))),
        {}, {}, {}, {}, {},
    )
}
