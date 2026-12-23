package fx.stay5g.app.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import fx.stay5g.app.Store
import fx.stay5g.app.home.HomeAction.Automatic
import fx.stay5g.app.home.HomeAction.Returned
import fx.stay5g.app.home.HomeAction.StayOn5g
import fx.stay5g.network.HelperState
import fx.stay5g.network.Connection
import fx.stay5g.network.NetworkTypes
import fx.stay5g.network.ShizukuState
import fx.stay5g.network.Sim
import fx.stay5g.network.SwitchResult
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SafetyNetTest {
    @get:Rule val folder = TemporaryFolder()
    private val dispatcher = UnconfinedTestDispatcher()
    private val phone = FakePhone()
    private lateinit var store: Store

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        store = Store(PreferenceDataStoreFactory.create(scope = backgroundScope) { folder.root.resolve("a.preferences_pb") })
        body()
    }

    /** On 5G only since a while, with the safety net running. */
    private suspend fun TestScope.on5gOnly(slot: Int = 0): HomeViewModel {
        phone.connections.value = Connection.Standalone5g
        phone.modes[slot] = NetworkTypes.FiveGOnly
        store.setMayBeOn(slot, true)
        val model = HomeViewModel(phone, store)
        backgroundScope.launch { model.state.collect {} }
        backgroundScope.launch { model.keepSafe() }
        model.onAction(Returned)
        return model
    }

    private fun useHelper() {
        phone.shizuku.value = ShizukuState.NotRunning
        phone.helper.value = HelperState.On
    }

    @Test fun `3 minutes without service switch back, and the app says why`() = test {
        val model = on5gOnly()
        phone.connections.value = Connection.NoService
        advanceTimeBy(3.minutes - 1.seconds)
        assertEquals(emptyList<Int>(), phone.automatics)
        advanceTimeBy(2.seconds)
        assertEquals(listOf(0), phone.automatics)
        assertEquals(Notice.SwitchedBack, model.state.value.notice)
        assertNull(model.safetyNet.first())
        advanceTimeBy(20.minutes)
        assertEquals(1, phone.automatics.size)
    }

    @Test fun `service coming back starts the 3 minutes again`() = test {
        on5gOnly()
        phone.connections.value = Connection.NoService
        advanceTimeBy(2.minutes)
        phone.connections.value = Connection.Standalone5g
        advanceTimeBy(1.minutes)
        phone.connections.value = Connection.NoService
        advanceTimeBy(2.minutes)
        assertEquals(emptyList<Int>(), phone.automatics)
        advanceTimeBy(61.seconds)
        assertEquals(listOf(0), phone.automatics)
    }

    @Test fun `an unknown connection isn't a lost one`() = test {
        on5gOnly()
        phone.connections.value = Connection.Unknown
        advanceTimeBy(10.minutes)
        assertEquals(emptyList<Int>(), phone.automatics)
    }

    @Test fun `airplane mode doesn't count, and the search after it gets 3 minutes of its own`() = test {
        on5gOnly()
        phone.searching = false
        phone.connections.value = Connection.NoService
        advanceTimeBy(60.minutes)
        phone.searching = true
        advanceTimeBy(2.minutes)
        assertEquals(emptyList<Int>(), phone.automatics)
        advanceTimeBy(2.minutes)
        assertEquals(listOf(0), phone.automatics)
    }

    @Test fun `airplane mode turned on while counting starts the 3 minutes again`() = test {
        on5gOnly()
        phone.connections.value = Connection.NoService
        advanceTimeBy(1.minutes)
        phone.searching = false
        advanceTimeBy(10.minutes)
        assertEquals(emptyList<Int>(), phone.automatics)
    }

    @Test fun `Shizuku switches while the phone is locked`() = test {
        on5gOnly()
        phone.locked = true
        phone.connections.value = Connection.NoService
        advanceTimeBy(181.seconds)
        assertEquals(listOf(0), phone.automatics)
    }

    @Test fun `the tap helper waits for an unlocked phone`() = test {
        useHelper()
        on5gOnly()
        phone.locked = true
        phone.connections.value = Connection.NoService
        advanceTimeBy(60.minutes)
        assertEquals(emptyList<Int>(), phone.automatics)
        phone.locked = false
        advanceTimeBy(2.seconds)
        assertEquals(listOf(0), phone.automatics)
    }

    @Test fun `service that is back before the phone is unlocked changes nothing`() = test {
        useHelper()
        on5gOnly()
        phone.locked = true
        phone.connections.value = Connection.NoService
        advanceTimeBy(10.minutes)
        phone.connections.value = Connection.Standalone5g
        phone.locked = false
        advanceTimeBy(10.minutes)
        assertEquals(emptyList<Int>(), phone.automatics)
    }

    @Test fun `Shizuku stopping hands over to the tap helper`() = test {
        val model = on5gOnly()
        useHelper()
        assertEquals(SafetyNet.OnWhenUnlocked, model.safetyNet.first())
        phone.connections.value = Connection.NoService
        advanceTimeBy(182.seconds)
        assertEquals(listOf(0), phone.automatics)
        assertEquals(Notice.SwitchedBack, model.state.value.notice)
    }

    @Test fun `waits for a call to end`() = test {
        on5gOnly()
        phone.inCall = true
        phone.connections.value = Connection.NoService
        advanceTimeBy(10.minutes)
        assertEquals(emptyList<Int>(), phone.automatics)
        phone.inCall = false
        advanceTimeBy(2.seconds)
        assertEquals(listOf(0), phone.automatics)
    }

    @Test fun `stops after 3 failed tries and says so, until there is service again`() = test {
        useHelper()
        phone.automaticResult = SwitchResult.ScreenFailed
        val model = on5gOnly()
        phone.connections.value = Connection.NoService
        advanceTimeBy(8.minutes)
        assertEquals(SafetyNet.OnWhenUnlocked, model.safetyNet.first())
        advanceTimeBy(60.minutes)
        assertEquals(listOf(0, 0, 0), phone.automatics)
        assertEquals(SafetyNet.Failed, model.safetyNet.first())
        phone.connections.value = Connection.Standalone5g
        assertEquals(SafetyNet.OnWhenUnlocked, model.safetyNet.first())
    }

    @Test fun `also looks after a SIM that isn't the picked one, and then shows it`() = test {
        phone.simList = listOf(Sim(0, "Jio"), Sim(1, "Airtel"))
        phone.modes[0] = NetworkTypes.Everything
        store.setSlot(0)
        val model = on5gOnly(slot = 1)
        assertEquals(0, model.state.value.slot)
        phone.connections.value = Connection.NoService
        advanceTimeBy(181.seconds)
        assertEquals(listOf(1), phone.automatics)
        assertEquals(1, model.state.value.slot)
        assertEquals(Notice.SwitchedBack, model.state.value.notice)
    }

    @Test fun `a mode changed outside the app is left alone`() = test {
        val model = on5gOnly()
        phone.modes[0] = NetworkTypes.FiveGAnd4g
        phone.connections.value = Connection.NoService
        advanceTimeBy(10.minutes)
        assertEquals(emptyList<Int>(), phone.automatics)
        assertNull(model.state.value.notice)
    }

    @Test fun `is there from the tap until Automatic, but leaves the check alone`() = test {
        val model = HomeViewModel(phone, store)
        backgroundScope.launch { model.state.collect {} }
        backgroundScope.launch { model.keepSafe() }
        model.onAction(Returned)
        assertNull(model.safetyNet.first())
        phone.connections.value = Connection.NoService
        model.onAction(StayOn5g)
        assertEquals(SafetyNet.On, model.safetyNet.first())
        // The check has an end of its own.
        advanceTimeBy(5.minutes)
        assertEquals(emptyList<Int>(), phone.automatics)
        phone.finishCheck(SwitchResult.Confirmed)
        assertEquals(SafetyNet.On, model.safetyNet.first())
        model.onAction(Automatic)
        assertNull(model.safetyNet.first())
    }

    @Test fun `isn't promised when the app can't switch`() = test {
        phone.shizuku.value = ShizukuState.NotRunning
        assertNull(on5gOnly().safetyNet.first())
    }
}
