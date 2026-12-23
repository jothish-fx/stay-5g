package fx.stay5g.app.home

import androidx.compose.runtime.Immutable
import fx.stay5g.designsystem.ModeChoice
import fx.stay5g.network.Connection
import fx.stay5g.network.Sim

@Immutable
data class HomeState(
    val connection: Connection = Connection.Unknown,
    val route: Route = Route.HiddenScreen,
    /** With Shizuku, which needs Android 12. The tap helper needs only the hidden screen. */
    val canSetUpOneTap: Boolean = true,
    /** Whether the phone is on 5G only. Null when it can't be read. */
    val held: Boolean? = null,
    val checking: Boolean = false,
    val notice: Notice? = null,
    val showCallWarning: Boolean = false,
    val sims: List<Sim> = emptyList(),
    val slot: Int = 0,
    /** Another SIM that is, or may still be, on 5G only. */
    val alsoOn: Sim? = null,
    val needsPhonePermission: Boolean = false,
    /** The phone's own battery rule leaves out 5G. */
    val blocked5g: Boolean = false,
    /** Whether calls may use 5G. Null when it can't be read. */
    val callsOver5g: Boolean? = null,
    /** The 5G signal is there, but only just. */
    val weak5g: Boolean = false,
    /** The steps to keep in a small window over the hidden screen. */
    val floating: ModeChoice? = null,
) {
    /** What to show as chosen. With the tap helper that is the last choice made here, because nothing can read the phone's mode. */
    val isOn: Boolean? get() = held ?: showCallWarning.takeIf { route == Route.Helper }
}

enum class Route {
    /** Through Shizuku. */
    OneTap,

    /** The tap helper chooses on the hidden screen. */
    Helper,

    /** The person chooses there. */
    HiddenScreen,
}

enum class Notice {
    Confirmed, SwitchedBack, NeedsPermission, NeedsSetup, Ignored, NoService, LostControl, Unreadable, SwitchUndone, NoHiddenScreen, Allowed5g, StillBlocked, Refused, InCall,
    Retrying, Unfinished, ConfirmAutomatic, Confirm5gOnly, CallsUnchanged, ScreenFailed, ScreenUnsure
}

/** What the app does when 5G only leaves the phone without service. */
enum class SafetyNet {
    /** Goes back to Automatic by itself. */
    On,

    /** The same, but not before the phone is unlocked. */
    OnWhenUnlocked,

    /** Tried, and couldn't. */
    Failed,
}

sealed interface HomeAction {
    data object StayOn5g : HomeAction
    data object Automatic : HomeAction
    data object Allow5g : HomeAction
    data class CallsOver5g(val on: Boolean) : HomeAction

    /** The person says 5G only is off. */
    data object ConfirmedOff : HomeAction
    data class OpenHiddenScreen(val purpose: ModeChoice) : HomeAction

    /** The app came to the front. */
    data object Returned : HomeAction
    data class PickSim(val slot: Int) : HomeAction
    data object PermissionResult : HomeAction
    data object DismissNotice : HomeAction
    data object FloatingClosed : HomeAction
}
