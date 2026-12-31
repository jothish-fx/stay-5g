package fx.stay5g.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp

/** Amber, and only for "calls may not work". [text] names the harm, [more] what to do about it. */
@Composable
fun CautionNote(text: String, modifier: Modifier = Modifier, more: String? = null, action: String? = null, onAction: () -> Unit = {}) = Surface(
    modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.caution.container,
    contentColor = MaterialTheme.caution.content,
) {
    // Large words need the whole width.
    val large = LocalDensity.current.fontScale > 1.3f
    val button = @Composable {
        if (action != null) {
            TextButton(
                onAction,
                colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current),
                // Below the words, it starts where they start.
                contentPadding = if (large) PaddingValues(end = Space.medium) else ButtonDefaults.TextButtonContentPadding,
            ) { Text(action) }
        }
    }
    Row(Modifier.padding(horizontal = Space.medium, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_warning), contentDescription = null)
        Column(Modifier.weight(1f)) {
            Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleSmallEmphasized)
            if (more != null) Text(more, style = MaterialTheme.typography.bodyMedium)
            if (large) button()
        }
        if (!large) button()
    }
}

@PreviewLightDark
@Composable
private fun CautionNotePreview() = StayTheme {
    CautionNote("Calls may not work, including emergency calls.", more = "If a call fails, choose Automatic and call again.")
}
