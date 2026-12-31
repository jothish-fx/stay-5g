package fx.stay5g.app.about

import androidx.annotation.RawRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import fx.stay5g.app.Page
import fx.stay5g.app.R
import fx.stay5g.app.canOfferTile
import fx.stay5g.app.offerTile
import fx.stay5g.designsystem.Space
import fx.stay5g.designsystem.StayTheme

enum class Licence(val title: Int, @RawRes val text: Int) {
    Gpl(R.string.gpl, R.raw.gpl),
    Apache(R.string.apache, R.raw.apache),
    Mit(R.string.mit, R.raw.mit),
}

/** [onSetup] is null where one-tap can't work. */
@Composable
fun AboutScreen(onReport: (version: String) -> Unit, onLicence: (Licence) -> Unit, onSetup: (() -> Unit)?, onBack: () -> Unit) = Page(stringResource(R.string.about), onBack) {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    Text(stringResource(R.string.version, version), style = MaterialTheme.typography.titleMedium)
    if (onSetup != null) FilledTonalButton(onSetup, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.setup_title)) }
    if (canOfferTile) {
        Section(R.string.tile_title, R.string.tile_text)
        FilledTonalButton(context::offerTile, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.tile_add)) }
    }
    Section(R.string.privacy, R.string.privacy_text)
    Section(R.string.report, R.string.report_text)
    FilledTonalButton({ onReport(version) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.report_share)) }
    Section(R.string.open_source, R.string.open_source_text)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        Licence.entries.forEach { licence ->
            FilledTonalButton({ onLicence(licence) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(licence.title)) }
        }
    }
}

@Composable
private fun Section(title: Int, text: Int) = Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
    Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLargeEmphasized)
    Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
}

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
private fun AboutPreview() = StayTheme { AboutScreen({}, {}, {}, {}) }
