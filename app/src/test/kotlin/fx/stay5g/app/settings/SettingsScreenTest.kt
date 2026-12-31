package fx.stay5g.app.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import fx.stay5g.app.R
import fx.stay5g.app.home.HomeAction
import fx.stay5g.app.home.HomeState
import fx.stay5g.app.home.Notice
import fx.stay5g.app.home.OneTap
import fx.stay5g.app.home.Route
import fx.stay5g.designsystem.StayTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class SettingsScreenTest {
    @get:Rule val compose = createComposeRule()
    private var state by mutableStateOf(HomeState())
    private val sent = mutableListOf<HomeAction>()
    private var setups = 0
    private var reports = 0
    private val licences = mutableListOf<Licence>()

    private fun show(first: HomeState) {
        state = first
        compose.setContent { StayTheme { SettingsScreen(state, { sent += it }, { reports++ }, { licences += it }, { setups++ }, {}) } }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    @Test fun `one-tap says how it is, and opens setup`() {
        show(HomeState())
        mapOf(
            OneTap.Ready to "Ready",
            OneTap.ReArming to "Starting again",
            OneTap.DebuggingOff to "Needs Wireless debugging",
            OneTap.NoWifi to "Waiting for Wi-Fi",
            OneTap.NeedsSetup to "Not set up",
        ).forEach { (oneTap, words) ->
            state = state.copy(oneTap = oneTap)
            compose.onNodeWithText(words).assertExists()
        }
        tap("One-tap")
        assertEquals(1, setups)
    }

    @Test fun `one-tap is only there where it can work`() {
        show(HomeState(canSetUpOneTap = false))
        compose.onNodeWithText("One-tap").assertDoesNotExist()
    }

    @Test @Config(sdk = [33]) fun `the tile is only offered once one-tap is ready`() {
        show(HomeState(oneTap = OneTap.NeedsSetup))
        compose.onNodeWithText("Quick Settings tile").assertDoesNotExist()
        state = state.copy(oneTap = OneTap.Ready)
        compose.onNodeWithText("Quick Settings tile").assertExists()
    }

    @Test @Config(sdk = [32]) fun `Android 12 can't offer the tile`() {
        show(HomeState(oneTap = OneTap.Ready))
        compose.onNodeWithText("Quick Settings tile").assertDoesNotExist()
    }

    @Test fun `calls over 5G says whether it's on and switches`() {
        show(HomeState(route = Route.OneTap, held = true, callsOver5g = false))
        compose.onNodeWithText("Calls over 5G (VoNR)").assertIsOff()
        compose.onNodeWithText("Off. On 5G only, calls may fail, including emergency calls.").assertExists()
        tap("Calls over 5G (VoNR)")
        state = state.copy(callsOver5g = true)
        compose.onNodeWithText("Calls over 5G (VoNR)").assertIsOn()
        compose.onNodeWithText("On. Works only", substring = true).assertExists()
        tap("Calls over 5G (VoNR)")
        assertEquals(listOf<HomeAction>(HomeAction.CallsOver5g(true), HomeAction.CallsOver5g(false)), sent)
    }

    @Test fun `calls over 5G is hidden when it can't be read, and waits for a check`() {
        show(HomeState(route = Route.OneTap, held = false))
        compose.onNodeWithText("Calls over 5G (VoNR)").assertDoesNotExist()
        state = state.copy(callsOver5g = true, checking = true)
        compose.onNodeWithText("Calls over 5G (VoNR)").assertIsNotEnabled()
    }

    @Test fun `it says when the phone doesn't take the change, but nothing about switching`() {
        show(HomeState(route = Route.OneTap, held = false, callsOver5g = false, notice = Notice.CallsUnchanged))
        compose.onNodeWithText("did not accept that for calls over 5G", substring = true).assertExists()
        tap("OK")
        assertEquals(listOf<HomeAction>(HomeAction.DismissNotice), sent)
        state = state.copy(notice = Notice.Refused)
        compose.onNodeWithText("OK").assertDoesNotExist()
    }

    @Test fun `privacy keeps every fact`() {
        show(HomeState())
        tap("Privacy")
        compose.onNodeWithText(RuntimeEnvironment.getApplication().getString(R.string.privacy_text)).assertExists()
    }

    @Test fun `the report says what it holds before it is shared`() {
        show(HomeState())
        tap("Report your phone")
        compose.onNodeWithText("never your number or SIM names", substring = true).assertExists()
        tap("Share report")
        assertEquals(1, reports)
    }

    @Test fun `every licence can be read`() {
        show(HomeState())
        tap("Open source")
        listOf("GNU GPL v3", "Apache License 2.0", "MIT License").forEach(::tap)
        assertEquals(Licence.entries, licences)
    }
}
