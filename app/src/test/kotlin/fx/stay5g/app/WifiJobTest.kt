package fx.stay5g.app

import android.app.job.JobScheduler
import android.net.ConnectivityManager
import android.net.NetworkCapabilities.NET_CAPABILITY_NOT_VPN
import android.net.NetworkCapabilities.TRANSPORT_WIFI
import android.os.Looper
import fx.stay5g.app.setup.FakeApplication
import fx.stay5g.network.adb.Pairing
import fx.stay5g.network.selfhost.ServerState
import java.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(application = FakeApplication::class)
class WifiJobTest {
    private val app = RuntimeEnvironment.getApplication() as FakeApplication
    private var tries = 0

    @Test fun `it tries again until the port is open`() = runTest {
        tryAFewTimes { ++tries == 3 }
        assertEquals(3, tries)
    }

    @Test fun `it stops trying once it worked`() = runTest {
        tryAFewTimes { ++tries == 1 }
        assertEquals(1, tries)
    }

    @Test fun `it gives up after a few tries`() = runTest {
        tryAFewTimes { tries++; false }
        assertEquals(3, tries)
    }

    private fun triesEndingIn(result: Pairing) = app.phone.run {
        server.value = ServerState.NeedsSetup
        lastReArm.value = result
        runTest { tryAFewTimes(::doneTrying) }
        reArms
    }

    @Test fun `it keeps looking while there is no port`() = assertEquals(3, triesEndingIn(Pairing.DebuggingOff))

    @Test fun `a refused key is not tried again`() = assertEquals(1, triesEndingIn(Pairing.Failed))

    @Test fun `a stopped job tries no more`() {
        app.phone.lastReArm.value = Pairing.DebuggingOff
        app.phone.server.value = ServerState.NeedsSetup
        val service = Robolectric.buildService(WifiJobService::class.java).create().get()
        assertTrue(service.onStartJob(null))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, app.phone.reArms)
        assertTrue("wants to run again", service.onStopJob(null))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(1))
        assertEquals(1, app.phone.reArms)
    }

    @Test fun `a job that got its answer lets Android go`() {
        app.phone.lastReArm.value = Pairing.Failed
        app.phone.server.value = ServerState.NeedsSetup
        val service = Robolectric.buildService(WifiJobService::class.java).create().get()
        service.onStartJob(null)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(shadowOf(service).isJobFinished)
        assertFalse(shadowOf(service).isRescheduleNeeded)
    }

    @Test fun `the job waits for any Wi-Fi, at once`() {
        app.reArmWhenWifi()
        val job = app.getSystemService(JobScheduler::class.java).allPendingJobs.single()
        assertEquals(WifiJobService::class.java.name, job.service.className)
        assertTrue(job.requiredNetwork!!.hasTransport(TRANSPORT_WIFI))
        assertFalse("with a VPN on, only the VPN is looked at", job.requiredNetwork!!.hasCapability(NET_CAPABILITY_NOT_VPN))
        assertTrue(job.isExpedited)
        assertFalse(job.isPersisted)
    }

    @Test fun `without room for an expedited job, it waits as a plain one`() {
        val scheduler = app.getSystemService(JobScheduler::class.java)
        shadowOf(scheduler).failExpeditedJob(true)
        app.reArmWhenWifi()
        val job = scheduler.allPendingJobs.single()
        assertFalse(job.isExpedited)
        assertTrue(job.requiredNetwork!!.hasTransport(TRANSPORT_WIFI))
    }

    @Test fun `Wi-Fi counts even when it isn't the default network`() {
        val networks = app.getSystemService(ConnectivityManager::class.java)
        val info = networks.activeNetworkInfo
        shadowOf(networks).clearAllNetworks()
        assertFalse(app.hasWifi())
        val wifi = ShadowNetwork.newInstance(7)
        shadowOf(networks).addNetwork(wifi, info)
        shadowOf(networks).setNetworkCapabilities(wifi, ShadowNetworkCapabilities.newInstance().also { shadowOf(it).addTransportType(TRANSPORT_WIFI) })
        assertTrue(app.hasWifi())
    }
}
