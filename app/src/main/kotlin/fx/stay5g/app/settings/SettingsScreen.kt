package fx.stay5g.app.settings

import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import fx.stay5g.app.Page
import fx.stay5g.app.R
import fx.stay5g.app.canOfferTile
import fx.stay5g.app.home.HomeAction
import fx.stay5g.app.home.HomeState
import fx.stay5g.app.home.Notice
import fx.stay5g.app.home.OneTap
import fx.stay5g.app.home.iconFor
import fx.stay5g.app.home.textFor
import fx.stay5g.app.offerTile
import fx.stay5g.designsystem.ActionRow
import fx.stay5g.designsystem.MessageCard
import fx.stay5g.designsystem.OpeningRow
import fx.stay5g.designsystem.RowGroup
import fx.stay5g.designsystem.Space
import fx.stay5g.designsystem.StayTheme
import fx.stay5g.designsystem.SwitchRow
import fx.stay5g.designsystem.R as DesignR

enum class Licence(val title: Int, @param:RawRes val text: Int) {
    Gpl(R.string.gpl, R.raw.gpl),
    Apache(R.string.apache, R.raw.apache),
    Mit(R.string.mit, R.raw.mit),
}

@Composable
fun SettingsScreen(
    state: HomeState,
    onAction: (HomeAction) -> Unit,
    onReport: (version: String) -> Unit,
    onLicence: (Licence) -> Unit,
    onSetup: () -> Unit,
    onBack: () -> Unit,
) = Page(stringResource(R.string.settings), onBack) {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    // A tile that only opens the app is no use.
    val offersTile = canOfferTile && state.oneTap == OneTap.Ready
    if (state.canSetUpOneTap || state.callsOver5g != null) {
        RowGroup {
            if (state.canSetUpOneTap) ActionRow(DesignR.drawable.ic_bolt, stringResource(R.string.one_tap), stringResource(state.oneTap.words), onSetup)
            if (offersTile) {
                ActionRow(DesignR.drawable.ic_tile_on, stringResource(R.string.tile_title), stringResource(R.string.tile_text), context::offerTile)
            }
            state.callsOver5g?.let { on ->
                SwitchRow(
                    DesignR.drawable.ic_call,
                    stringResource(R.string.calls_over_5g),
                    stringResource(if (on) R.string.calls_over_5g_on else R.string.calls_over_5g_off),
                    on,
                    enabled = !state.checking,
                ) { onAction(HomeAction.CallsOver5g(it)) }
            }
        }
    }
    // How the switch above ended. Everything else is said on Home.
    state.notice?.takeIf { it in aboutCalls }?.let { notice ->
        MessageCard(iconFor(notice), stringResource(textFor(notice)), container = MaterialTheme.colorScheme.surfaceContainerHigh) {
            TextButton({ onAction(HomeAction.DismissNotice) }) { Text(stringResource(R.string.ok)) }
        }
    }
    RowGroup {
        OpeningRow(DesignR.drawable.ic_share, stringResource(R.string.report), stringResource(R.string.report_short)) {
            Body(R.string.report_text)
            FilledTonalButton({ onReport(version) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.report_share)) }
        }
        OpeningRow(DesignR.drawable.ic_lock, stringResource(R.string.privacy), stringResource(R.string.privacy_short)) { Body(R.string.privacy_text) }
        OpeningRow(DesignR.drawable.ic_code, stringResource(R.string.open_source), stringResource(R.string.open_source_short)) {
            Body(R.string.open_source_text)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                Licence.entries.forEach { licence ->
                    FilledTonalButton({ onLicence(licence) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(licence.title)) }
                }
            }
        }
        ActionRow(DesignR.drawable.ic_info, stringResource(R.string.version), version, onClick = null)
    }
}

private val aboutCalls = listOf(Notice.CallsUnchanged, Notice.InCall, Notice.NeedsSetup)

@get:StringRes
private val OneTap.words
    get() = when (this) {
        OneTap.Ready -> R.string.one_tap_state_ready
        OneTap.ReArming -> R.string.one_tap_state_starting
        OneTap.DebuggingOff -> R.string.one_tap_state_debugging
        OneTap.NoWifi -> R.string.one_tap_state_wifi
        OneTap.NeedsSetup -> R.string.one_tap_state_setup
    }

@Composable
private fun Body(@StringRes text: Int) = Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)

@Composable
fun LicenceScreen(licence: Licence, onBack: () -> Unit) = Page(stringResource(licence.title), onBack) {
    val resources = LocalResources.current
    // Split up, because one text this long is slow to lay out and hard to move through with TalkBack.
    val paragraphs = remember(licence) {
        resources.openRawResource(licence.text).bufferedReader().use { it.readText() }.trim().split("\n\n")
    }
    paragraphs.forEach { paragraph ->
        Text(
            paragraph.lines().joinToString(" ") { it.trim() }.trim(),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@PreviewLightDark
@Composable
private fun SettingsPreview() = StayTheme { SettingsScreen(HomeState(oneTap = OneTap.Ready, callsOver5g = true), {}, {}, {}, {}, {}) }
