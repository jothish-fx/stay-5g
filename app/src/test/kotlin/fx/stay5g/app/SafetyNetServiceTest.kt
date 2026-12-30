package fx.stay5g.app

import android.app.Notification
import android.os.Looper
import fx.stay5g.app.setup.FakeApplication
import fx.stay5g.network.selfhost.ServerState
import java.time.Duration
import kotlinx.coroutines.runBlocking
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
import org.robolectric.shadows.ShadowService

@RunWith(RobolectricTestRunner::class)
@Config(application = FakeApplication::class)
class SafetyNetServiceTest {
    private val app = RuntimeEnvironment.getApplication() as FakeApplication

    private fun start(wasReady: Boolean): ShadowService {
        app.phone.server.value = ServerState.NeedsSetup
        runBlocking {
            if (wasReady) app.store.setServerWasReady()
            app.store.setMayBeOn(0, true)
        }
        return shadowOf(Robolectric.buildService(SafetyNetService::class.java).create().startCommand(0, 1).get())
    }

    /** The store answers from another thread. */
    private fun pass(seconds: Int) = repeat(seconds) {
        Thread.sleep(20)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
    }

    @Test fun `stays with a warning while the server is down`() {
        val service = start(wasReady = true)
        pass(20)
        assertFalse(service.isStoppedBySelf)
        assertEquals(app.getString(R.string.safety_cant_switch), service.lastForegroundNotification.extras.getString(Notification.EXTRA_TEXT))
    }

    /** At once, without waiting for anything to be read later. */
    @Test fun `ends when the server was never ready`() {
        val service = start(wasReady = false)
        pass(5)
        assertTrue(service.isStoppedBySelf)
    }
}
