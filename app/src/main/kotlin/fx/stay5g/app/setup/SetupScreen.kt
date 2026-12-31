package fx.stay5g.app.setup

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import fx.stay5g.app.Page
import fx.stay5g.app.R
import fx.stay5g.app.canOfferTile
import fx.stay5g.app.home.OneTap
import fx.stay5g.app.home.beforeAndroid17
import fx.stay5g.app.home.noWifiText
import fx.stay5g.app.home.noWifiTitle
import fx.stay5g.app.offerTile
import fx.stay5g.designsystem.MessageCard
import fx.stay5g.designsystem.OpeningRow
import fx.stay5g.designsystem.RowGroup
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
    val usbDebugging: Boolean = true,
    val onWifi: Boolean = true,
    val pairing: Pairing? = null,
    val oneTap: OneTap = OneTap.NeedsSetup,
)

enum class SetupAction {
    AllowPhone,
    AllowNotifications,
    OpenAboutPhone,
    OpenWifi,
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
    AnimatedVisibility(ready) { Ready(onBack) }
    when {
        ready || kept -> {
            if (state.needsPhone) StepList(listOf(SetupStep.Phone), state, onAction)
            if (kept) KeptKey(state, onAction) else DebuggingOff { onAction(SetupAction.TurnDebuggingOff) }
        }
        else -> {
            Text(stringResource(R.string.setup_intro), style = MaterialTheme.typography.bodyLarge)
            StepList(stepsFor(state.canPair, beforeAndroid17), state, onAction)
            Text(
                stringResource(R.string.setup_stops),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            RowGroup {
                OpeningRow(DesignR.drawable.ic_info, stringResource(R.string.setup_stops_title)) {
                    listOf(R.string.setup_stops_restart, R.string.setup_stops_usb, R.string.setup_stops_computer).forEach { Text(stringResource(it)) }
                }
                if (!state.needsPhone) {
                    OpeningRow(
                        DesignR.drawable.ic_computer,
                        stringResource(R.string.way_computer),
                        stringResource(R.string.way_computer_more),
                        startsOpen = !state.canPair,
                    ) { WithComputer() }
                }
            }
        }
    }
}

@Composable
private fun KeptKey(state: SetupState, onAction: (SetupAction) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Space.medium)) {
    val container = MaterialTheme.colorScheme.surfaceContainer
    when (state.oneTap) {
        OneTap.DebuggingOff -> {
            MessageCard(
                DesignR.drawable.ic_developer,
                stringResource(R.string.one_tap_debugging_off),
                title = stringResource(R.string.one_tap_debugging_off_title),
                container = container,
            )
            // No step for developer options first: with a kept key they were on, and Android 17 can say they are off.
            Text(stringResource(R.string.one_tap_no_options), style = MaterialTheme.typography.bodyLarge)
            if (beforeAndroid17) {
                Text(stringResource(R.string.phone_usb_title), style = MaterialTheme.typography.titleMediumEmphasized)
                Text(stringResource(R.string.phone_usb), style = MaterialTheme.typography.bodyLarge)
            }
            Buttons {
                Button({ onAction(SetupAction.OpenDebuggingSettings) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.phone_open)) }
                if (beforeAndroid17) DeveloperOptionsButton(onAction)
            }
        }
        OneTap.NoWifi -> MessageCard(DesignR.drawable.ic_wifi, stringResource(noWifiText), title = stringResource(noWifiTitle), container = container)
        else -> MessageCard(
            DesignR.drawable.ic_sync,
            stringResource(R.string.one_tap_rearming),
            title = stringResource(R.string.one_tap_rearming_title),
            container = container,
        )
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

@PreviewLightDark
@Composable
private fun SetupPreview() = StayTheme { SetupScreen(SetupState(canPair = true), {}, {}) }
