package fx.stay5g.app.setup

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.Service
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import fx.stay5g.app.R
import fx.stay5g.app.home.noWifiText
import fx.stay5g.app.StayApplication
import fx.stay5g.network.adb.Pairing
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val CHANNEL = "setup"
private const val CODE = "code"
private const val NOTIFICATION = 2

/**
 * Pairs with the code that the person typed into a notification.
 *
 * It has to be a notification: Android throws the code away as soon as the page that shows it is left. And it has to
 * be a foreground service: Android can cut the connections of an app in the background, even those within the phone.
 * It runs only for the seconds that this takes.
 */
class PairingService : Service() {
    private val scope = MainScope()
    private var pairing: Job? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION, notification(R.string.pairing_busy, canReply = false))
        val code = intent?.let(RemoteInput::getResultsFromIntent)?.getCharSequence(CODE)?.toString().orEmpty()
        // The same code twice would only close Android's dialog on the first one.
        if (pairing?.isActive != true) pairing = scope.launch { pair(code) }
        return START_NOT_STICKY
    }

    private suspend fun pair(code: String) {
        val result = (application as StayApplication).phone.setUpWithCode(code)
        latest.value = result
        // Taken over by a normal notification, which the person can put away.
        stopForeground(STOP_FOREGROUND_DETACH)
        notify(result.shadeWords, result.canTryAgain)
        stopSelf()
    }

    override fun onTimeout(startId: Int) = stopSelf()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private val latest = MutableStateFlow<Pairing?>(null)

        /** How the last code went. Null while there is none. */
        val outcome: StateFlow<Pairing?> = latest.asStateFlow()

        /** Shows the notification that takes the code. */
        fun ask(context: Context) {
            // Any higher, and it would pop up over the very switch that the person has to turn on.
            val channel = NotificationChannel(CHANNEL, context.getString(R.string.pairing_channel), NotificationManager.IMPORTANCE_DEFAULT)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
            latest.value = null
            context.notify(R.string.pairing_ask, canReply = true)
        }
    }
}

fun Context.askForPairingCode() = PairingService.ask(this)

fun Context.stopAskingForPairingCode() = getSystemService(NotificationManager::class.java).cancel(NOTIFICATION)

private val Pairing.canTryAgain get() = this in listOf(Pairing.WrongCode, Pairing.CodeGone, Pairing.DebuggingOff)

@get:StringRes
internal val Pairing.words
    get() = when (this) {
        Pairing.Done -> R.string.pairing_done
        Pairing.WrongCode -> R.string.pairing_wrong
        Pairing.CodeGone -> R.string.pairing_gone
        Pairing.DebuggingOff -> R.string.pairing_debugging_off
        // Only a kept key can end this way, never a code.
        Pairing.NoWifi -> noWifiText
        Pairing.Refused -> R.string.setup_refused
        Pairing.Failed -> R.string.pairing_failed
    }

/** The same for the notification, which is outside the app and has no help below it. */
@get:StringRes
private val Pairing.shadeWords
    get() = when (this) {
        Pairing.Refused -> R.string.pairing_refused_shade
        Pairing.Failed -> R.string.pairing_failed_shade
        else -> words
    }

/** How far it is, for a glance at the shade. */
@StringRes
private fun titleFor(@StringRes text: Int) = when (text) {
    R.string.pairing_ask -> R.string.pairing_title_wait
    R.string.pairing_busy -> R.string.pairing_title_busy
    Pairing.Done.words -> R.string.setup_ready
    Pairing.WrongCode.words, Pairing.CodeGone.words, Pairing.DebuggingOff.words -> R.string.pairing_title_again
    else -> R.string.pairing_title_failed
}

private fun Context.notify(@StringRes text: Int, canReply: Boolean) =
    getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(text, canReply))

private fun Context.notification(@StringRes text: Int, canReply: Boolean): Notification {
    // Like the app's icon, so that it leads back to the page that was open.
    val back = checkNotNull(packageManager.getLaunchIntentForPackage(packageName)).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
    return Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_tile)
        .setContentTitle(getString(titleFor(text)))
        .setContentText(getString(text))
        .setStyle(Notification.BigTextStyle().bigText(getString(text)))
        .setContentIntent(PendingIntent.getActivity(this, 0, back, PendingIntent.FLAG_IMMUTABLE))
        .setVisibility(Notification.VISIBILITY_SECRET)
        .setAutoCancel(true)
        .setShowWhen(false)
        .setTimeoutAfter(10.minutes.inWholeMilliseconds)
        .apply { if (canReply) addAction(reply()) }
        .build()
}

private fun Context.reply(): Notification.Action {
    // Android adds the typed code to it, so it has to stay changeable. It can only start this one service.
    val send = PendingIntent.getForegroundService(
        this,
        0,
        Intent(this, PairingService::class.java),
        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    return Notification.Action.Builder(null, getString(R.string.pairing_reply), send)
        .addRemoteInput(RemoteInput.Builder(CODE).setLabel(getString(R.string.pairing_label)).build())
        .build()
}
