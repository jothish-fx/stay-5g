package fx.stay5g.app.home

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fx.stay5g.app.R
import fx.stay5g.designsystem.CautionNote
import fx.stay5g.designsystem.ModeChoice
import fx.stay5g.designsystem.ModeControl
import fx.stay5g.designsystem.ShapeState
import fx.stay5g.designsystem.Space
import fx.stay5g.designsystem.StateShape
import fx.stay5g.designsystem.StayTheme
import fx.stay5g.network.Connection
import fx.stay5g.designsystem.R as DesignR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    latest: HomeState,
    onAction: (HomeAction) -> Unit,
    onAskPermission: () -> Unit,
    onSetup: () -> Unit,
    onSpeed: () -> Unit,
    onAbout: () -> Unit,
) {
    // The phone can leave 5G again before the message about it is gone.
    val on4g = latest.connection == Connection.FourG || latest.connection == Connection.FiveGWith4g
    val state = if (on4g && latest.notice == Notice.Confirmed) latest.copy(notice = null) else latest
    var sheet by rememberSaveable { mutableStateOf<ModeChoice?>(null) }
    ResultHaptics(state)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onSpeed) { Icon(painterResource(DesignR.drawable.ic_speed), stringResource(R.string.speed_title)) }
                    IconButton(onAbout) { Icon(painterResource(DesignR.drawable.ic_info), stringResource(R.string.about)) }
                },
            )
        },
    ) { padding ->
        Panes(
            padding,
            status = { shape -> Status(state, shape, onAskPermission) },
            controls = {
                SimPicker(state, onAction)
                Results(state, onAction, onAskPermission, onSetup, onUseHiddenScreen = { sheet = it })
                // No point offering setup on a phone whose hidden screen is missing too.
                val canSetUp = state.canSetUpOneTap || state.notice != Notice.NoHiddenScreen
                if (state.route == Route.HiddenScreen && canSetUp) {
                    when (state.oneTap) {
                        OneTap.ReArming -> Text(stringResource(R.string.one_tap_rearming))
                        OneTap.DebuggingOff -> {
                            Text(stringResource(R.string.one_tap_debugging_off))
                            Button(onSetup, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.one_tap_fix)) }
                        }
                        OneTap.NoWifi -> Text(stringResource(R.string.one_tap_no_wifi))
                        else -> Button(onSetup, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.set_up_one_tap)) }
                    }
                }
                Controls(state, onAction, onUseHiddenScreen = { sheet = it })
                CallsOver5g(state, onAction)
            },
        )
    }

    sheet?.let { purpose ->
        HiddenScreenSheet(
            purpose,
            state.sims.find { it.slot == state.slot },
            onOpen = {
                sheet = null
                onAction(HomeAction.OpenHiddenScreen(purpose))
            },
            onDismiss = { sheet = null },
        )
    }
}

/** Controls at the bottom, within reach of a thumb, or beside the status when there is room. */
@Composable
private fun Panes(padding: PaddingValues, status: @Composable (shape: Dp) -> Unit, controls: @Composable () -> Unit) =
    BoxWithConstraints(Modifier.fillMaxSize().padding(padding), Alignment.TopCenter) {
        val height = maxHeight
        // Smaller when the words need the room.
        val shape = (if (LocalDensity.current.fontScale > 1.3f) 160.dp else 232.dp).coerceAtMost(height * .45f)
        val pane = Modifier.verticalScroll(rememberScrollState()).heightIn(min = height).padding(Space.large)
        if (maxWidth >= 600.dp) {
            Row(Modifier.fillMaxSize(), Arrangement.Center) {
                Column(pane.weight(1f), Arrangement.Center, Alignment.CenterHorizontally) { status(shape) }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).heightIn(min = height).padding(Space.large),
                    Arrangement.spacedBy(Space.medium, Alignment.CenterVertically),
                    Alignment.CenterHorizontally,
                ) { controls() }
            }
        } else {
            Column(pane, Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                Column(Modifier.padding(vertical = Space.medium), horizontalAlignment = Alignment.CenterHorizontally) { status(shape) }
                Column(
                    Modifier.widthIn(max = Space.contentWidth),
                    Arrangement.spacedBy(Space.medium),
                    Alignment.CenterHorizontally,
                ) { controls() }
            }
        }
    }

@Composable
private fun Status(state: HomeState, shape: Dp, onAskPermission: () -> Unit) {
    val words = wordsFor(state.connection)
    StateShape(
        when {
            state.checking -> ShapeState.Checking
            state.connection == Connection.Standalone5g -> ShapeState.Pentagon
            state.connection == Connection.NoService -> ShapeState.Hollow
            else -> ShapeState.Soft
        },
        label = stringResource(if (state.checking) R.string.short_5g else words.short),
        modifier = Modifier.size(shape),
    )
    Column(
        Modifier.padding(top = Space.large).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(Space.small),
        Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(if (state.checking) R.string.checking else words.title),
            Modifier.semantics { heading() },
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.headlineMediumEmphasized,
        )
        val more = when {
            state.checking -> R.string.checking_more
            state.needsPhonePermission -> R.string.unknown_permission
            // The warning shows while 5G only is meant to be on, but a notice can be about leaving it.
            state.showCallWarning && state.notice == null && (state.connection == Connection.FourG || state.connection == Connection.FiveGWith4g) ->
                R.string.not_in_effect
            state.showCallWarning && state.connection == Connection.NoService && (state.notice == null || state.notice == Notice.Confirmed) ->
                R.string.no_signal_on_5g_only
            state.weak5g && state.connection == Connection.Standalone5g -> R.string.weak_5g
            else -> words.more
        }
        if (more != null) {
            Text(
                stringResource(more),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
    // The notice has the same button.
    if (state.needsPhonePermission && state.notice != Notice.NeedsPermission) {
        TextButton(onAskPermission) { Text(stringResource(R.string.allow_phone_access)) }
    }
}

private class Words(@StringRes val short: Int, @StringRes val title: Int, @StringRes val more: Int? = null)

private fun wordsFor(connection: Connection) = when (connection) {
    Connection.Standalone5g -> Words(R.string.short_5g, R.string.standalone_5g, R.string.standalone_5g_more)
    Connection.FiveGWith4g -> Words(R.string.short_5g, R.string.five_g_with_4g, R.string.five_g_with_4g_more)
    Connection.FourG -> Words(R.string.short_4g, R.string.four_g)
    Connection.Older -> Words(R.string.short_older, R.string.older)
    Connection.NoService -> Words(R.string.short_none, R.string.no_service)
    Connection.Unknown -> Words(R.string.short_unknown, R.string.unknown)
}

@Composable
private fun SimPicker(state: HomeState, onAction: (HomeAction) -> Unit) {
    if (state.sims.size < 2) return
    FlowRow(Modifier.selectableGroup(), Arrangement.spacedBy(Space.small, Alignment.CenterHorizontally)) {
        state.sims.forEach { sim ->
            FilterChip(
                selected = sim.slot == state.slot,
                onClick = { onAction(HomeAction.PickSim(sim.slot)) },
                enabled = !state.checking,
                label = { Text(sim.name.ifBlank { stringResource(R.string.sim_number, sim.slot + 1) }) },
            )
        }
    }
}

@Composable
private fun Results(
    state: HomeState,
    onAction: (HomeAction) -> Unit,
    onAskPermission: () -> Unit,
    onSetup: () -> Unit,
    onUseHiddenScreen: (ModeChoice) -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        state.notice,
        transitionSpec = {
            fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) using
                SizeTransform(clip = false) { _, _ -> motion.defaultSpatialSpec() }
        },
        label = "notice",
    ) { notice ->
        if (notice != null) {
            NoticeCard(
                when {
                    notice == Notice.NoHiddenScreen && !state.canSetUpOneTap -> R.string.no_way_to_switch
                    else -> textFor(notice)
                },
                notice,
                onDismiss = { onAction(HomeAction.DismissNotice) },
                action = when (notice) {
                    Notice.NeedsPermission -> R.string.allow_phone_access to onAskPermission
                    Notice.NeedsSetup -> R.string.set_up_one_tap to onSetup
                    Notice.NoHiddenScreen -> (R.string.set_up_one_tap to onSetup).takeIf { state.canSetUpOneTap }
                    // The phone kept its mode, so what was asked for is the other one.
                    Notice.Ignored, Notice.ScreenFailed -> R.string.use_network_screen to {
                        onUseHiddenScreen(if (state.isOn == true) ModeChoice.Automatic else ModeChoice.FiveGOnly)
                    }
                    Notice.Unfinished, Notice.ScreenUnsure -> R.string.use_network_screen to { onUseHiddenScreen(ModeChoice.Automatic) }
                    Notice.ConfirmAutomatic -> R.string.yes to { onAction(HomeAction.ConfirmedOff) }
                    Notice.Confirm5gOnly -> R.string.no to { onAction(HomeAction.ConfirmedOff) }
                    else -> null
                },
            )
        }
    }
    val enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec())
    val exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.defaultSpatialSpec())
    AnimatedVisibility(state.blocked5g && !state.checking, enter = enter, exit = exit) {
        Message(R.string.blocked_5g) {
            TextButton({ onAction(HomeAction.Allow5g) }) { Text(stringResource(R.string.allow_5g)) }
        }
    }
    AnimatedVisibility(state.showCallWarning, enter = enter, exit = exit) {
        CautionNote(stringResource(if (state.callsOver5g == false) R.string.call_warning_off else R.string.call_warning))
    }
    state.alsoOn?.let { sim ->
        CautionNote(stringResource(R.string.call_warning_other, sim.name.ifBlank { stringResource(R.string.sim_number, sim.slot + 1) }))
    }
}

private fun textFor(notice: Notice) = when (notice) {
    Notice.Confirmed -> R.string.confirmed
    Notice.SwitchedBack -> R.string.switched_back
    Notice.NeedsPermission -> R.string.needs_permission
    Notice.NeedsSetup -> R.string.needs_setup
    Notice.Ignored -> R.string.ignored
    Notice.NoService -> R.string.no_5g_service
    Notice.LostControl -> R.string.lost_control
    Notice.Unreadable -> R.string.unreadable
    Notice.SwitchUndone -> R.string.switch_undone
    Notice.NoHiddenScreen -> R.string.no_hidden_screen
    Notice.Allowed5g -> R.string.allowed_5g
    Notice.StillBlocked -> R.string.still_blocked
    Notice.Refused -> R.string.refused
    Notice.InCall -> R.string.in_call
    Notice.Retrying -> R.string.retrying
    Notice.Unfinished -> R.string.unfinished
    Notice.ConfirmAutomatic -> R.string.confirm_automatic
    Notice.Confirm5gOnly -> R.string.confirm_5g_only
    Notice.CallsUnchanged -> R.string.calls_unchanged
    Notice.ScreenFailed -> R.string.screen_failed
    Notice.ScreenUnsure -> R.string.screen_unsure
}

@Composable
private fun NoticeCard(@StringRes text: Int, notice: Notice, onDismiss: () -> Unit, action: Pair<Int, () -> Unit>?) = Message(text) {
    val dismiss = when (notice) {
        Notice.ConfirmAutomatic -> R.string.not_yet
        Notice.Confirm5gOnly -> R.string.yes
        else -> R.string.ok
    }
    TextButton(onDismiss) { Text(stringResource(dismiss)) }
    if (action != null) TextButton(action.second) { Text(stringResource(action.first)) }
}

@Composable
private fun Message(@StringRes text: Int, buttons: @Composable () -> Unit) = Surface(
    Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    Column(Modifier.padding(start = Space.medium, top = Space.medium, end = Space.small, bottom = Space.small)) {
        Text(
            stringResource(text),
            Modifier.padding(end = Space.small).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyLarge,
        )
        FlowRow(Modifier.align(Alignment.End)) { buttons() }
    }
}

@Composable
private fun Controls(state: HomeState, onAction: (HomeAction) -> Unit, onUseHiddenScreen: (ModeChoice) -> Unit) {
    val oneTap = state.route != Route.HiddenScreen || state.checking
    val selected = when {
        state.checking -> ModeChoice.FiveGOnly
        state.isOn == null -> null
        state.isOn == true -> ModeChoice.FiveGOnly
        else -> ModeChoice.Automatic
    }
    val isSure = state.checking || state.held != null
    ModeControl(
        selected,
        automatic = stringResource(if (oneTap) R.string.automatic else R.string.back_to_automatic),
        fiveGOnly = stringResource(if (oneTap) R.string.five_g_only else R.string.set_five_g_only),
        onSelect = {
            when {
                isSure && it == selected -> Unit
                !oneTap -> onUseHiddenScreen(it)
                it == ModeChoice.FiveGOnly -> onAction(HomeAction.StayOn5g)
                else -> onAction(HomeAction.Automatic)
            }
        },
    )
}

@Composable
private fun CallsOver5g(state: HomeState, onAction: (HomeAction) -> Unit) {
    val on = state.callsOver5g ?: return
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .toggleable(on, enabled = !state.checking, role = Role.Switch) { onAction(HomeAction.CallsOver5g(it)) }
            .padding(Space.medium),
        Arrangement.spacedBy(Space.medium),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.calls_over_5g), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(if (on) R.string.calls_over_5g_on else R.string.calls_over_5g_off),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Switch(on, onCheckedChange = null, enabled = !state.checking)
    }
}

/** One vibration when a check ends. Rotating the phone doesn't repeat it. */
@Composable
private fun ResultHaptics(state: HomeState) {
    val haptics = LocalHapticFeedback.current
    var wasChecking by remember { mutableStateOf(state.checking) }
    LaunchedEffect(state.checking) {
        if (wasChecking && !state.checking && state.notice != null) {
            haptics.performHapticFeedback(
                if (state.notice == Notice.Confirmed) HapticFeedbackType.Confirm else HapticFeedbackType.Reject,
            )
        }
        wasChecking = state.checking
    }
}

@PreviewLightDark
@Composable
private fun HomePreview() = StayTheme {
    HomeScreen(
        HomeState(Connection.Standalone5g, Route.OneTap, held = true, notice = Notice.Confirmed, showCallWarning = true),
        {}, {}, {}, {}, {},
    )
}
