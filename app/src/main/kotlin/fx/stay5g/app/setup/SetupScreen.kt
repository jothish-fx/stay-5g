package fx.stay5g.app.setup

import android.content.Intent
import android.net.Uri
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
import fx.stay5g.designsystem.R as DesignR

private const val PLAY = "https://play.google.com/store/apps/details?id=${ShizukuShell.SHIZUKU_PACKAGE}"
private const val GITHUB = "https://github.com/RikkaApps/Shizuku/releases"

@Composable
fun SetupScreen(state: ShizukuState, helper: Boolean, onAllow: () -> Unit, onBack: () -> Unit) =
    Page(stringResource(R.string.setup_title), onBack) {
        val context = LocalContext.current
        Text(stringResource(R.string.setup_intro), style = MaterialTheme.typography.bodyLarge)
        TapHelper(helper)
        if ((helper || state == ShizukuState.Ready) && canOfferTile) {
            Button(context::offerTile, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.tile_add)) }
        }
        Way(R.string.shizuku, if (state == ShizukuState.Unsupported) R.string.setup_unsupported else R.string.setup_shizuku)
        if (state == ShizukuState.Unsupported) return@Page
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
        AnimatedVisibility(state == ShizukuState.Ready) {
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Text(
                    stringResource(R.string.setup_ready),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                )
                Text(stringResource(R.string.setup_ready_more), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }

@Composable
private fun TapHelper(on: Boolean) {
    val context = LocalContext.current
    Way(R.string.helper, R.string.helper_text)
    Text(stringResource(R.string.helper_privacy), style = MaterialTheme.typography.bodyLarge)
    if (on) {
        Text(
            stringResource(R.string.helper_on),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleLargeEmphasized,
        )
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        val open = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        if (on) {
            FilledTonalButton(open, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.helper_turn_off)) }
        } else {
            Button(open, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.helper_turn_on)) }
            FilledTonalButton(
                {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                    )
                },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.app_info)) }
        }
    }
    if (!on) {
        Text(stringResource(R.string.helper_blocked), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Way(title: Int, text: Int) = Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
    Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmallEmphasized)
    Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
}

/** Shows its help only while it is the step to do. [waitingFor] is the state this step gets you out of. */
@Composable
private fun Step(
    number: Int,
    state: ShizukuState,
    waitingFor: ShizukuState,
    title: Int,
    help: Int,
    buttons: @Composable () -> Unit,
) = Row(horizontalArrangement = Arrangement.spacedBy(Space.medium)) {
    val done = state > waitingFor
    val now = state == waitingFor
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
private fun SetupPreview() = StayTheme { SetupScreen(ShizukuState.NotRunning, helper = false, {}, {}) }
