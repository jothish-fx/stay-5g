package fx.stay5g.network

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent

// The first is on a Galaxy S24 Ultra with One UI 9 and on Pixels. The last is where Android 10 kept it.
private val screens = listOf(
    ComponentName("com.android.phone", "com.android.phone.settings.RadioInfo"),
    ComponentName("com.android.phone", "com.android.phone.settings.hiddenmenu.PhoneInformationV2"),
    ComponentName("com.android.settings", "com.android.settings.RadioInfo"),
)

/**
 * Opens Android's own screen for choosing the network type. False means this phone has none.
 *
 * Tries each one instead of asking first, because Android hides other apps' screens from such questions.
 */
fun openHiddenScreen(context: Context): Boolean = screens.any { screen ->
    try {
        context.startActivity(Intent(Intent.ACTION_MAIN).setComponent(screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
