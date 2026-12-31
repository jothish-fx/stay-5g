package fx.stay5g.app.setup

import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import fx.stay5g.app.home.OneTap
import fx.stay5g.designsystem.StayTheme
import fx.stay5g.network.adb.Pairing
import fx.stay5g.network.selfhost.ServerState
import fx.stay5g.network.selfhost.adbServerCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class SetupScreenTest {
    @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = object : MotionDurationScale { override val scaleFactor = 0f }))
    private var state by mutableStateOf(SetupState())
    private val done = mutableListOf<SetupAction>()
    private var closed = false

    private fun show(first: SetupState) {
        state = first
        compose.setContent { StayTheme { SetupScreen(state, { done += it }, { closed = true }) } }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
    private fun top(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y
    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun `it says why it needs the permission, and is done once it has it`() {
        show(SetupState(needsPhone = true))
        assertTrue(shows("Stay 5G never makes any"))
        assertFalse(shows("with a computer instead"))
        tap("Allow")
        assertEquals(listOf(SetupAction.AllowPhone), done)
        state = state.copy(needsPhone = false)
        assertTrue(shows("with a computer instead"))
        state = state.copy(server = ServerState.Ready)
        assertTrue(shows("One-tap is ready"))
        tap("Done")
        assertTrue(closed)
    }

    @Test fun `only the open step shows its text`() {
        show(SetupState(needsPhone = true, canPair = true, canNotify = false, hasDeveloperOptions = false, usbDebugging = false, onWifi = false))
        val texts = listOf("see your SIM", "type a code into a notification", "seven times", "Mobile data is not enough", "Before you pair")
        fun onlyShows(text: String) = assertEquals(listOf(text), texts.filter(::shows))
        onlyShows("see your SIM")
        assertTrue("the others are there by name", listOf("Allow notifications", "Turn on Developer options", "Connect to Wi-Fi", "Pair with this phone").all(::shows))
        state = state.copy(needsPhone = false)
        onlyShows("type a code into a notification")
        state = state.copy(canNotify = true)
        onlyShows("seven times")
        state = state.copy(hasDeveloperOptions = true, usbDebugging = true)
        onlyShows("Mobile data is not enough")
        state = state.copy(onWifi = true)
        onlyShows("Before you pair")
    }

    @Test fun `each step has its button`() {
        show(SetupState(canPair = true, canNotify = false, hasDeveloperOptions = false, onWifi = false))
        tap("Allow")
        state = state.copy(canNotify = true)
        tap("About phone")
        state = state.copy(hasDeveloperOptions = true)
        tap("Open Wi-Fi settings")
        state = state.copy(onWifi = true)
        tap("Open Wireless debugging")
        assertEquals(listOf(SetupAction.AllowNotifications, SetupAction.OpenAboutPhone, SetupAction.OpenWifi, SetupAction.OpenWirelessDebugging), done)
    }

    @Test fun `a phone that hides whether developer options are on doesn't block the way`() {
        show(SetupState(canPair = true, hasDeveloperOptions = false))
        tap("They are on")
        assertTrue(shows("Open Wireless debugging"))
    }

    @Test fun `without Wi-Fi the step before pairing opens again`() {
        show(SetupState(canPair = true))
        assertTrue(shows("Before you pair"))
        state = state.copy(onWifi = false)
        assertFalse(shows("Before you pair"))
        assertTrue(shows("Open Wi-Fi settings"))
    }

    @Test fun `what pairing changes is said above its button`() {
        show(SetupState(canPair = true))
        listOf("keeps a key", "Disable adb authorization timeout", "stay allowed too", "To undo this").forEach { assertTrue(it, shows(it)) }
        assertTrue(top("Before you pair") < top("Open Wireless debugging"))
    }

    @Test fun `that a restart stops it is said without opening anything`() {
        show(SetupState(canPair = true))
        assertTrue(shows("A restart or a USB mode change"))
        assertFalse(shows("run the command again each time"))
        tap("If one-tap stops")
        listOf("starts by itself on Wi-Fi", "Before Android 17, a restart can turn that off", "open Stay 5G on Wi-Fi", "run the command again each time")
            .forEach { assertTrue(it, shows(it)) }
    }

    @Test fun `it says what went wrong with the code, and where to look`() {
        show(SetupState(canPair = true, pairing = Pairing.WrongCode))
        assertTrue(shows("That code did not work"))
        state = state.copy(pairing = Pairing.Refused)
        assertTrue(shows("Your phone did not allow this"))
        tap("If it does not work")
        listOf("not its switch", "On Xiaomi phones", "On Oppo and OnePlus phones").forEach { assertTrue(it, shows(it)) }
        state = state.copy(pairing = Pairing.Failed)
        assertFalse("it is open already", shows("Open Stay 5G and"))
        state = state.copy(pairing = null)
        assertFalse(shows("did not"))
    }

    @Test fun `it says why pairing is needed`() {
        show(SetupState(canPair = true))
        tap("Why does it need this?")
        assertTrue(shows("removes the key 1 week after pairing"))
    }

    @Test fun `the computer way opens by itself where pairing can't work`() {
        show(SetupState(canPair = false))
        assertFalse(shows("Pair with this phone"))
        assertTrue(shows("ServerMain"))
    }

    @Test fun `with a computer, the command can be sent to it`() {
        show(SetupState(canPair = true))
        assertFalse(shows("ServerMain"))
        tap("Set up with a computer instead")
        tap("Share the command")
        val chooser = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        val shared = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)?.getStringExtra(Intent.EXTRA_TEXT)
        assertEquals(adbServerCommand("fx.stay5g"), shared)
    }

    @Test fun `while it starts again, it asks for no code`() {
        show(SetupState(canPair = true, oneTap = OneTap.ReArming))
        assertTrue(shows("starting again"))
        assertFalse(shows("Pair device with pairing code"))
        assertFalse(shows("with a computer instead"))
    }

    @Test fun `with wireless debugging off, it opens that page without asking for a code`() {
        show(SetupState(canPair = true, oneTap = OneTap.DebuggingOff))
        assertTrue(shows("needs Wireless debugging"))
        assertFalse(shows("Pair device with pairing code"))
        tap("Open Wireless debugging")
        assertEquals(listOf(SetupAction.OpenDebuggingSettings), done)
    }

    /** Android 17 can say they are off when they are on. */
    @Test fun `with a kept key, it goes straight to wireless debugging`() {
        show(SetupState(canPair = true, hasDeveloperOptions = false, oneTap = OneTap.DebuggingOff))
        assertFalse(shows("seven times"))
        tap("Open Wireless debugging")
        assertEquals(listOf(SetupAction.OpenDebuggingSettings), done)
    }

    @Test fun `without Wi-Fi, it only says it is waiting`() {
        show(SetupState(canPair = true, hasDeveloperOptions = false, oneTap = OneTap.NoWifi))
        assertTrue(shows("waiting for Wi-Fi"))
        assertFalse(shows("seven times"))
        assertFalse(shows("Open Wireless debugging"))
        assertFalse(shows("Pair device with pairing code"))
        assertFalse(shows("with a computer instead"))
    }

    @Config(sdk = [36])
    @Test fun `before Android 17, USB debugging is a step`() {
        show(SetupState(canPair = true, usbDebugging = false))
        assertTrue(shows("stops one-tap when you leave Wi-Fi"))
        assertTrue(shows("Some bank apps do not open"))
        tap("Open Developer options")
        assertEquals(listOf(SetupAction.OpenDeveloperOptions), done)
        state = state.copy(usbDebugging = true)
        tap("Open Wireless debugging")
        assertEquals(SetupAction.OpenWirelessDebugging, done.last())
    }

    @Config(sdk = [37])
    @Test fun `from Android 17, it isn't`() {
        show(SetupState(canPair = true, usbDebugging = false))
        assertFalse(shows("Turn on USB debugging"))
        assertTrue(shows("Open Wireless debugging"))
    }

    @Config(sdk = [36])
    @Test fun `before Android 17, a kept key asks for USB debugging too`() {
        show(SetupState(canPair = true, oneTap = OneTap.DebuggingOff))
        assertTrue(shows("Turn on USB debugging"))
        tap("Open Developer options")
        assertEquals(listOf(SetupAction.OpenDeveloperOptions), done)
    }

    @Config(sdk = [37])
    @Test fun `from Android 17, a kept key doesn't`() {
        show(SetupState(canPair = true, oneTap = OneTap.DebuggingOff))
        assertFalse(shows("Turn on USB debugging"))
        assertFalse(shows("Open Developer options"))
    }

    @Config(sdk = [36])
    @Test fun `before Android 17, without Wi-Fi, it doesn't promise to start by itself`() {
        show(SetupState(canPair = true, oneTap = OneTap.NoWifi))
        assertTrue(shows("then turn on “Wireless debugging”"))
        assertFalse(shows("by itself"))
    }

    @Test fun `without a kept key, or with one that no longer works, it is the full setup`() {
        show(SetupState(canPair = true, oneTap = OneTap.NeedsSetup))
        assertTrue(shows("Pair device with pairing code"))
        assertTrue(shows("with a computer instead"))
        assertFalse(shows("starting again"))
    }

    @Test fun `ready says the call risk and what turning options off costs`() {
        show(SetupState(server = ServerState.Ready))
        assertTrue(shows("One-tap is ready"))
        assertTrue(shows("calls may not work, including emergency calls"))
        assertTrue(shows("some bank apps do not open while they or USB debugging are on"))
        assertTrue(shows("one-tap stops at once"))
        assertTrue("a computer leaves no key to come back with", shows("run the command on your computer again"))
        // The heading says the same.
        compose.onNode(hasText("Turn off Developer options") and hasClickAction()).performScrollTo().performClick()
        assertEquals(listOf(SetupAction.TurnDebuggingOff), done)
        assertTrue(shows("Developer options are off."))
    }

    @Test fun `ready without phone access still asks for it`() {
        show(SetupState(server = ServerState.Ready, needsPhone = true))
        tap("Allow")
        assertEquals(listOf(SetupAction.AllowPhone), done)
    }
}
