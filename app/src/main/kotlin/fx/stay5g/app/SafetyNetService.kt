package fx.stay5g.app

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.ServiceCompat
import fx.stay5g.app.home.SafetyNet
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Goes back to Automatic after minutes without service, also while the app is closed.
 *
 * Android only allows that with a notification. Both are there while a SIM is on 5G only, and gone on Automatic.
 */
class SafetyNetService : Service() {
    private val scope = MainScope()
    private var lastStart = 0
    private var latest = SafetyNet.CantSwitchBack
    private val home get() = (application as StayApplication).home

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(CHANNEL, getString(R.string.safety_channel), NotificationManager.IMPORTANCE_LOW)
        channel.setShowBadge(false)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        scope.launch { home.keepSafe() }
        scope.launch {
            do {
                // Right after a restart, the key isn't read yet and the server hasn't reported in.
                withTimeoutOrNull(15.seconds) { home.safetyNet.first { it != null } }
                home.safetyNet.takeWhile { it != null }.collect {
                    latest = it!!
                    show()
                }
            } while (!stopSelfResult(lastStart))
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStart = startId
        show()
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    @SuppressLint("InlinedApi") // ServiceCompat leaves the type out before Android 14.
    private fun show() {
        val text = getString(
            when (latest) {
                SafetyNet.On -> R.string.safety_on
                SafetyNet.Failed -> R.string.safety_failed
                SafetyNet.CantSwitchBack -> R.string.safety_cant_switch
            },
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle(getString(R.string.five_g_only))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(PendingIntent.getActivity(this, 0, openHome(), PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true)
            .setShowWhen(false)
            .build()
        try {
            ServiceCompat.startForeground(this, 1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } catch (_: IllegalStateException) {
            // Android restarted this by itself and then refuses it. Opening the app starts it again.
            stopSelf()
        }
    }

    private companion object { const val CHANNEL = "safety_net" }
}

/** Android can refuse this while the app isn't showing. */
fun Context.startSafetyNet() {
    try {
        startForegroundService(Intent(this, SafetyNetService::class.java))
    } catch (_: IllegalStateException) {
        // Tried again each time the app comes to the front.
    }
}

/** The phone stays on 5G only through a restart and an update of this app, and both stop the service. */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val done = goAsync()
        MainScope().launch {
            try {
                val app = context.applicationContext as StayApplication
                if (app.store.mayBeOnSlots.first().isNotEmpty()) context.startSafetyNet()
                // The server went with the restart. An update of the app leaves it running.
                if (intent.action == Intent.ACTION_BOOT_COMPLETED) app.phone.reArm()
            } finally {
                done.finish()
            }
        }
    }
}
