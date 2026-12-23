package fx.stay5g.app.setup

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import fx.stay5g.app.Page
import fx.stay5g.app.R
import fx.stay5g.app.canOfferTile
import fx.stay5g.app.offerTile
import fx.stay5g.app.openLink
import fx.stay5g.designsystem.Space
import fx.stay5g.designsystem.StayTheme
import fx.stay5g.network.ShizukuShell
import fx.stay5g.network.ShizukuState
import kotlinx.coroutines.launch
import fx.stay5g.designsystem.R as DesignR

private const val PLAY = "https://play.google.com/store/apps/details?id=${ShizukuShell.SHIZUKU_PACKAGE}"
private const val GITHUB = "https://github.com/RikkaApps/Shizuku/releases"

@Composable
fun SetupScreen(state: ShizukuState, helper: Boolean, onAllow: () -> Unit, onSetUpHelper: suspend () -> Boolean, onBack: () -> Unit) =
    Page(stringResource(R.string.setup_title), onBack) {
        val context = LocalContext.current
        val supported = state != ShizukuState.Unsupported
        Text(stringResource(if (supported) R.string.setup_intro else R.string.setup_unsupported), style = MaterialTheme.typography.bodyLarge)
        if (supported) {
            Step(1, state, ShizukuState.NotInstalled, R.string.setup_install, R.string.setup_install_more) {
                Button({ context.openLink(PLAY) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.google_play)) }
                FilledTonalButton({ context.openLink(GITHUB) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.github)) }
            }
            Step(2, state, ShizukuState.NotRunning, R.string.setup_start, R.string.setup_start_more) {
                Button(
                    { context.packageManager.getLaunchIntentForPackage(ShizukuShell.SHIZUKU_PACKAGE)?.let(context::startActivity) },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.open_shizuku)) }
            }
            Step(3, state, ShizukuState.NotAllowed, R.string.setup_allow, R.string.setup_allow_more) {
                Button(onAllow, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.allow)) }
            }
            HelperStep(state == ShizukuState.Ready, helper, onSetUpHelper)
        }
        val ready = helper || state == ShizukuState.Ready
        AnimatedVisibility(ready) {
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Text(
                    stringResource(R.string.setup_ready),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                )
                Text(
                    stringResource(if (helper) R.string.setup_ready_anywhere else R.string.setup_ready_more),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        if (ready && canOfferTile) {
            Button(context::offerTile, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.tile_add)) }
        }
        if (state >= ShizukuState.NotRunning) KeepRunning()
    }

/** For the times without Shizuku. It has to run once for this. */
@Composable
private fun HelperStep(now: Boolean, done: Boolean, onSetUp: suspend () -> Boolean) {
    val scope = rememberCoroutineScope()
    var refused by remember { mutableStateOf(false) }
    Step(4, now && !done, done, R.string.helper_setup, R.string.helper_setup_more) {
        Button({ scope.launch { refused = !onSetUp() } }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.helper_allow)) }
        if (refused) {
            Text(
                stringResource(R.string.helper_refused),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Composable
private fun KeepRunning() = Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
    val context = LocalContext.current
    Text(stringResource(R.string.setup_stops), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLargeEmphasized)
    Text(stringResource(R.string.setup_stops_more), style = MaterialTheme.typography.bodyLarge)
    FilledTonalButton(
        {
            try {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                // Turned off, or hidden by the maker. The text says where to look.
            }
        },
        shapes = ButtonDefaults.shapes(),
    ) { Text(stringResource(R.string.developer_options)) }
}

@Composable
private fun Step(number: Int, state: ShizukuState, waitingFor: ShizukuState, title: Int, help: Int, buttons: @Composable () -> Unit) =
    Step(number, now = state == waitingFor, done = state > waitingFor, title, help, buttons)

/** Shows its help only while it is the step to do. */
@Composable
private fun Step(
    number: Int,
    now: Boolean,
    done: Boolean,
    title: Int,
    help: Int,
    buttons: @Composable () -> Unit,
) = Row(horizontalArrangement = Arrangement.spacedBy(Space.medium)) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(40.dp).background(if (now) colors.primary else colors.surfaceContainerHighest, CircleShape),
        Alignment.Center,
    ) {
        val tint = if (now) colors.onPrimary else colors.onSurfaceVariant
        if (done) {
            Icon(painterResource(DesignR.drawable.ic_check), stringResource(R.string.step_done), tint = tint)
        } else {
            Text("$number", color = tint, style = MaterialTheme.typography.titleMediumEmphasized)
        }
    }
    Column(Modifier.weight(1f).padding(top = 6.dp)) {
        Text(
            stringResource(title),
            color = if (now) colors.onSurface else colors.onSurfaceVariant,
            style = MaterialTheme.typography.titleLargeEmphasized,
        )
        AnimatedVisibility(now) {
            Column(Modifier.padding(top = Space.small), Arrangement.spacedBy(Space.medium)) {
                Text(stringResource(help), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small)) { buttons() }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun SetupPreview() = StayTheme { SetupScreen(ShizukuState.Ready, helper = false, {}, { true }, {}) }
