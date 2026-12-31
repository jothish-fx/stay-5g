package fx.stay5g.app.setup

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import fx.stay5g.app.R
import fx.stay5g.network.selfhost.ServerState
import fx.stay5g.designsystem.R as DesignR

/** What setting up on the phone takes, in this order. Turning on wireless debugging is part of [Pair]: it is on the same page. */
enum class SetupStep(@param:StringRes val title: Int, @param:DrawableRes val icon: Int) {
    Phone(R.string.setup_phone, DesignR.drawable.ic_sim),
    Notifications(R.string.phone_notify, DesignR.drawable.ic_notifications),
    Developer(R.string.phone_developer, DesignR.drawable.ic_developer),
    Usb(R.string.phone_usb_title, DesignR.drawable.ic_usb),
    Wifi(R.string.phone_wifi_title, DesignR.drawable.ic_wifi),
    Pair(R.string.phone_pair_title, DesignR.drawable.ic_pair),
}

/** A computer needs none of the others, and asks for them itself. */
internal fun stepsFor(canPair: Boolean, beforeAndroid17: Boolean): List<SetupStep> =
    if (canPair) SetupStep.entries.filter { it != SetupStep.Usb || beforeAndroid17 } else listOf(SetupStep.Phone)

internal fun SetupState.isDone(step: SetupStep): Boolean = when (step) {
    SetupStep.Phone -> !needsPhone
    SetupStep.Notifications -> canNotify
    SetupStep.Developer -> hasDeveloperOptions
    SetupStep.Usb -> usbDebugging
    SetupStep.Wifi -> onWifi
    SetupStep.Pair -> server == ServerState.Ready
}
