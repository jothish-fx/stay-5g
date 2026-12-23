package fx.stay5g.app.speed

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import fx.stay5g.app.Store
import fx.stay5g.app.home.FakePhone
import fx.stay5g.network.Connection
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SpeedViewModelTest {
    @get:Rule val folder = TemporaryFolder()
    private val dispatcher = UnconfinedTestDispatcher()
    private val phone = FakePhone()
    private lateinit var store: Store

    private val opened = mutableListOf<SpeedViewModel>()

    // Megabits so far, and per second from now on.
    private var down = 0.0
    private var up = 0.0
    private var downRate = 0
    private var upRate = 0
    private var since = 0L
    private var wifi = false

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        store = Store(PreferenceDataStoreFactory.create(scope = backgroundScope) { folder.root.resolve("a.preferences_pb") })
        try {
            body()
        } finally {
            // Or the test would wait for it forever.
            opened.forEach { it.stop() }
        }
    }

    private fun TestScope.traffic(): Traffic {
        down += downRate * (currentTime - since) / 1000.0
        up += upRate * (currentTime - since) / 1000.0
        since = currentTime
        val bytes = (down * 1_000_000 / 8).toLong()
        return if (wifi) Traffic(0, 0, bytes, currentTime) else Traffic(bytes, (up * 1_000_000 / 8).toLong(), bytes, currentTime)
    }

    private fun TestScope.go(down: Int, up: Int, seconds: Int = 5) {
        traffic()
        downRate = down
        upRate = up
        advanceTimeBy(seconds.seconds)
    }

    /** A speed test: first the download, then the upload. */
    private fun TestScope.run(down: Int, up: Int) {
        go(down, 1)
        go(1, up)
    }

    private fun TestScope.open() = SpeedViewModel(phone, store) { traffic() }.also { opened += it }

    private fun mbps(down: Int, up: Int) = Speed(down * 1_000_000L, up * 1_000_000L)

    @Test fun `keeps the fastest download and upload, for the connection they ran on`() = test {
        phone.connections.value = Connection.Standalone5g
        val model = open()
        model.start()
        run(400, 50)
        go(0, 0)
        assertEquals(mbps(0, 0), model.state.value.now)
        model.stop()
        assertFalse(model.state.value.measuring)
        assertEquals(mapOf(Side.Standalone5g to mbps(400, 50)), model.state.value.results)
    }

    @Test fun `results are kept, side by side`() = test {
        val model = open()
        model.start()
        run(80, 20)
        model.stop()
        phone.connections.value = Connection.Standalone5g
        model.start()
        run(300, 30)
        model.stop()
        val again = open()
        again.look()
        assertEquals(mapOf(Side.With4g to mbps(80, 20), Side.Standalone5g to mbps(300, 30)), again.state.value.results)
    }

    @Test fun `slower traffic later doesn't replace a result`() = test {
        val model = open()
        model.start()
        run(80, 20)
        model.stop()
        go(0, 0)
        model.start()
        go(2, 0)
        go(0, 2)
        go(90, 1)
        assertEquals(mbps(90, 20), model.state.value.results[Side.With4g])
    }

    @Test fun `a short trip to 4G doesn't lose the result on 5G`() = test {
        phone.connections.value = Connection.Standalone5g
        val model = open()
        model.start()
        go(400, 1)
        phone.connections.value = Connection.FourG
        go(0, 0)
        phone.connections.value = Connection.Standalone5g
        go(50, 1)
        assertEquals(mbps(400, 0), model.state.value.results[Side.Standalone5g])
    }

    @Test fun `next to no upload is no result`() = test {
        val model = open()
        model.start()
        go(80, 1)
        go(0, 0)
        up += 0.5
        go(0, 0)
        assertEquals(mbps(80, 0), model.state.value.results[Side.With4g])
    }

    @Test fun `results can be cleared, for this SIM`() = test {
        val model = open()
        model.start()
        run(80, 20)
        model.stop()
        phone.usesDataOf = 1
        model.start()
        run(30, 5)
        model.stop()
        model.clear()
        assertTrue(model.state.value.results.isEmpty())
        model.look()
        assertTrue(model.state.value.results.isEmpty())
        phone.usesDataOf = 0
        model.look()
        assertEquals(mapOf(Side.With4g to mbps(80, 20)), model.state.value.results)
    }

    @Test fun `next to no traffic is no measurement`() = test {
        val model = open()
        model.start()
        go(0, 0)
        assertTrue(model.state.value.results.isEmpty())
    }

    @Test fun `a connection that changes halfway starts over`() = test {
        val model = open()
        model.start()
        run(80, 20)
        phone.connections.value = Connection.Standalone5g
        run(30, 5)
        assertEquals(mapOf(Side.With4g to mbps(80, 20), Side.Standalone5g to mbps(30, 5)), model.state.value.results)
    }

    @Test fun `an unknown connection isn't saved`() = test {
        phone.connections.value = Connection.Unknown
        val model = open()
        model.start()
        go(80, 20)
        assertEquals(mbps(80, 20), model.state.value.now)
        assertTrue(model.state.value.results.isEmpty())
    }

    @Test fun `each SIM has its own results`() = test {
        val model = open()
        model.start()
        run(80, 20)
        model.stop()
        phone.usesDataOf = 1
        model.look()
        assertTrue(model.state.value.results.isEmpty())
    }

    @Test fun `nothing is measured after stopping`() = test {
        val model = open()
        model.start()
        model.stop()
        run(80, 20)
        assertTrue(model.state.value.results.isEmpty())
    }

    @Test fun `says when the test runs over Wi-Fi`() = test {
        wifi = true
        val model = open()
        model.start()
        go(230, 5)
        assertTrue(model.state.value.onWifi)
        assertTrue(model.state.value.results.isEmpty())
    }

    @Test fun `a test over mobile isn't on Wi-Fi`() = test {
        val model = open()
        model.start()
        go(230, 5)
        assertFalse(model.state.value.onWifi)
        go(0, 0)
        assertFalse(model.state.value.onWifi)
    }

    @Test fun `what a download sends back is no upload`() = test {
        val model = open()
        model.start()
        go(400, 8)
        assertEquals(mapOf(Side.With4g to mbps(400, 0)), model.state.value.results)
    }
}
