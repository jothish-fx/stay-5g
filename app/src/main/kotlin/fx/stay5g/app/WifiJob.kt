package fx.stay5g.app

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities.NET_CAPABILITY_NOT_VPN
import android.net.NetworkCapabilities.TRANSPORT_WIFI
import android.net.NetworkRequest
import android.os.Build
import fx.stay5g.network.adb.Pairing
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val WIFI_JOB = 1

/** Any network, because Wi-Fi without internet isn't the default one, and adbd listens on it all the same. */
@Suppress("DEPRECATION") // The replacement only reports over time, and this is asked once.
internal fun Context.hasWifi(): Boolean {
    val networks = getSystemService(ConnectivityManager::class.java)
    return networks.allNetworks.any { networks.getNetworkCapabilities(it)?.hasTransport(TRANSPORT_WIFI) == true }
}

/** Has Android run [WifiJobService] once Wi-Fi is there, also while the app is closed. */
internal fun Context.reArmWhenWifi() {
    // Expedited jobs need Android 12, and so does the pairing that leaves a key to get here with.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val scheduler = getSystemService(JobScheduler::class.java)
    // Not setRequiredNetworkType, which waits for working internet. Android looks only at the default network, and with a
    // VPN on that is the VPN.
    val job = JobInfo.Builder(WIFI_JOB, ComponentName(this, WifiJobService::class.java))
        .setRequiredNetwork(NetworkRequest.Builder().addTransportType(TRANSPORT_WIFI).removeCapability(NET_CAPABILITY_NOT_VPN).build())
    // Android can run out of room for expedited ones.
    if (scheduler.schedule(job.setExpedited(true).build()) == JobScheduler.RESULT_FAILURE) {
        scheduler.schedule(job.setExpedited(false).build())
    }
}

/** adbd opens its port a moment after Wi-Fi connects. Each try already takes some seconds, so these cover about 15. */
internal suspend fun tryAFewTimes(attempt: suspend () -> Boolean) {
    repeat(3) {
        if (attempt()) return
        delay(1.seconds)
    }
}

/** Only a missing port is worth another try. A refused key stays refused. */
internal suspend fun Phone.doneTrying(): Boolean = reArm() || lastReArm.value != Pairing.DebuggingOff

/** Starts the server again once Wi-Fi is back. It doesn't ask to be run again: this may be a Wi-Fi that never opens a port. */
class WifiJobService : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        work = MainScope().launch {
            tryAFewTimes((application as StayApplication).phone::doneTrying)
            jobFinished(params, false)
        }
        return true
    }

    /** Android took the Wi-Fi or the time away, so it runs again later. */
    override fun onStopJob(params: JobParameters?): Boolean {
        work?.cancel()
        return true
    }
}
