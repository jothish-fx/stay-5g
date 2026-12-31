package fx.stay5g.app.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import fx.stay5g.designsystem.ModeChoice
import fx.stay5g.designsystem.StayTheme
import fx.stay5g.network.Connection
import fx.stay5g.network.Sim
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class HomeScreenTest {
    /** Animations are off, or the checking shape would turn forever and the test would wait for it. */
    @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = object : MotionDurationScale { override val scaleFactor = 0f }))
    private val sent = mutableListOf<HomeAction>()
    private var asked = 0
    private var setups = 0

    private fun show(state: HomeState) = compose.setContent {
        StayTheme { HomeScreen(state, { sent += it }, onAskPermission = { asked++ }, onSetup = { setups++ }, onSpeed = {}, onSettings = {}) }
    }

    /** The switch isn't in a part that scrolls, because it is always on the screen. */
    private fun tap(text: String) = compose.onNodeWithText(text).run { if (text !in SWITCH) performScrollTo() else this }.performClick()

    @Test fun `one-tap switches straight away`() {
        show(HomeState(route = Route.OneTap, held = false))
        compose.onNodeWithText("Automatic").assertIsOn()
        tap("5G only")
        assertEquals(listOf<HomeAction>(HomeAction.StayOn5g), sent)
    }

    @Test fun `blocked 5G has a button to allow it`() {
        show(HomeState(route = Route.OneTap, held = false, blocked5g = true))
        compose.onNodeWithText("Your phone is blocking 5G to save battery.").assertExists()
        tap("Allow 5G")
        assertEquals(listOf<HomeAction>(HomeAction.Allow5g), sent)
    }

    @Test fun `4G after choosing 5G only is explained`() {
        show(HomeState(Connection.FourG, showCallWarning = true))
        compose.onNodeWithText("5G only did not start. This SIM may also need 4G.").assertExists()
    }

    @Test fun `going back to automatic isn't called a failure`() {
        var notice by mutableStateOf(Notice.ConfirmAutomatic)
        compose.setContent {
            StayTheme { HomeScreen(HomeState(Connection.FourG, showCallWarning = true, notice = notice), {}, {}, {}, {}, {}) }
        }
        listOf(Notice.ConfirmAutomatic, Notice.Retrying, Notice.Unfinished).forEach {
            notice = it
            compose.onNodeWithText("did not start", substring = true).assertDoesNotExist()
        }
    }

    @Test fun `asks whether 4G was turned back on`() {
        show(HomeState(showCallWarning = true, notice = Notice.ConfirmAutomatic))
        tap("Yes")
        assertEquals(listOf<HomeAction>(HomeAction.ConfirmedOff), sent)
    }

    @Test fun `asks whether 5G only was chosen before calling it a failure`() {
        show(HomeState(Connection.FourG, showCallWarning = true, notice = Notice.Confirm5gOnly))
        compose.onNodeWithText("did not start", substring = true).assertDoesNotExist()
        tap("No")
        tap("Yes")
        assertEquals(listOf(HomeAction.ConfirmedOff, HomeAction.DismissNotice), sent)
    }

    @Test fun `no button when 5G isn't blocked`() {
        show(HomeState(route = Route.OneTap, held = false))
        compose.onNodeWithText("Allow 5G").assertDoesNotExist()
    }

    @Test fun `a check can be stopped with Automatic`() {
        show(HomeState(route = Route.OneTap, held = false, checking = true))
        compose.onNodeWithText("5G only").assertIsOn()
        tap("Automatic")
        assertEquals(listOf<HomeAction>(HomeAction.Automatic), sent)
    }

    @Test fun `hidden route shows neither side as on, and explains before opening`() {
        show(HomeState(route = Route.HiddenScreen))
        compose.onNodeWithText("Back to Automatic").assertIsOff()
        compose.onNodeWithText("Set 5G only").assertIsOff()
        tap("Set 5G only")
        assertEquals(emptyList<HomeAction>(), sent)
        compose.onNodeWithText("Open network screen").performClick()
        assertEquals(listOf<HomeAction>(HomeAction.OpenHiddenScreen(ModeChoice.FiveGOnly)), sent)
    }

    @Test fun `the steps name the only SIM when it is in the second slot`() {
        show(HomeState(sims = listOf(Sim(1, "Jio")), slot = 1))
        tap("Set 5G only")
        compose.onNodeWithText("Choose “Phone 1” at the top. That is Jio.").assertExists()
    }

    @Test fun `the steps stay general when the SIMs are unknown`() {
        show(HomeState(needsPhonePermission = true))
        tap("Set 5G only")
        compose.onNodeWithText("Choose your SIM at the top. The first slot is “Phone 0”.").assertExists()
    }

    @Test fun `the call warning shows with the way back`() {
        show(HomeState(showCallWarning = true))
        compose.onNodeWithText("Calls may not work, including emergency calls.").assertIsDisplayed()
        compose.onNodeWithText("Back to Automatic").assertIsDisplayed()
    }

    @Test fun `ignored offers the hidden screen for what was asked`() {
        show(HomeState(route = Route.OneTap, held = false, notice = Notice.Ignored))
        tap("Use network screen")
        compose.onNodeWithText("Open network screen").performClick()
        assertEquals(listOf<HomeAction>(HomeAction.OpenHiddenScreen(ModeChoice.FiveGOnly)), sent)
    }

    @Test fun `ignored while turning it off offers the way back`() {
        show(HomeState(route = Route.OneTap, held = true, notice = Notice.Ignored))
        tap("Use network screen")
        compose.onNodeWithText("Open network screen").performClick()
        assertEquals(listOf<HomeAction>(HomeAction.OpenHiddenScreen(ModeChoice.Automatic)), sent)
    }

    @Test fun `phone access is asked for where it is missing`() {
        show(HomeState(needsPhonePermission = true))
        tap("Allow phone access")
        assertEquals(1, asked)
    }

    @Test fun `SIMs can be picked only when there are two`() {
        show(HomeState(sims = listOf(Sim(0, "Jio"), Sim(1, "Airtel"))))
        tap("Airtel")
        assertEquals(listOf<HomeAction>(HomeAction.PickSim(1)), sent)
    }

    @Test fun `one SIM hides the picker`() {
        show(HomeState(connection = Connection.FourG, sims = listOf(Sim(1, "Jio"))))
        compose.onNodeWithText("Jio").assertDoesNotExist()
    }

    @Test fun `setup is offered until one-tap works`() {
        show(HomeState(route = Route.HiddenScreen))
        tap("Set up one-tap")
        assertEquals(1, setups)
    }

    @Test fun `no signal on 5G only points to the way back`() {
        var notice by mutableStateOf<Notice?>(null)
        compose.setContent {
            StayTheme { HomeScreen(HomeState(Connection.NoService, Route.OneTap, held = true, showCallWarning = true, notice = notice), {}, {}, {}, {}, {}) }
        }
        listOf(null, Notice.Confirmed).forEach {
            notice = it
            compose.onNodeWithText("No signal on 5G only here. Choose Automatic to use 4G.").assertExists()
        }
    }

    @Test fun `no signal on automatic doesn't blame 5G only`() {
        show(HomeState(Connection.NoService, Route.OneTap, held = false))
        compose.onNodeWithText("No signal on 5G only", substring = true).assertDoesNotExist()
    }

    @Test fun `the call warning says when calls over 5G is off`() {
        show(HomeState(showCallWarning = true, callsOver5g = false))
        compose.onNodeWithText("Calls over 5G is off. Calls may not work, including emergency calls.").assertExists()
    }

    @Test fun `calls over 5G can be turned on from the warning, but not during a check`() {
        var state by mutableStateOf(HomeState(route = Route.OneTap, held = true, showCallWarning = true, callsOver5g = false))
        compose.setContent { StayTheme { HomeScreen(state, { sent += it }, {}, {}, {}, {}) } }
        tap("Turn on")
        assertEquals(listOf<HomeAction>(HomeAction.CallsOver5g(true)), sent)
        state = state.copy(checking = true)
        compose.onNodeWithText("Turn on").assertDoesNotExist()
    }

    @Test fun `the call risk is there before switching`() {
        show(HomeState(route = Route.OneTap, held = false))
        compose.onNodeWithText("On 5G only, calls may not work, including emergency calls.").assertIsDisplayed()
    }

    @Test fun `by hand, the steps say that nothing switches back by itself`() {
        show(HomeState())
        tap("Set 5G only")
        compose.onNodeWithText("cannot switch back by itself", substring = true).assertExists()
    }

    @Test fun `with one-tap running, the steps don't say that nothing switches back`() {
        show(HomeState(route = Route.OneTap, held = false, notice = Notice.Ignored))
        tap("Use network screen")
        compose.onNodeWithText("cannot switch back by itself", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Calls may not work, including emergency calls.").assertExists()
    }

    @Test fun `one-tap isn't offered where it can't work`() {
        show(HomeState(canSetUpOneTap = false, notice = Notice.NoHiddenScreen))
        compose.onNodeWithText("Set up one-tap").assertDoesNotExist()
        compose.onNodeWithText("one-tap needs Android 12", substring = true).assertExists()
    }

    @Test fun `weak 5G is only mentioned on standalone 5G`() {
        var state by mutableStateOf(HomeState(Connection.Standalone5g, weak5g = true))
        compose.setContent { StayTheme { HomeScreen(state, {}, {}, {}, {}, {}) } }
        compose.onNodeWithText("The 5G signal is weak here. Calls and data may stop.").assertExists()
        state = state.copy(connection = Connection.FourG)
        compose.onNodeWithText("weak", substring = true).assertDoesNotExist()
    }

    @Test fun `the other SIM on 5G only is named`() {
        show(HomeState(Connection.FourG, Route.OneTap, held = false, alsoOn = Sim(0, "Jio")))
        compose.onNodeWithText("Jio", substring = true).assertExists()
    }

    @Test fun `on 5G only isn't claimed while the phone is on 4G`() {
        show(HomeState(Connection.FourG, Route.OneTap, held = true, notice = Notice.Confirmed, showCallWarning = true))
        compose.onNodeWithText("switches back to Automatic after", substring = true).assertDoesNotExist()
        compose.onNodeWithText("5G only did not start.", substring = true).assertExists()
    }

    @Test fun `the result says when it switches back later`() {
        show(HomeState(Connection.Standalone5g, Route.OneTap, held = true, notice = Notice.Confirmed, showCallWarning = true))
        compose.onNodeWithText("after 3 minutes without service", substring = true).assertExists()
    }

    @Test fun `while one-tap re-arms itself, it doesn't offer a new setup`() {
        show(HomeState(oneTap = OneTap.ReArming))
        compose.onNodeWithText("starting again", substring = true).assertExists()
        compose.onNodeWithText("Set up one-tap").assertDoesNotExist()
    }

    @Test fun `with wireless debugging off, it asks to turn that back on`() {
        show(HomeState(oneTap = OneTap.DebuggingOff))
        compose.onNodeWithText("needs Wireless debugging", substring = true).assertExists()
        compose.onNodeWithText("Set up one-tap").assertDoesNotExist()
        compose.onNodeWithText("Fix one-tap").assertExists()
    }

    @Test fun `without Wi-Fi, it says it is waiting, and offers no fix`() {
        show(HomeState(oneTap = OneTap.NoWifi))
        compose.onNodeWithText("waiting for Wi-Fi", substring = true).assertExists()
        compose.onNodeWithText("Set up one-tap").assertDoesNotExist()
        compose.onNodeWithText("Fix one-tap").assertDoesNotExist()
    }

    /** Those versions switch wireless debugging off without Wi-Fi, so nothing starts by itself. */
    @Config(sdk = [36])
    @Test fun `before Android 17, without Wi-Fi, it says to switch wireless debugging on`() {
        show(HomeState(oneTap = OneTap.NoWifi))
        compose.onNodeWithText("then turn on “Wireless debugging”", substring = true).assertExists()
        compose.onNodeWithText("by itself", substring = true).assertDoesNotExist()
    }

    @Test fun `phones that can set up one-tap are offered it`() {
        show(HomeState())
        tap("Set up one-tap")
        assertEquals(1, setups)
    }

    @Test fun `before Android 12, only switching by hand is offered`() {
        show(HomeState(canSetUpOneTap = false))
        compose.onNodeWithText("Set up one-tap").assertDoesNotExist()
        compose.onNodeWithText("Set 5G only").assertExists()
    }

    @Test fun `with the server the chosen side does nothing`() {
        show(HomeState(route = Route.OneTap, held = false))
        tap("Automatic")
        assertEquals(emptyList<HomeAction>(), sent)
    }

    @Test fun `during a check 5G only does nothing`() {
        show(HomeState(route = Route.OneTap, checking = true))
        tap("5G only")
        assertEquals(emptyList<HomeAction>(), sent)
    }

    @Test fun `setting up one-tap comes before doing it by hand`() {
        show(HomeState(needsPhonePermission = true))
        val setUp = compose.onNodeWithText("Set up one-tap").fetchSemanticsNode().positionInRoot.y
        assertEquals(true, setUp < compose.onNodeWithText("Set 5G only").fetchSemanticsNode().positionInRoot.y)
    }

    private companion object { val SWITCH = listOf("Automatic", "5G only", "Back to Automatic", "Set 5G only") }
}
