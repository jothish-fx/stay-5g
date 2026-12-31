package fx.stay5g.app.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import fx.stay5g.app.R
import fx.stay5g.designsystem.ShapeState
import fx.stay5g.network.Connection
import fx.stay5g.designsystem.R as DesignR

/** What the top of Home says about the connection. There is a [label] or an [icon] in the shape, never both. */
internal class Status(
    val shape: ShapeState,
    @param:StringRes val title: Int,
    @param:StringRes val more: Int,
    @param:StringRes val label: Int? = null,
    @param:StringRes val note: Int? = null,
    @param:DrawableRes val icon: Int? = null,
)

/** Success needs no words of its own: the colour, the title and the switch already say it. */
private val HomeState.problem get() = notice.takeIf { it != Notice.Confirmed }

internal fun statusOf(state: HomeState): Status {
    if (state.checking) return Status(ShapeState.Checking, R.string.checking, R.string.checking_more, icon = DesignR.drawable.ic_sync)
    val more = moreAbout(state)
    return when (state.connection) {
        Connection.Standalone5g -> Status(ShapeState.Pentagon, R.string.standalone_5g, more ?: R.string.standalone_5g_more, R.string.short_5g)
        Connection.FiveGWith4g ->
            Status(ShapeState.With4g, R.string.five_g_with_4g, more ?: R.string.five_g_with_4g_more, R.string.short_5g, R.string.short_plus_4g)
        Connection.FourG -> Status(ShapeState.Plain, R.string.four_g, more ?: R.string.four_g_more, R.string.short_4g)
        Connection.Older -> Status(ShapeState.Plain, R.string.older, more ?: R.string.older_more, R.string.short_older)
        Connection.NoService -> Status(ShapeState.Hollow, R.string.no_service, more ?: R.string.no_service_more, icon = DesignR.drawable.ic_no_signal)
        Connection.Unknown -> Status(ShapeState.Plain, R.string.unknown, more ?: R.string.unknown_more, R.string.short_unknown)
    }
}

/** What matters more than explaining the connection. */
@StringRes
private fun moreAbout(state: HomeState): Int? {
    // The warning shows while 5G only is meant to be on, but a notice can be about leaving it.
    val meantToBeOn = state.showCallWarning && state.problem == null
    return when {
        state.needsPhonePermission -> R.string.unknown_permission
        meantToBeOn && (state.connection == Connection.FourG || state.connection == Connection.FiveGWith4g) -> R.string.not_in_effect
        meantToBeOn && state.connection == Connection.NoService -> R.string.no_signal_on_5g_only
        state.connection != Connection.Standalone5g -> null
        // Only one-tap can switch back, and without it a weak signal makes that matter even more.
        state.showCallWarning && state.route != Route.OneTap -> R.string.safety_none
        state.weak5g -> R.string.weak_5g
        state.showCallWarning -> R.string.safety_rule
        else -> null
    }
}

/** The one thing that needs attention. */
internal sealed interface Message {
    /** How the last action ended. */
    data class Result(val notice: Notice) : Message
    data object Blocked5g : Message
    data class NeedsOneTap(val oneTap: OneTap) : Message
}

internal fun messageOf(state: HomeState): Message? {
    val problem = state.problem
    return when {
        problem != null -> Message.Result(problem)
        state.checking -> null
        state.blocked5g -> Message.Blocked5g
        state.route == Route.HiddenScreen && state.canSetUpOneTap -> Message.NeedsOneTap(state.oneTap)
        else -> null
    }
}

internal enum class CallLine {
    /** What 5G only does to calls, for before it is chosen. */
    Risk,
    Warning,

    /** As [Warning], and the setting that calls need is off. */
    WarningOff,
    OtherSim,
}

internal fun callLinesOf(state: HomeState): List<CallLine> = buildList {
    if (state.showCallWarning) add(if (state.callsOver5g == false) CallLine.WarningOff else CallLine.Warning)
    if (state.alsoOn != null) add(CallLine.OtherSim)
    if (isEmpty()) add(CallLine.Risk)
}

@StringRes
internal fun textFor(notice: Notice) = when (notice) {
    // Never shown, see [messageOf].
    Notice.Confirmed -> R.string.safety_rule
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

@DrawableRes
internal fun iconFor(notice: Notice) = when (notice) {
    Notice.NeedsPermission, Notice.InCall -> DesignR.drawable.ic_call
    Notice.Confirmed, Notice.SwitchedBack, Notice.NoService, Notice.Allowed5g, Notice.Retrying, Notice.ConfirmAutomatic, Notice.Confirm5gOnly ->
        DesignR.drawable.ic_info
    else -> DesignR.drawable.ic_error
}
