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
import fx.stay5g.designsystem.StayTheme
import fx.stay5g.network.HelperState
import fx.stay5g.network.ShizukuState
import fx.stay5g.network.adb.Pairing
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
    private var gives = true
    private var closed = false

    private fun show(first: SetupState) {
        state = first
        compose.setContent { StayTheme { SetupScreen(state, { done += it }, { gives }, { closed = true }) } }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun `it says why it needs the permission, and is done once it has it`() {
        show(SetupState(needsPhone = true))
        assertFalse(shows("With a computer"))
        tap("Allow")
        assertEquals(listOf(SetupAction.AllowPhone), done)
        state = state.copy(needsPhone = false)
        assertTrue(shows("so nothing stays on"))
        state = state.copy(helper = HelperState.OnDemand)
        assertTrue(shows("One-tap is ready"))
        assertFalse(shows("Give one permission"))
        tap("Done")
        assertTrue(closed)
    }

    @Test fun `only the chosen way shows how`() {
        show(SetupState())
        assertFalse(shows("adb shell"))
        tap("With a computer")
        assertTrue(shows("adb shell pm grant --user 0 fx.stay5g android.permission.WRITE_SECURE_SETTINGS"))
        assertFalse(shows("Install Shizuku"))
        tap("With Shizuku")
        assertFalse(shows("adb shell"))
        assertTrue(shows("Install Shizuku"))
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

    @Test fun `saying no to notifications leaves the other ways`() {
        show(SetupState(canPair = true, canNotify = false))
        assertTrue(shows("choose another way"))
        tap("With a computer")
        assertTrue(shows("adb shell"))
    }

    @Test fun `phones too old for pairing aren't offered it`() {
        show(SetupState(canPair = false))
        assertFalse(shows("On this phone"))
    }

    @Test fun `with a computer, the command can be sent to it`() {
        show(SetupState())
        tap("With a computer")
        tap("Share the command")
        val chooser = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        val shared = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)?.getStringExtra(Intent.EXTRA_TEXT)
        assertEquals("adb shell pm grant --user 0 fx.stay5g android.permission.WRITE_SECURE_SETTINGS", shared)
    }

    @Test fun `a person who already has Shizuku starts there`() {
        show(SetupState(shizuku = ShizukuState.NotRunning))
        assertTrue(shows("Start Shizuku"))
        state = state.copy(shizuku = ShizukuState.NotAllowed)
        tap("Allow")
        assertEquals(listOf(SetupAction.AllowShizuku), done)
    }

    @Test fun `Shizuku alone is enough, and can give the permission too`() {
        show(SetupState(shizuku = ShizukuState.Ready))
        assertTrue(shows("One-tap is ready"))
        gives = false
        tap("Give the permission")
        assertTrue(shows("didn’t allow this"))
        gives = true
        tap("Give the permission")
        assertFalse(shows("didn’t allow this"))
    }

    @Test fun `phones too old for Shizuku aren't offered it`() {
        show(SetupState(shizuku = ShizukuState.Unsupported))
        assertFalse(shows("Shizuku"))
        state = state.copy(helper = HelperState.OnDemand)
        assertFalse(shows("Shizuku"))
    }

    @Test fun `without the permission it warns about bank apps first`() {
        show(SetupState())
        assertTrue(shows("Some bank apps won’t open"))
        tap("Without the permission")
        tap("Open the switch")
        assertEquals(listOf(SetupAction.OpenSwitch), done)
        state = state.copy(helper = HelperState.On)
        assertTrue(shows("One-tap is ready"))
        assertTrue("still offered, for the bank apps", shows("Give one permission"))
    }

    @Test fun `coming back with the switch still off explains how to unblock it`() {
        show(SetupState())
        tap("Without the permission")
        assertFalse(shows("restricted"))
        tap("Open the switch")
        assertTrue(shows("Allow restricted settings"))
        assertTrue(shows("App info"))
        state = state.copy(showsIcon = true)
        assertFalse(shows("Allow restricted settings"))
        state = state.copy(showsIcon = false, helper = HelperState.On)
        assertFalse(shows("Allow restricted settings"))
    }

    @Test fun `a stuck helper has to be turned off and on again`() {
        show(SetupState(helper = HelperState.Stuck))
        assertTrue(shows("off, then on again"))
        assertFalse(shows("One-tap is ready"))
        tap("Open the switch")
        assertEquals(listOf(SetupAction.OpenSwitch), done)
    }

    @Test fun `the floating icon can be taken away`() {
        show(SetupState(helper = HelperState.On, showsIcon = true))
        assertTrue(shows("floating icon"))
        tap("Remove the icon")
        assertEquals(listOf(SetupAction.OpenSwitch), done)
        state = state.copy(showsIcon = false)
        assertFalse(shows("floating icon"))
    }

    @Test fun `once it has the permission, developer options can go off`() {
        show(SetupState(helper = HelperState.On))
        assertFalse(shows("Turn them off"))
        state = state.copy(helper = HelperState.OnDemand)
        assertFalse(shows("Shizuku stops"))
        state = state.copy(shizuku = ShizukuState.Ready)
        assertTrue("before the tap", shows("Shizuku stops"))
        tap("Turn them off")
        assertEquals(listOf(SetupAction.TurnDebuggingOff), done)
        assertTrue(shows("They’re off"))
    }
}
