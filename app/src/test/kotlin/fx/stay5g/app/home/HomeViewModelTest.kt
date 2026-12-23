package fx.stay5g.app.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import fx.stay5g.app.Store
import fx.stay5g.app.home.HomeAction.Allow5g
import fx.stay5g.app.home.HomeAction.Automatic
import fx.stay5g.app.home.HomeAction.CallsOver5g
import fx.stay5g.app.home.HomeAction.OpenHiddenScreen
import fx.stay5g.app.home.HomeAction.PermissionResult
import fx.stay5g.app.home.HomeAction.PickSim
import fx.stay5g.app.home.HomeAction.Returned
import fx.stay5g.app.home.HomeAction.StayOn5g
import fx.stay5g.designsystem.ModeChoice
import fx.stay5g.network.HelperState
import fx.stay5g.network.Connection
import fx.stay5g.network.NetworkTypes
import fx.stay5g.network.ShizukuState
import fx.stay5g.network.Sim
import fx.stay5g.network.SwitchResult
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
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

    private fun TestScope.open() = HomeViewModel(phone, store).also { model ->
        backgroundScope.launch { model.state.collect {} }
        model.onAction(Returned)
    }

    @Test fun `Shizuku ready gives one-tap`() = test {
        val model = open()
        assertEquals(Route.OneTap, model.state.value.route)
        assertEquals(false, model.state.value.held)
        phone.shizuku.value = ShizukuState.NotRunning
        assertEquals(Route.HiddenScreen, model.state.value.route)
        assertNull(model.state.value.held)
    }

    @Test fun `5G blocked to save battery can be allowed again, for the picked SIM`() = test {
        phone.simList = listOf(Sim(0, "Jio"), Sim(1, "Airtel"))
        val model = open()
        assertFalse(model.state.value.blocked5g)
        model.onAction(PickSim(1))
        phone.blocks5g = true
        model.onAction(Returned)
        assertTrue(model.state.value.blocked5g)
        model.onAction(Allow5g)
        assertEquals(1, phone.slotsUsed.last())
        assertFalse(model.state.value.blocked5g)
        assertEquals(Notice.Allowed5g, model.state.value.notice)
    }

    @Test fun `a phone that keeps 5G blocked says so`() = test {
        phone.blocks5g = true
        phone.keepsBlocking = true
        val model = open()
        model.onAction(Allow5g)
        assertTrue(model.state.value.blocked5g)
        assertEquals(Notice.StillBlocked, model.state.value.notice)
    }

    @Test fun `5G blocked again replaces the message that it is allowed`() = test {
        phone.blocks5g = true
        val model = open()
        model.onAction(Allow5g)
        model.onAction(Returned)
        assertEquals(Notice.Allowed5g, model.state.value.notice)
        phone.blocks5g = true
        model.onAction(Returned)
        assertTrue(model.state.value.blocked5g)
        assertNull(model.state.value.notice)
    }

    @Test fun `an older reading can't undo what allowing 5G showed`() = test {
        phone.blocks5g = true
        val model = open()
        val slow = CompletableDeferred<Unit>().also { phone.slowRead = it }
        model.onAction(Returned)
        phone.slowRead = null
        model.onAction(Allow5g)
        slow.complete(Unit)
        assertFalse(model.state.value.blocked5g)
        assertEquals(Notice.Allowed5g, model.state.value.notice)
    }

    @Test fun `coming back keeps the message about a missing hidden screen`() = test {
        phone.shizuku.value = ShizukuState.NotRunning
        phone.hasHiddenScreen = false
        val model = open()
        model.onAction(OpenHiddenScreen(ModeChoice.FiveGOnly))
        model.onAction(Returned)
        assertEquals(Notice.NoHiddenScreen, model.state.value.notice)
    }

    @Test fun `blocked 5G is only offered while Shizuku is ready`() = test {
        phone.blocks5g = true
        val model = open()
        assertTrue(model.state.value.blocked5g)
        phone.shizuku.value = ShizukuState.NotRunning
        assertFalse(model.state.value.blocked5g)
        model.onAction(Allow5g)
        assertEquals(Notice.NeedsSetup, model.state.value.notice)
    }

    @Test fun `calls over 5G shows what the phone says, each time the app returns`() = test {
        val model = open()
        assertEquals(false, model.state.value.callsOver5g)
        phone.calls5g = true
        model.onAction(Returned)
        assertEquals(true, model.state.value.callsOver5g)
        // A restart can turn it off again.
        phone.calls5g = false
        model.onAction(Returned)
        assertEquals(false, model.state.value.callsOver5g)
    }

    @Test fun `calls over 5G can be turned on and off, for the picked SIM`() = test {
        phone.simList = listOf(Sim(0, "Jio"), Sim(1, "Airtel"))
        val model = open()
        model.onAction(PickSim(1))
        model.onAction(CallsOver5g(true))
        assertEquals(true, phone.calls5g)
        assertEquals(true, model.state.value.callsOver5g)
        model.onAction(CallsOver5g(false))
        assertEquals(false, model.state.value.callsOver5g)
        assertNull(model.state.value.notice)
        assertEquals(1, phone.slotsUsed.last())
    }

    @Test fun `a phone that keeps calls over 5G off says so`() = test {
        phone.refusesCalls5g = true
        val model = open()
        model.onAction(CallsOver5g(true))
        assertEquals(false, model.state.value.callsOver5g)
        assertEquals(Notice.CallsUnchanged, model.state.value.notice)
        phone.refusesCalls5g = false
        model.onAction(CallsOver5g(true))
        assertNull(model.state.value.notice)
    }

    @Test fun `calls over 5G is unknown without Shizuku, phone access or a phone that has it`() = test {
        phone.calls5g = null
        val model = open()
        assertNull(model.state.value.callsOver5g)
        phone.calls5g = true
        phone.allowed = false
        model.onAction(Returned)
        assertNull(model.state.value.callsOver5g)
        phone.allowed = true
        model.onAction(Returned)
        assertEquals(true, model.state.value.callsOver5g)
        phone.shizuku.value = ShizukuState.NotRunning
        assertNull(model.state.value.callsOver5g)
        model.onAction(CallsOver5g(false))
        assertEquals(Notice.NeedsSetup, model.state.value.notice)
    }

    @Test fun `calls over 5G isn't changed during a call`() = test {
        val model = open()
        phone.inCall = true
        model.onAction(CallsOver5g(true))
        assertEquals(false, phone.calls5g)
        assertEquals(Notice.InCall, model.state.value.notice)
    }

    @Test fun `checking shows until the result`() = test {
        val model = open()
        model.onAction(StayOn5g)
        assertTrue(model.state.value.checking)
        phone.finishCheck(SwitchResult.Confirmed)
        assertFalse(model.state.value.checking)
        assertEquals(true, model.state.value.held)
        assertEquals(Notice.Confirmed, model.state.value.notice)
        assertTrue(model.state.value.showCallWarning)
    }

    @Test fun `a call leaves everything as it was`() = test {
        val model = open()
        model.onAction(StayOn5g)
        phone.mode = NetworkTypes.Everything
        phone.finishCheck(SwitchResult.InCall)
        assertFalse(model.state.value.checking)
        assertEquals(Notice.InCall, model.state.value.notice)
        assertFalse(model.state.value.showCallWarning)
        assertFalse(store.unconfirmed(0))
    }

    @Test fun `automatic refused for now still warns`() = test {
        phone.mode = NetworkTypes.FiveGOnly
        phone.timerRunning = true
        phone.automaticResult = SwitchResult.Retrying
        val model = open()
        model.onAction(Automatic)
        assertEquals(Notice.Retrying, model.state.value.notice)
        assertTrue(model.state.value.showCallWarning)
        assertTrue(store.unconfirmed(0))
    }

    @Test fun `a phone that refuses 5G only says so`() = test {
        val model = open()
        model.onAction(StayOn5g)
        phone.finishCheck(SwitchResult.Refused)
        assertEquals(false, model.state.value.held)
        assertEquals(Notice.Refused, model.state.value.notice)
        assertFalse(model.state.value.showCallWarning)
    }

    @Test fun `the hidden screen isn't opened during a call`() = test {
        phone.shizuku.value = ShizukuState.NotRunning
        phone.inCall = true
        val model = open()
        listOf(ModeChoice.FiveGOnly, ModeChoice.Automatic).forEach {
            model.onAction(OpenHiddenScreen(it))
            assertEquals(Notice.InCall, model.state.value.notice)
        }
        assertEquals(0, phone.hiddenScreensOpened)
        assertFalse(model.state.value.showCallWarning)
    }

    @Test fun `automatic works while checking`() = test {
        val model = open()
        model.onAction(StayOn5g)
        model.onAction(Automatic)
        assertFalse(model.state.value.checking)
        assertEquals(false, model.state.value.held)
        assertNull(model.state.value.notice)
        assertFalse(model.state.value.showCallWarning)
    }

    @Test fun `ignored offers the hidden screen`() = test {
        val model = open()
        model.onAction(StayOn5g)
        phone.mode = NetworkTypes.Everything
        phone.finishCheck(SwitchResult.Ignored)
        assertEquals(false, model.state.value.held)
        assertEquals(Notice.Ignored, model.state.value.notice)
    }

    @Test fun `losing control warns, then explains once the phone has switched back`() = test {
        val model = open()
        model.onAction(StayOn5g)
        phone.shizuku.value = ShizukuState.NotRunning
        phone.finishCheck(SwitchResult.LostControl)
        assertEquals(Notice.LostControl, model.state.value.notice)
        assertTrue(model.state.value.showCallWarning)
        phone.mode = NetworkTypes.Everything
        phone.shizuku.value = ShizukuState.Ready
        assertEquals(Notice.SwitchUndone, model.state.value.notice)
        assertFalse(model.state.value.showCallWarning)
    }

    @Test fun `Shizuku stopping just before a tap is explained`() = test {
        val model = open()
        model.onAction(StayOn5g)
        phone.mode = NetworkTypes.Everything
        phone.shizuku.value = ShizukuState.NotRunning
        phone.finishCheck(SwitchResult.NeedsSetup)
        assertEquals(Notice.NeedsSetup, model.state.value.notice)
        assertFalse(model.state.value.showCallWarning)
    }

    @Test fun `hidden route never claims a mode`() = test {
        phone.shizuku.value = ShizukuState.NotInstalled
        phone.connections.value = Connection.Standalone5g
        val model = open()
        assertFalse(model.state.value.showCallWarning)
        model.onAction(OpenHiddenScreen(ModeChoice.FiveGOnly))
        model.onAction(Returned)
        assertNull(model.state.value.held)
        assertTrue(model.state.value.showCallWarning)
    }

    @Test fun `back to automatic warns until the person says it's done`() = test {
        phone.shizuku.value = ShizukuState.NotInstalled
        val model = open()
        model.onAction(OpenHiddenScreen(ModeChoice.FiveGOnly))
        model.onAction(OpenHiddenScreen(ModeChoice.Automatic))
        model.onAction(Returned)
        assertTrue(model.state.value.showCallWarning)
        assertEquals(Notice.ConfirmAutomatic, model.state.value.notice)
        model.onAction(HomeAction.ConfirmedOff)
        assertFalse(model.state.value.showCallWarning)
        assertNull(model.state.value.notice)
        model.onAction(Returned)
        assertFalse(model.state.value.showCallWarning)
    }

    @Test fun `opening the 5G only steps without choosing it leaves no warning`() = test {
        phone.shizuku.value = ShizukuState.NotInstalled
        val model = open()
        model.onAction(OpenHiddenScreen(ModeChoice.FiveGOnly))
        model.onAction(Returned)
        // Warns until the person answers, in case they did choose it.
        assertEquals(Notice.Confirm5gOnly, model.state.value.notice)
        assertTrue(model.state.value.showCallWarning)
        model.onAction(HomeAction.ConfirmedOff)
        model.onAction(Returned)
        assertNull(model.state.value.notice)
        assertFalse(model.state.value.showCallWarning)
        assertFalse(store.mayBeOn(0))
    }

    @Test fun `choosing 5G only in the hidden screen keeps the warning`() = test {
        phone.shizuku.value = ShizukuState.NotInstalled
        val model = open()
        model.onAction(OpenHiddenScreen(ModeChoice.FiveGOnly))
        model.onAction(HomeAction.DismissNotice)
        model.onAction(Returned)
        assertNull(model.state.value.notice)
        assertTrue(model.state.value.showCallWarning)
        // It may be on already, so not choosing it again proves nothing.
        model.onAction(OpenHiddenScreen(ModeChoice.FiveGOnly))
        assertNull(model.state.value.notice)
        assertTrue(model.state.value.showCallWarning)
    }

    @Test fun `asks nothing once the phone can say it itself`() = test {
        phone.mode = NetworkTypes.FiveGOnly
        phone.shizuku.value = ShizukuState.NotRunning
        listOf(ModeChoice.FiveGOnly, ModeChoice.Automatic).forEach {
            phone.shizuku.value = ShizukuState.NotRunning
            val model = open()
            model.onAction(OpenHiddenScreen(it))
            phone.shizuku.value = ShizukuState.Ready
            assertNull(model.state.value.notice)
            assertTrue(model.state.value.showCallWarning)
        }
    }

    @Test fun `back to automatic asks nothing when 5G only was never chosen`() = test {
        phone.shizuku.value = ShizukuState.NotInstalled
        val model = open()
        model.onAction(OpenHiddenScreen(ModeChoice.Automatic))
        assertNull(model.state.value.notice)
        assertFalse(model.state.value.showCallWarning)
    }

    @Test fun `a running timer keeps the warning whatever the phone reports`() = test {
        val model = open()
        model.onAction(StayOn5g)
        phone.mode = NetworkTypes.Everything
        phone.timerRunning = true
        phone.finishCheck(SwitchResult.Retrying)
        model.onAction(Returned)
        assertEquals(true, model.state.value.held)
        assertTrue(model.state.value.showCallWarning)
        assertEquals(Notice.Retrying, model.state.value.notice)
        phone.timerRunning = false
        advanceTimeBy(36.seconds)
        assertEquals(false, model.state.value.held)
        assertFalse(model.state.value.showCallWarning)
        assertNull(model.state.value.notice)
    }

    @Test fun `automatic that gets no answer promises nothing`() = test {
        phone.mode = NetworkTypes.FiveGOnly
        phone.automaticResult = SwitchResult.LostControl
        val model = open()
        model.onAction(Automatic)
        assertEquals(Notice.Unfinished, model.state.value.notice)
        assertTrue(model.state.value.showCallWarning)
    }

    @Test fun `automatic needs phone access, or it could change the wrong SIM`() = test {
        phone.allowed = false
        val model = open()
        model.onAction(Automatic)
        assertEquals(Notice.NeedsPermission, model.state.value.notice)
        assertTrue(phone.slotsUsed.isEmpty())
    }

    @Test fun `the steps float only once the hidden screen has opened`() = test {
        phone.shizuku.value = ShizukuState.NotInstalled
        phone.hasHiddenScreen = false
        val model = open()
        model.onAction(OpenHiddenScreen(ModeChoice.FiveGOnly))
        assertNull(model.state.value.floating)
        phone.hasHiddenScreen = true
        listOf(ModeChoice.FiveGOnly, ModeChoice.Automatic).forEach {
            model.onAction(OpenHiddenScreen(it))
            assertEquals(it, model.state.value.floating)
        }
        // Focus comes back for a moment while the sheet closes.
        model.onAction(Returned)
        assertEquals(ModeChoice.Automatic, model.state.value.floating)
        model.onAction(HomeAction.FloatingClosed)
        assertNull(model.state.value.floating)
    }

    @Test fun `no hidden screen says so and warns of nothing`() = test {
        phone.shizuku.value = ShizukuState.NotInstalled
        phone.hasHiddenScreen = false
        val model = open()
        model.onAction(OpenHiddenScreen(ModeChoice.FiveGOnly))
        assertEquals(Notice.NoHiddenScreen, model.state.value.notice)
        assertFalse(model.state.value.showCallWarning)
    }

    @Test fun `still warns after a restart stops Shizuku`() = test {
        open().onAction(StayOn5g)
        phone.finishCheck(SwitchResult.Confirmed)
        phone.shizuku.value = ShizukuState.NotRunning
        assertTrue(open().state.value.showCallWarning)
    }

    @Test fun `5G only that was already on is remembered too`() = test {
        phone.mode = NetworkTypes.FiveGOnly
        assertEquals(true, open().state.value.held)
        phone.shizuku.value = ShizukuState.NotRunning
        assertTrue(open().state.value.showCallWarning)
    }

    @Test fun `automatic after Shizuku stopped mid-check does not claim it worked`() = test {
        val model = open()
        model.onAction(StayOn5g)
        phone.shizuku.value = ShizukuState.NotRunning
        model.onAction(Automatic)
        assertNull(model.state.value.held)
        assertEquals(Notice.LostControl, model.state.value.notice)
        assertTrue(model.state.value.showCallWarning)
        phone.mode = NetworkTypes.Everything
        phone.shizuku.value = ShizukuState.Ready
        assertEquals(Notice.SwitchUndone, model.state.value.notice)
    }

    @Test fun `reopened after dying mid-check explains it`() = test {
        store.setUnconfirmed(0, true)
        val model = open()
        assertEquals(Notice.SwitchUndone, model.state.value.notice)
        assertFalse(store.unconfirmed(0))
    }

    @Test fun `reopened mid-check with 5G still set warns, then looks again`() = test {
        store.setUnconfirmed(0, true)
        phone.mode = NetworkTypes.FiveGOnly
        phone.timerRunning = true
        val model = open()
        assertEquals(true, model.state.value.held)
        assertTrue(model.state.value.showCallWarning)
        phone.mode = NetworkTypes.Everything
        phone.timerRunning = false
        advanceTimeBy(36.seconds)
        assertEquals(false, model.state.value.held)
        assertEquals(Notice.SwitchUndone, model.state.value.notice)
    }

    @Test fun `a switch back held up by a call is still explained later`() = test {
        store.setUnconfirmed(0, true)
        phone.mode = NetworkTypes.FiveGOnly
        phone.timerRunning = true
        val model = open()
        advanceTimeBy(120.seconds)
        assertTrue(store.unconfirmed(0))
        phone.mode = NetworkTypes.Everything
        phone.timerRunning = false
        advanceTimeBy(36.seconds)
        assertEquals(Notice.SwitchUndone, model.state.value.notice)
        assertFalse(store.unconfirmed(0))
    }

    @Test fun `5G only without a timer is there to stay`() = test {
        store.setUnconfirmed(0, true)
        phone.mode = NetworkTypes.FiveGOnly
        val model = open()
        assertFalse(store.unconfirmed(0))
        assertTrue(model.state.value.showCallWarning)
    }

    @Test fun `permission denied still allows the hidden screen`() = test {
        phone.allowed = false
        phone.shizuku.value = ShizukuState.NotInstalled
        phone.connections.value = Connection.Unknown
        val model = open()
        assertTrue(model.state.value.needsPhonePermission)
        assertEquals(Connection.Unknown, model.state.value.connection)
        model.onAction(OpenHiddenScreen(ModeChoice.FiveGOnly))
        assertTrue(model.state.value.showCallWarning)
    }

    @Test fun `allowing phone access finds the SIMs`() = test {
        phone.allowed = false
        phone.simList = listOf(Sim(1, "Jio"))
        val model = open()
        phone.allowed = true
        model.onAction(PermissionResult)
        assertFalse(model.state.value.needsPhonePermission)
        assertEquals(1, model.state.value.slot)
    }

    @Test fun `only SIM in the second slot is used`() = test {
        phone.simList = listOf(Sim(1, "Jio"))
        val model = open()
        model.onAction(StayOn5g)
        assertEquals(setOf(1), phone.slotsUsed.toSet())
        assertEquals(1, model.state.value.sims.size)
    }

    @Test fun `picked SIM is remembered but not changed during a check`() = test {
        phone.simList = listOf(Sim(0, "Jio"), Sim(1, "Airtel"))
        val model = open()
        model.onAction(PickSim(1))
        model.onAction(StayOn5g)
        model.onAction(PickSim(0))
        assertEquals(1, model.state.value.slot)
        assertEquals(1, open().state.value.slot)
    }

    @Test fun `5G blocked to save battery is allowed before the check`() = test {
        phone.blocks5g = true
        val model = open()
        model.onAction(StayOn5g)
        assertFalse(phone.blocks5g)
        phone.finishCheck(SwitchResult.Confirmed)
        assertFalse(model.state.value.blocked5g)
    }

    @Test fun `no service while 5G stays blocked blames the block, not the coverage`() = test {
        phone.blocks5g = true
        phone.keepsBlocking = true
        val model = open()
        model.onAction(StayOn5g)
        phone.mode = NetworkTypes.Everything
        phone.finishCheck(SwitchResult.NoService)
        assertEquals(Notice.StillBlocked, model.state.value.notice)
        assertTrue(model.state.value.blocked5g)
    }

    @Test fun `automatic right after 5G only wins`() = test {
        phone.blocks5g = true
        val model = open()
        val slow = CompletableDeferred<Unit>().also { phone.slowRead = it }
        model.onAction(StayOn5g)
        model.onAction(Automatic)
        phone.slowRead = null
        slow.complete(Unit)
        assertEquals(false, model.state.value.held)
        assertFalse(phone.mode!!.isFiveGOnly)
        assertFalse(model.state.value.showCallWarning)
        assertFalse(store.unconfirmed(0))
    }

    @Test fun `reopened after dying mid-check without Shizuku says what to do, once`() = test {
        store.setUnconfirmed(0, true)
        store.setMayBeOn(0, true)
        phone.shizuku.value = ShizukuState.NotRunning
        val model = open()
        assertEquals(Notice.Unfinished, model.state.value.notice)
        assertTrue(model.state.value.showCallWarning)
        model.onAction(HomeAction.DismissNotice)
        model.onAction(Returned)
        assertNull(model.state.value.notice)
        phone.shizuku.value = ShizukuState.Ready
        assertEquals(Notice.SwitchUndone, model.state.value.notice)
    }

    @Test fun `asking to start Shizuku ends once it answers`() = test {
        store.setUnconfirmed(0, true)
        phone.mode = NetworkTypes.FiveGOnly
        phone.shizuku.value = ShizukuState.NotRunning
        val model = open()
        assertEquals(Notice.Unfinished, model.state.value.notice)
        phone.shizuku.value = ShizukuState.Ready
        assertNull(model.state.value.notice)
        assertEquals(true, model.state.value.held)
    }

    @Test fun `an unfinished switch on one SIM survives a switch on the other`() = test {
        phone.simList = listOf(Sim(0, "Jio"), Sim(1, "Airtel"))
        store.setUnconfirmed(0, true)
        store.setSlot(1)
        val model = open()
        model.onAction(StayOn5g)
        phone.finishCheck(SwitchResult.Confirmed)
        phone.mode = NetworkTypes.Everything
        model.onAction(PickSim(0))
        assertEquals(Notice.SwitchUndone, model.state.value.notice)
    }

    @Test fun `one-tap isn't offered before Android 12`() = test {
        assertTrue(open().state.value.canSetUpOneTap)
        phone.shizuku.value = ShizukuState.Unsupported
        assertFalse(open().state.value.canSetUpOneTap)
    }

    @Test fun `the tile turns 5G only on and opens the app to show the check`() = test {
        val model = open()
        assertTrue(model.toggle())
        assertTrue(model.state.value.checking)
        phone.finishCheck(SwitchResult.Confirmed)
        assertEquals(true, model.state.value.held)
    }

    @Test fun `the tile goes back to automatic without opening the app`() = test {
        phone.mode = NetworkTypes.FiveGOnly
        val model = open()
        assertFalse(model.toggle())
        assertEquals(false, model.state.value.held)
    }

    @Test fun `the tile stops a check`() = test {
        val model = open()
        model.toggle()
        assertFalse(model.toggle())
        assertFalse(model.state.value.checking)
        assertEquals(false, model.state.value.held)
    }

    @Test fun `the tile acts on the mode the phone has now, not the one it had`() = test {
        val model = open()
        phone.mode = NetworkTypes.FiveGOnly
        assertFalse(model.toggle())
        assertEquals(NetworkTypes.Everything, phone.mode)
    }

    @Test fun `the tile only opens the app when it can't read the mode`() = test {
        phone.shizuku.value = ShizukuState.NotRunning
        val model = open()
        assertTrue(model.toggle())
        phone.shizuku.value = ShizukuState.Ready
        phone.allowed = false
        assertTrue(model.toggle())
        assertEquals(NetworkTypes.Everything, phone.mode)
        assertNull(model.state.value.notice)
    }

    @Test fun `a weak 5G signal shows as it comes and goes`() = test {
        val model = open()
        assertFalse(model.state.value.weak5g)
        phone.weak.value = true
        assertTrue(model.state.value.weak5g)
        phone.weak.value = false
        assertFalse(model.state.value.weak5g)
    }

    @Test fun `the tile opens the app when switching back didn't work`() = test {
        phone.mode = NetworkTypes.FiveGOnly
        phone.automaticResult = SwitchResult.Retrying
        val model = open()
        assertTrue(model.toggle())
        assertEquals(Notice.Retrying, model.state.value.notice)
    }

    @Test fun `starts with the SIM that has mobile data, until the person picks one`() = test {
        phone.simList = listOf(Sim(0, "Jio"), Sim(1, "Airtel"))
        phone.usesDataOf = 1
        val model = open()
        assertEquals(1, model.state.value.slot)
        model.onAction(PickSim(0))
        model.onAction(Returned)
        assertEquals(0, model.state.value.slot)
    }

    @Test fun `keeps the SIM it switched, wherever mobile data goes next`() = test {
        phone.simList = listOf(Sim(0, "Jio"), Sim(1, "Airtel"))
        phone.usesDataOf = 1
        val model = open()
        model.onAction(StayOn5g)
        phone.finishCheck(SwitchResult.Confirmed)
        phone.usesDataOf = 0
        model.onAction(Returned)
        assertEquals(1, model.state.value.slot)
    }

    @Test fun `a picked SIM that is gone for a while is used again when it's back`() = test {
        store.setSlot(1)
        val model = open()
        assertEquals(0, model.state.value.slot)
        phone.simList = listOf(Sim(0, "Jio"), Sim(1, "Airtel"))
        model.onAction(Returned)
        assertEquals(1, model.state.value.slot)
    }

    @Test fun `the other SIM on 5G only isn't forgotten`() = test {
        phone.simList = listOf(Sim(0, "Jio"), Sim(1, "Airtel"))
        phone.modes[0] = NetworkTypes.FiveGOnly
        val model = open()
        assertNull(model.state.value.alsoOn)
        model.onAction(PickSim(1))
        assertEquals(Sim(0, "Jio"), model.state.value.alsoOn)
        assertFalse(model.state.value.showCallWarning)
        phone.modes.clear()
        model.onAction(Returned)
        assertNull(model.state.value.alsoOn)
    }

    @Test fun `the other SIM is remembered without Shizuku too`() = test {
        phone.shizuku.value = ShizukuState.NotRunning
        phone.simList = listOf(Sim(0, "Jio"), Sim(1, "Airtel"))
        store.setMayBeOn(0, true)
        store.setSlot(1)
        assertEquals(Sim(0, "Jio"), open().state.value.alsoOn)
    }

    @Test fun `coming back during a switch to automatic doesn't take its steps for the result`() = test {
        phone.mode = NetworkTypes.FiveGOnly
        val model = open()
        val slow = CompletableDeferred<Unit>().also { phone.slowAutomatic = it }
        phone.automaticResult = SwitchResult.Retrying
        model.onAction(Automatic)
        model.onAction(Returned)
        assertTrue(model.state.value.showCallWarning)
        assertTrue(store.mayBeOn(0))
        slow.complete(Unit)
        assertEquals(Notice.Retrying, model.state.value.notice)
    }

    @Test fun `a call leaves the battery saver's block alone`() = test {
        phone.blocks5g = true
        phone.inCall = true
        val model = open()
        model.onAction(StayOn5g)
        phone.finishCheck(SwitchResult.InCall)
        assertTrue(phone.blocks5g)
        assertTrue(model.state.value.blocked5g)
    }

    private fun TestScope.openWithHelper(): HomeViewModel {
        phone.shizuku.value = ShizukuState.NotRunning
        phone.helper.value = HelperState.On
        return open()
    }

    @Test fun `the tap helper gives one-tap without Shizuku, and Shizuku goes first`() = test {
        val model = openWithHelper()
        assertEquals(Route.Helper, model.state.value.route)
        phone.shizuku.value = ShizukuState.Ready
        assertEquals(Route.OneTap, model.state.value.route)
        phone.shizuku.value = ShizukuState.NotRunning
        phone.helper.value = HelperState.Off
        assertEquals(Route.HiddenScreen, model.state.value.route)
    }

    @Test fun `with the tap helper, the last choice stays shown after coming back`() = test {
        val model = openWithHelper()
        assertEquals(false, model.state.value.isOn)
        model.onAction(StayOn5g)
        phone.finishCheck(SwitchResult.Confirmed)
        model.onAction(Returned)
        assertEquals(true, model.state.value.isOn)
        assertEquals(Notice.Confirmed, model.state.value.notice)
        assertTrue(model.state.value.showCallWarning)
        model.onAction(Automatic)
        model.onAction(Returned)
        assertEquals(false, model.state.value.isOn)
        assertNull(model.state.value.notice)
        assertFalse(model.state.value.showCallWarning)
    }

    @Test fun `failing on the network screen keeps what was known`() = test {
        val model = openWithHelper()
        model.onAction(StayOn5g)
        phone.finishCheck(SwitchResult.ScreenFailed)
        assertEquals(Notice.ScreenFailed, model.state.value.notice)
        assertEquals(false, model.state.value.isOn)
        assertFalse(model.state.value.checking)
        assertFalse(store.unconfirmed(0))
        assertFalse(store.mayBeOn(0))

        store.setMayBeOn(0, true)
        phone.automaticResult = SwitchResult.ScreenFailed
        model.onAction(Automatic)
        assertEquals(Notice.ScreenFailed, model.state.value.notice)
        assertEquals(true, model.state.value.isOn)
        assertTrue(store.mayBeOn(0))
    }

    @Test fun `not knowing how it ended warns as if 5G only is on`() = test {
        val model = openWithHelper()
        model.onAction(StayOn5g)
        phone.finishCheck(SwitchResult.ScreenUnsure)
        model.onAction(Returned)
        assertEquals(Notice.ScreenUnsure, model.state.value.notice)
        assertTrue(model.state.value.showCallWarning)
        assertFalse(model.state.value.checking)
        assertTrue(store.mayBeOn(0))
    }

    /** No timer in the phone is there to help, so it must not promise one. */
    @Test fun `with the tap helper, a check cut short never promises to switch back`() = test {
        val model = openWithHelper()
        store.setUnconfirmed(0, true)
        store.setMayBeOn(0, true)
        phone.automaticResult = SwitchResult.InCall
        model.onAction(Automatic)
        assertEquals(Notice.InCall, model.state.value.notice)
        assertTrue(model.state.value.showCallWarning)
        assertTrue(store.unconfirmed(0))
    }

    @Test fun `the tile switches both ways with the tap helper, once the app is in front`() = test {
        val model = openWithHelper()
        model.toggleWhenShown()
        // The tile itself also asks for a fresh look, before the app is there.
        model.onAction(Returned)
        assertFalse(model.state.value.checking)
        model.shown()
        assertTrue(model.state.value.checking)
        phone.finishCheck(SwitchResult.Confirmed)
        assertEquals(true, model.state.value.isOn)
        model.shown()
        assertEquals(true, model.state.value.isOn)
        model.toggleWhenShown()
        model.shown()
        assertEquals(false, model.state.value.isOn)
    }

    @Test fun `a tile tap that never reached the app is forgotten`() = test {
        val model = openWithHelper()
        model.toggleWhenShown()
        advanceTimeBy(6.seconds)
        model.shown()
        assertFalse(model.state.value.checking)
    }

    @Test fun `choosing by hand still asks what was chosen while the tap helper is on`() = test {
        val model = openWithHelper()
        model.onAction(OpenHiddenScreen(ModeChoice.FiveGOnly))
        model.onAction(Returned)
        assertEquals(Notice.Confirm5gOnly, model.state.value.notice)
    }
}
