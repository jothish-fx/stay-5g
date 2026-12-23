package fx.stay5g.app.setup

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import fx.stay5g.app.openAppInfo
import fx.stay5g.app.openLink
import fx.stay5g.designsystem.Space
import fx.stay5g.designsystem.StayTheme
import fx.stay5g.network.HelperState
import fx.stay5g.network.ShizukuShell
import fx.stay5g.network.ShizukuState
import kotlinx.coroutines.launch
import fx.stay5g.designsystem.R as DesignR

private const val PLAY = "https://play.google.com/store/apps/details?id=${ShizukuShell.SHIZUKU_PACKAGE}"
private const val GITHUB = "https://github.com/RikkaApps/Shizuku/releases"

@Immutable
data class SetupState(
    val needsPhone: Boolean = false,
    val helper: HelperState = HelperState.Off,
    val showsIcon: Boolean = false,
    val shizuku: ShizukuState = ShizukuState.NotInstalled,
)

@Composable
fun SetupScreen(
    state: SetupState,
    onAllowPhone: () -> Unit,
    onOpenSwitch: () -> Unit,
    onAllowShizuku: () -> Unit,
    onSetUpOnDemand: suspend () -> Boolean,
    onBack: () -> Unit,
) = Page(stringResource(R.string.setup_title), onBack) {
    val context = LocalContext.current
    val ready = state.helper.isSetUp || state.shizuku == ShizukuState.Ready
    if (!ready) Text(stringResource(R.string.setup_intro), style = MaterialTheme.typography.bodyLarge)
    AnimatedVisibility(state.showsIcon) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
            Text(stringResource(R.string.setup_icon), style = MaterialTheme.typography.bodyLarge)
            FilledTonalButton(onOpenSwitch, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.setup_icon_remove)) }
        }
    }
    Step(1, state.needsPhone, !state.needsPhone, R.string.setup_phone, R.string.setup_phone_more) {
        Button(onAllowPhone, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.allow)) }
    }
    SwitchStep(state, onOpenSwitch)
    AnimatedVisibility(ready) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.medium)) {
            Ready(state.helper)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                Button(onBack, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.done)) }
                if (canOfferTile) {
                    FilledTonalButton(context::offerTile, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.tile_add)) }
                }
            }
        }
    }
    if (state.shizuku != ShizukuState.Unsupported) WithShizuku(state, onAllowShizuku, onSetUpOnDemand)
}

/** Android has no way to ask for this in the app, so it says what to tap there. */
@Composable
private fun SwitchStep(state: SetupState, onOpen: () -> Unit) {
    val context = LocalContext.current
    val stuck = state.helper == HelperState.Stuck
    var tried by rememberSaveable { mutableStateOf(false) }
    val steps = listOfNotNull(
        R.string.switch_samsung.takeIf { Build.MANUFACTURER.equals("samsung", ignoreCase = true) },
        R.string.switch_find,
        if (stuck) R.string.switch_again else R.string.switch_on,
        R.string.switch_allow,
    )
    Step(2, now = !state.needsPhone && !state.helper.isSetUp, done = state.helper.isSetUp, R.string.setup_switch, R.string.setup_switch_more) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
            steps.forEachIndexed { i, step -> Text("${i + 1}. ${stringResource(step)}", style = MaterialTheme.typography.bodyLarge) }
            Text(
                stringResource(R.string.setup_switch_note),
                Modifier.padding(vertical = Space.small),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                {
                    tried = true
                    onOpen()
                },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.setup_switch_open)) }
            if (tried && !stuck && !state.showsIcon) {
                Text(stringResource(R.string.switch_blocked), Modifier.padding(top = Space.medium), style = MaterialTheme.typography.bodyLarge)
                FilledTonalButton(context::openAppInfo, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.app_info)) }
            }
        }
    }
}

@Composable
private fun Ready(helper: HelperState) = Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
    Text(
        stringResource(R.string.setup_ready),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.headlineSmallEmphasized,
    )
    Text(
        stringResource(if (helper.isSetUp) R.string.setup_ready_anywhere else R.string.setup_ready_more),
        style = MaterialTheme.typography.bodyLarge,
    )
}

@Composable
private fun WithShizuku(state: SetupState, onAllow: () -> Unit, onSetUpOnDemand: suspend () -> Boolean) {
    val context = LocalContext.current
    var shown by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
        Text(stringResource(R.string.setup_more), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLargeEmphasized)
        Text(stringResource(R.string.setup_more_text), style = MaterialTheme.typography.bodyLarge)
        if (!shown) FilledTonalButton({ shown = true }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.setup_more_show)) }
    }
    if (!shown) return
    Step(1, state.shizuku, ShizukuState.NotInstalled, R.string.setup_install, R.string.setup_install_more) {
        Button({ context.openLink(PLAY) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.google_play)) }
        FilledTonalButton({ context.openLink(GITHUB) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.github)) }
    }
    Step(2, state.shizuku, ShizukuState.NotRunning, R.string.setup_start, R.string.setup_start_more) {
        Button(
            { context.packageManager.getLaunchIntentForPackage(ShizukuShell.SHIZUKU_PACKAGE)?.let(context::startActivity) },
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.open_shizuku)) }
    }
    Step(3, state.shizuku, ShizukuState.NotAllowed, R.string.setup_allow, R.string.setup_allow_more) {
        Button(onAllow, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.allow)) }
    }
    OnDemandStep(state.shizuku == ShizukuState.Ready, state.helper == HelperState.OnDemand, onSetUpOnDemand)
    if (state.shizuku >= ShizukuState.NotRunning) KeepRunning()
}

@Composable
private fun OnDemandStep(now: Boolean, done: Boolean, onSetUp: suspend () -> Boolean) {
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
private fun SetupPreview() = StayTheme { SetupScreen(SetupState(), {}, {}, {}, { true }, {}) }
