package fx.stay5g.app.setup

import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.ComposeUiTestConfig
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
    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun `it says why it needs the permission, and is done once it has it`() {
        show(SetupState(needsPhone = true))
        assertFalse(shows("With a computer"))
        tap("Allow")
        assertEquals(listOf(SetupAction.AllowPhone), done)
        state = state.copy(needsPhone = false)
        assertTrue(shows("With a computer"))
        state = state.copy(server = ServerState.Ready)
        assertTrue(shows("One-tap is ready"))
        tap("Done")
        assertTrue(closed)
    }

    @Test fun `only the chosen way shows how`() {
        show(SetupState(canPair = true))
        assertFalse(shows("ServerMain"))
        tap("With a computer")
        assertTrue(shows("ServerMain"))
        tap("On this phone")
        assertFalse(shows("ServerMain"))
        assertTrue(shows("Open Wireless debugging"))
    }

    @Test fun `on this phone, it takes one thing after the other`() {
        show(SetupState(canPair = true, canNotify = false, hasDeveloperOptions = false))
        assertTrue("says why", shows("only while its own page is open"))
        tap("Allow notifications")
        assertEquals(listOf(SetupAction.AllowNotifications), done)
        state = state.copy(canNotify = true)
        assertTrue(shows("seven times"))
        tap("About phone")
        assertEquals(SetupAction.OpenAboutPhone, done.last())
        state = state.copy(hasDeveloperOptions = true)
        assertFalse(shows("seven times"))
        tap("Open Wireless debugging")
        assertEquals(SetupAction.OpenWirelessDebugging, done.last())
    }

    @Test fun `a phone that hides whether developer options are on doesn't block the way`() {
        show(SetupState(canPair = true, hasDeveloperOptions = false))
        tap("They’re on")
        assertTrue(shows("Open Wireless debugging"))
    }

    @Test fun `it says what went wrong with the code`() {
        show(SetupState(canPair = true, pairing = Pairing.WrongCode))
        assertTrue(shows("That code didn’t work"))
        state = state.copy(pairing = Pairing.Refused)
        assertTrue(shows("Your phone didn’t allow this"))
        state = state.copy(pairing = null)
        assertFalse(shows("didn’t"))
    }

    @Test fun `phones too old for pairing get only the computer way`() {
        show(SetupState(canPair = false))
        assertFalse(shows("About two minutes"))
        assertTrue(shows("With a computer"))
    }

    @Test fun `with a computer, the command can be sent to it`() {
        show(SetupState())
        tap("With a computer")
        tap("Share the command")
        val chooser = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        val shared = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)?.getStringExtra(Intent.EXTRA_TEXT)
        assertEquals(adbServerCommand("fx.stay5g"), shared)
    }

    @Test fun `while it re-arms itself, it asks for no code`() {
        show(SetupState(canPair = true, oneTap = OneTap.ReArming))
        assertTrue(shows("re-arming itself"))
        assertFalse(shows("Pair device with pairing code"))
        assertFalse(shows("With a computer"))
    }

    @Test fun `with wireless debugging off, it opens that page without asking for a code`() {
        show(SetupState(canPair = true, oneTap = OneTap.DebuggingOff))
        assertTrue(shows("can’t reach Wireless debugging"))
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
        assertFalse(shows("With a computer"))
    }

    @Config(sdk = [36])
    @Test fun `before Android 17, it asks for USB debugging first`() {
        show(SetupState(canPair = true))
        assertTrue(shows("2. Turn on “USB debugging” in Developer options too"))
        assertTrue(shows("3. Tap the button below"))
        tap("Open Developer options")
        assertEquals(listOf(SetupAction.OpenDeveloperOptions), done)
        tap("Open Wireless debugging")
        assertEquals(SetupAction.OpenWirelessDebugging, done.last())
    }

    @Config(sdk = [37])
    @Test fun `from Android 17, it doesn't`() {
        show(SetupState(canPair = true))
        assertTrue(shows("2. Tap the button below"))
        assertFalse(shows("too. Without it"))
        assertFalse(shows("Open Developer options"))
    }

    @Config(sdk = [36])
    @Test fun `before Android 17, a kept key asks for USB debugging too`() {
        show(SetupState(canPair = true, oneTap = OneTap.DebuggingOff))
        assertTrue(shows("Turn on “USB debugging” in Developer options too"))
        tap("Open Developer options")
        assertEquals(listOf(SetupAction.OpenDeveloperOptions), done)
    }

    @Config(sdk = [37])
    @Test fun `from Android 17, a kept key doesn't`() {
        show(SetupState(canPair = true, oneTap = OneTap.DebuggingOff))
        assertFalse(shows("USB debugging"))
        assertFalse(shows("Open Developer options"))
    }

    @Config(sdk = [36])
    @Test fun `before Android 17, without Wi-Fi, it doesn't promise to start by itself`() {
        show(SetupState(canPair = true, oneTap = OneTap.NoWifi))
        assertTrue(shows("then switch Wireless debugging on"))
        assertFalse(shows("by itself"))
    }

    @Test fun `without a kept key, or with one that no longer works, it is the full setup`() {
        show(SetupState(canPair = true, oneTap = OneTap.NeedsSetup))
        assertTrue(shows("Pair device with pairing code"))
        assertTrue(shows("With a computer"))
        assertFalse(shows("re-arming"))
    }

    @Test fun `once it is ready, developer options can go off`() {
        show(SetupState(server = ServerState.Ready))
        assertTrue(shows("One-tap is ready"))
        assertTrue(shows("Turn Developer options off"))
        assertTrue("a computer leaves no key to come back with", shows("run the command on your computer again"))
        tap("Turn them off")
        assertEquals(listOf(SetupAction.TurnDebuggingOff), done)
        assertTrue(shows("They’re off"))
    }
}
