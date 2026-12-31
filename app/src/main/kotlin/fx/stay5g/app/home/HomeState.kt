package fx.stay5g.app.home

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import fx.stay5g.app.R
import fx.stay5g.designsystem.ModeChoice
import fx.stay5g.network.Connection
import fx.stay5g.network.Sim
import fx.stay5g.network.adb.Pairing
import fx.stay5g.network.selfhost.ServerState

/** What one-tap needs from the person. */
enum class OneTap { Ready, ReArming, DebuggingOff, NoWifi, NeedsSetup }

/** A kept key the phone turns down ([Pairing.Failed]) needs a new setup, or there would be no way to pair again. */
fun oneTap(server: ServerState, hasKey: Boolean, lastReArm: Pairing?): OneTap = when {
    server == ServerState.Ready -> OneTap.Ready
    !hasKey || lastReArm == Pairing.Failed -> OneTap.NeedsSetup
    lastReArm == Pairing.DebuggingOff -> OneTap.DebuggingOff
    lastReArm == Pairing.NoWifi -> OneTap.NoWifi
    else -> OneTap.ReArming
}

/** Before Android 17, losing Wi-Fi switches wireless debugging off, and takes the server with it unless USB debugging is on. */
val beforeAndroid17 get() = Build.VERSION.SDK_INT < 37

/** What to say when Wi-Fi is what's missing. */
@get:StringRes
val noWifiText get() = if (beforeAndroid17) R.string.one_tap_no_wifi_off else R.string.one_tap_no_wifi

@get:StringRes
val noWifiTitle get() = if (beforeAndroid17) R.string.one_tap_no_wifi_off_title else R.string.one_tap_no_wifi_title

@Immutable
data class HomeState(
    val connection: Connection = Connection.Unknown,
    val route: Route = Route.HiddenScreen,
    /** One-tap needs Android 12, which brought the command to switch with. */
    val canSetUpOneTap: Boolean = true,
    val oneTap: OneTap = OneTap.NeedsSetup,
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
    /** What to show as chosen. Null when the phone's mode can't be read. */
    val isOn: Boolean? get() = held
}

enum class Route {
    /** Through the self-hosted privileged server. */
    OneTap,

    /** The person chooses on the phone's own hidden screen. */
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

    /** Tried, and couldn't. */
    Failed,

    /** Nothing here can switch back right now, so only the person can. */
    CantSwitchBack,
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
