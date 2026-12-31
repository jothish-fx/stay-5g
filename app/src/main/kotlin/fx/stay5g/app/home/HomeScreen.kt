package fx.stay5g.app.home

import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import fx.stay5g.app.R
import fx.stay5g.designsystem.CautionNote
import fx.stay5g.designsystem.MessageCard
import fx.stay5g.designsystem.ModeChoice
import fx.stay5g.designsystem.ModeControl
import fx.stay5g.designsystem.Space
import fx.stay5g.designsystem.StateShape
import fx.stay5g.designsystem.StayTheme
import fx.stay5g.designsystem.stateColors
import fx.stay5g.network.Connection
import fx.stay5g.designsystem.R as DesignR

/** The colour of the state fills everything but the panel, which holds what must always be in reach. */
@Composable
fun HomeScreen(
    state: HomeState,
    onAction: (HomeAction) -> Unit,
    onAskPermission: () -> Unit,
    onSetup: () -> Unit,
    onSpeed: () -> Unit,
    onSettings: () -> Unit,
) {
    var sheet by rememberSaveable { mutableStateOf<ModeChoice?>(null) }
    ResultHaptics(state)

    val status = statusOf(state)
    val colors = stateColors(status.shape)
    val motion = MaterialTheme.motionScheme
    val area by animateColorAsState(colors.area, motion.slowEffectsSpec(), label = "area")
    val text by animateColorAsState(colors.text, motion.slowEffectsSpec(), label = "text")
    val surface = MaterialTheme.colorScheme.surface

    val result = (messageOf(state) as? Message.Result)?.notice
    val message: @Composable (Color) -> Unit = { container ->
        CurrentMessage(state, container, onAction, onAskPermission, onSetup, onUseHiddenScreen = { sheet = it })
    }
    val top: @Composable (Dp) -> Unit = { height ->
        val large = LocalDensity.current.fontScale > 1.3f
        Connection(state, status, text, (if (large) 104.dp else 208.dp).coerceAtMost(height * .42f), onAskPermission)
    }
    val controls: @Composable () -> Unit = { Controls(state, onAction, onUseHiddenScreen = { sheet = it }) }

    BoxWithConstraints(Modifier.fillMaxSize().background(area)) {
        val height = maxHeight
        // An unfolded phone is wide too, but side by side would leave most of it empty.
        if (maxWidth < 600.dp || maxWidth < maxHeight) {
            StatusBarIcons(dark = colors.area.luminance() > .5f)
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
                Bar(text, onSpeed, onSettings)
                Scrolling(Modifier.weight(1f), result) { space ->
                    SimPicker(state, text, onAction)
                    top(space)
                    message(surface)
                }
                Panel(state, onAction, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), Modifier.heightIn(max = height * .6f), controls)
            }
        } else {
            StatusBarIcons(dark = surface.luminance() > .5f)
            Column {
                Spacer(Modifier.fillMaxWidth().background(surface).windowInsetsTopHeight(WindowInsets.safeDrawing))
                Row(Modifier.weight(1f)) {
                    Scrolling(Modifier.weight(1f).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Start))) { space ->
                        SimPicker(state, text, onAction)
                        top(space)
                        Spacer(Modifier)
                    }
                    Surface(Modifier.weight(1f).fillMaxHeight(), RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)) {
                        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))) {
                            Bar(MaterialTheme.colorScheme.onSurface, onSpeed, onSettings)
                            Scrolling(Modifier.weight(1f), result) {
                                Spacer(Modifier)
                                message(MaterialTheme.colorScheme.surfaceContainerHigh)
                            }
                            // Without a message there is nothing to leave room for.
                            val share = if (messageOf(state) == null) .8f else .6f
                            Panel(state, onAction, RoundedCornerShape(topStart = 28.dp), Modifier.heightIn(max = height * share), controls)
                        }
                    }
                }
            }
        }
    }

    sheet?.let { purpose ->
        HiddenScreenSheet(
            purpose,
            state.sims.find { it.slot == state.slot },
            switchesBack = state.route == Route.OneTap,
            onOpen = {
                sheet = null
                onAction(HomeAction.OpenHiddenScreen(purpose))
            },
            onDismiss = { sheet = null },
        )
    }
}

/** The clock and battery are drawn on this screen's colour, which can be dark in the light theme. */
@Composable
private fun StatusBarIcons(dark: Boolean) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    DisposableEffect(window, dark) {
        val bars = WindowCompat.getInsetsController(window, view)
        val before = bars.isAppearanceLightStatusBars
        bars.isAppearanceLightStatusBars = dark
        onDispose { bars.isAppearanceLightStatusBars = before }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Bar(color: Color, onSpeed: () -> Unit, onSettings: () -> Unit) = TopAppBar(
    title = { Text(stringResource(R.string.app_name)) },
    actions = {
        IconButton(onSpeed) { Icon(painterResource(DesignR.drawable.ic_speed), stringResource(R.string.speed_title)) }
        IconButton(onSettings) { Icon(painterResource(DesignR.drawable.ic_settings), stringResource(R.string.settings)) }
    },
    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = color, actionIconContentColor = color),
    windowInsets = WindowInsets(),
)

/** Spreads its content over the height, and scrolls once that is too little. What just happened is at the end, so [result] scrolls there. */
@Composable
private fun Scrolling(modifier: Modifier, result: Notice? = null, content: @Composable (height: Dp) -> Unit) = BoxWithConstraints(modifier.fillMaxWidth(), Alignment.TopCenter) {
    val height = maxHeight
    val scroll = rememberScrollState()
    // It grows while it appears, so the end moves.
    LaunchedEffect(result) { if (result != null) snapshotFlow { scroll.maxValue }.collect(scroll::animateScrollTo) }
    Column(
        Modifier.verticalScroll(scroll).heightIn(min = height).widthIn(max = Space.contentWidth)
            .padding(horizontal = Space.medium).padding(bottom = Space.medium),
        Arrangement.SpaceBetween,
        Alignment.CenterHorizontally,
    ) { content(height) }
}

@Composable
private fun Connection(state: HomeState, status: Status, color: Color, shape: Dp, onAskPermission: () -> Unit) =
    Column(Modifier.padding(vertical = Space.medium), horizontalAlignment = Alignment.CenterHorizontally) {
        StateShape(
            status.shape,
            status.label?.let { stringResource(it) },
            Modifier.size(shape),
            status.note?.let { stringResource(it) },
            status.icon,
        )
        Column(
            Modifier.padding(top = Space.medium).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            Arrangement.spacedBy(Space.small),
            Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(status.title),
                Modifier.semantics { heading() },
                color = color,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineMediumEmphasized,
            )
            Text(stringResource(status.more), color = color, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        }
        // The notice has the same button.
        if (state.needsPhonePermission && !state.checking && state.notice != Notice.NeedsPermission) {
            OutlinedButton(
                onAskPermission,
                ButtonDefaults.shapes(),
                Modifier.padding(top = Space.medium),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
                border = BorderStroke(1.dp, color),
            ) {
                Text(stringResource(R.string.allow_phone_access))
            }
        }
    }

@Composable
private fun SimPicker(state: HomeState, color: Color, onAction: (HomeAction) -> Unit) {
    if (state.sims.size < 2) return Spacer(Modifier)
    val colors = MaterialTheme.colorScheme
    val waiting = color.copy(alpha = .6f)
    FlowRow(Modifier.selectableGroup(), Arrangement.spacedBy(Space.small, Alignment.CenterHorizontally)) {
        state.sims.forEach { sim ->
            val chosen = sim.slot == state.slot
            FilterChip(
                selected = chosen,
                onClick = { onAction(HomeAction.PickSim(sim.slot)) },
                enabled = !state.checking,
                label = { Text(sim.name.ifBlank { stringResource(R.string.sim_number, sim.slot + 1) }) },
                leadingIcon = {
                    Icon(
                        painterResource(if (chosen) DesignR.drawable.ic_sim_filled else DesignR.drawable.ic_sim),
                        contentDescription = null,
                        Modifier.size(FilterChipDefaults.IconSize),
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = Color.Transparent,
                    labelColor = color,
                    iconColor = color,
                    disabledLabelColor = waiting,
                    disabledLeadingIconColor = waiting,
                    selectedContainerColor = colors.surface,
                    selectedLabelColor = colors.onSurface,
                    selectedLeadingIconColor = colors.onSurface,
                ),
                border = FilterChipDefaults.filterChipBorder(!state.checking, chosen, borderColor = color, disabledBorderColor = waiting),
            )
        }
    }
}

/** What must always be on the screen: what 5G only does to calls, and the switch. Only the words scroll when they need to. */
@Composable
private fun Panel(state: HomeState, onAction: (HomeAction) -> Unit, shape: RoundedCornerShape, modifier: Modifier, controls: @Composable () -> Unit) =
    Surface(Modifier.fillMaxWidth(), shape) {
        Column(
            modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)).padding(Space.medium)
                .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.weight(1f, fill = false).widthIn(max = Space.contentWidth).verticalScroll(rememberScrollState()),
                Arrangement.spacedBy(Space.small),
            ) { callLinesOf(state).forEach { CallLine(it, state, onAction) } }
            Box(Modifier.widthIn(max = Space.contentWidth)) { controls() }
        }
    }

@Composable
private fun CallLine(line: CallLine, state: HomeState, onAction: (HomeAction) -> Unit) = when (line) {
    CallLine.Risk -> Row(Modifier.fillMaxWidth().padding(Space.small), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        val quiet = MaterialTheme.colorScheme.onSurfaceVariant
        Icon(painterResource(DesignR.drawable.ic_call), contentDescription = null, tint = quiet)
        Text(stringResource(R.string.call_risk), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = quiet, style = MaterialTheme.typography.bodyMedium)
    }
    CallLine.Warning -> CautionNote(stringResource(R.string.call_warning), more = stringResource(R.string.call_warning_do))
    CallLine.WarningOff -> CautionNote(
        stringResource(R.string.call_warning_off),
        action = stringResource(R.string.turn_on).takeUnless { state.checking },
        onAction = { onAction(HomeAction.CallsOver5g(true)) },
    )
    CallLine.OtherSim -> {
        val sim = state.alsoOn
        CautionNote(stringResource(R.string.call_warning_other, sim?.name.orEmpty().ifBlank { stringResource(R.string.sim_number, (sim?.slot ?: 0) + 1) }))
    }
}

@Composable
private fun CurrentMessage(
    state: HomeState,
    container: Color,
    onAction: (HomeAction) -> Unit,
    onAskPermission: () -> Unit,
    onSetup: () -> Unit,
    onUseHiddenScreen: (ModeChoice) -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        messageOf(state),
        transitionSpec = {
            fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) using
                SizeTransform(clip = false) { _, _ -> motion.defaultSpatialSpec() }
        },
        label = "message",
    ) { message ->
        when (message) {
            null -> Spacer(Modifier.fillMaxWidth())
            is Message.Result -> Result(message.notice, state, container, onAction, onAskPermission, onSetup, onUseHiddenScreen)
            Message.Blocked5g -> MessageCard(DesignR.drawable.ic_battery, stringResource(R.string.blocked_5g), container = container) {
                TextButton({ onAction(HomeAction.Allow5g) }) { Text(stringResource(R.string.allow_5g)) }
            }
            is Message.NeedsOneTap -> OneTapMessage(message.oneTap, container, onSetup)
        }
    }
}

@Composable
private fun OneTapMessage(oneTap: OneTap, container: Color, onSetup: () -> Unit) = when (oneTap) {
    OneTap.ReArming -> MessageCard(
        DesignR.drawable.ic_sync,
        stringResource(R.string.one_tap_rearming),
        title = stringResource(R.string.one_tap_rearming_title),
        container = container,
    )
    OneTap.NoWifi -> MessageCard(DesignR.drawable.ic_wifi, stringResource(noWifiText), title = stringResource(noWifiTitle), container = container)
    OneTap.DebuggingOff -> MessageCard(
        DesignR.drawable.ic_developer,
        stringResource(R.string.one_tap_debugging_off),
        title = stringResource(R.string.one_tap_debugging_off_title),
        container = container,
    ) { Button(onSetup, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.one_tap_fix)) } }
    OneTap.NeedsSetup, OneTap.Ready -> MessageCard(
        DesignR.drawable.ic_bolt,
        stringResource(R.string.one_tap_offer),
        title = stringResource(R.string.one_tap_offer_title),
        container = container,
    ) { Button(onSetup, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.set_up_one_tap)) } }
}

@Composable
private fun Result(
    notice: Notice,
    state: HomeState,
    container: Color,
    onAction: (HomeAction) -> Unit,
    onAskPermission: () -> Unit,
    onSetup: () -> Unit,
    onUseHiddenScreen: (ModeChoice) -> Unit,
) {
    val action: Pair<Int, () -> Unit>? = when (notice) {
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
    }
    @StringRes val dismiss = when (notice) {
        Notice.ConfirmAutomatic -> R.string.not_yet
        Notice.Confirm5gOnly -> R.string.yes
        else -> R.string.ok
    }
    val text = if (notice == Notice.NoHiddenScreen && !state.canSetUpOneTap) R.string.no_way_to_switch else textFor(notice)
    MessageCard(iconFor(notice), stringResource(text), container = container) {
        TextButton({ onAction(HomeAction.DismissNotice) }) { Text(stringResource(dismiss)) }
        if (action != null) TextButton(action.second) { Text(stringResource(action.first)) }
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
