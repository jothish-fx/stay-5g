package fx.stay5g.app

import android.app.job.JobScheduler
import android.content.Intent
import android.os.Looper
import fx.stay5g.app.setup.FakeApplication
import fx.stay5g.network.selfhost.ServerState
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = FakeApplication::class)
class RestartReceiverTest {
    private val app = RuntimeEnvironment.getApplication() as FakeApplication

    private fun jobsAfter(action: String, keptKey: Boolean): Int {
        app.phone.server.value = ServerState.NeedsSetup
        app.phone.keptKey = keptKey
        app.sendBroadcast(Intent(app, RestartReceiver::class.java).setAction(action))
        // The store answers from another thread.
        repeat(10) {
            Thread.sleep(20)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        }
        return app.getSystemService(JobScheduler::class.java).allPendingJobs.size
    }

    /** Wi-Fi can connect a moment before adbd has a port. The job tries again, a single try here wouldn't. */
    @Test fun `after a restart, the Wi-Fi job starts the server`() {
        assertEquals(1, jobsAfter(Intent.ACTION_BOOT_COMPLETED, keptKey = true))
        assertEquals(0, app.phone.reArms)
    }

    @Test fun `without a key, there is nothing to start`() {
        assertEquals(0, jobsAfter(Intent.ACTION_BOOT_COMPLETED, keptKey = false))
        assertEquals(0, app.phone.reArms)
    }

    @Test fun `an update leaves the server running, so there is nothing to start`() {
        assertEquals(0, jobsAfter(Intent.ACTION_MY_PACKAGE_REPLACED, keptKey = true))
        assertEquals(0, app.phone.reArms)
    }
}
