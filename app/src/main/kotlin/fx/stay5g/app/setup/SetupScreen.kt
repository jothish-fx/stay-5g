package fx.stay5g.app.setup

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import fx.stay5g.app.home.OneTap
import fx.stay5g.app.home.beforeAndroid17
import fx.stay5g.app.home.noWifiText
import fx.stay5g.app.offerTile
import fx.stay5g.designsystem.Space
import fx.stay5g.designsystem.StayTheme
import fx.stay5g.network.adb.Pairing
import fx.stay5g.network.selfhost.ServerState
import fx.stay5g.designsystem.R as DesignR

@Immutable
data class SetupState(
    val needsPhone: Boolean = false,
    val server: ServerState = ServerState.NeedsSetup,
    val canPair: Boolean = false,
    val canNotify: Boolean = true,
    val hasDeveloperOptions: Boolean = true,
    val pairing: Pairing? = null,
    val oneTap: OneTap = OneTap.NeedsSetup,
)

enum class SetupAction {
    AllowPhone,
    AllowNotifications,
    OpenAboutPhone,
    OpenWirelessDebugging,
    OpenDeveloperOptions,
    TurnDebuggingOff,
    /** Only shows the page. A kept key needs no code. */
    OpenDebuggingSettings,
}

@Composable
fun SetupScreen(
    state: SetupState,
    onAction: (SetupAction) -> Unit,
    onBack: () -> Unit,
) = Page(stringResource(R.string.setup_title), onBack) {
    val ready = state.server == ServerState.Ready
    // A kept key brings one-tap back, so there is no setup to show.
    val kept = !ready && state.oneTap in listOf(OneTap.ReArming, OneTap.DebuggingOff, OneTap.NoWifi)
    if (!ready && !kept) Text(stringResource(R.string.setup_intro), style = MaterialTheme.typography.bodyLarge)
    AnimatedVisibility(ready) { Ready(onBack) }
    if (!ready || state.needsPhone) {
        Step(1, state.needsPhone, !state.needsPhone, R.string.setup_phone, R.string.setup_phone_more) {
            Button({ onAction(SetupAction.AllowPhone) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.allow)) }
        }
    }
    if (kept) {
        KeptKey(state, onAction)
    } else if (!ready) {
        Step(2, now = !state.needsPhone, done = false, R.string.setup_permission, R.string.setup_permission_more)
        if (!state.needsPhone) Ways(state, onAction)
    } else {
        DebuggingOff { onAction(SetupAction.TurnDebuggingOff) }
    }
}

@Composable
private fun KeptKey(state: SetupState, onAction: (SetupAction) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Space.medium)) {
    Text(
        stringResource(
            when (state.oneTap) {
                OneTap.DebuggingOff -> R.string.one_tap_debugging_off
                OneTap.NoWifi -> noWifiText
                else -> R.string.one_tap_rearming
            },
        ),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyLarge,
    )
    // No step for developer options first: with a kept key they were on, and Android 17 can say they are off.
    if (state.oneTap == OneTap.DebuggingOff) {
        if (beforeAndroid17) Text(stringResource(R.string.phone_usb), style = MaterialTheme.typography.bodyLarge)
        Buttons {
            Button({ onAction(SetupAction.OpenDebuggingSettings) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.phone_open)) }
            if (beforeAndroid17) DeveloperOptionsButton(onAction)
        }
    }
}

@Composable
private fun Ready(onDone: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Space.medium)) {
    val context = LocalContext.current
    Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        Text(
            stringResource(R.string.setup_ready),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.headlineSmallEmphasized,
        )
        Text(stringResource(R.string.setup_ready_more), style = MaterialTheme.typography.bodyLarge)
    }
    Buttons {
        Button(onDone, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.done)) }
        if (canOfferTile) {
            FilledTonalButton(context::offerTile, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.tile_add)) }
        }
    }
}

/** Pairing takes developer options, and some bank apps refuse to open while those are on. */
@Composable
private fun DebuggingOff(onTurnOff: () -> Unit) = Section(R.string.debugging_title) {
    var isOff by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.debugging_more), style = MaterialTheme.typography.bodyLarge)
    if (isOff) {
        Text(
            stringResource(R.string.debugging_is_off),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleMediumEmphasized,
        )
    } else {
        FilledTonalButton(
            {
                onTurnOff()
                isOff = true
            },
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.debugging_turn_off)) }
    }
}

@Composable
private fun Section(title: Int, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
    Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLargeEmphasized)
    content()
}

/** Shows its help only while it is the step to do. */
@Composable
private fun Step(
    number: Int,
    now: Boolean,
    done: Boolean,
    title: Int,
    help: Int,
    button: (@Composable () -> Unit)? = null,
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
                button?.invoke()
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun SetupPreview() = StayTheme { SetupScreen(SetupState(), {}, {}) }
