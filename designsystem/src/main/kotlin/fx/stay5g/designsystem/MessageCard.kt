package fx.stay5g.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark

/** Something to know or to do. Never about calls that may fail: that is a [CautionNote]. */
@Composable
fun MessageCard(
    @DrawableRes icon: Int,
    text: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    container: Color = MaterialTheme.colorScheme.surface,
    buttons: (@Composable FlowRowScope.() -> Unit)? = null,
) = Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = container, contentColor = MaterialTheme.colorScheme.onSurface) {
    Column(Modifier.padding(start = Space.medium, top = Space.medium, end = Space.small, bottom = if (buttons == null) Space.medium else Space.small)) {
        Row(
            Modifier.padding(end = Space.small).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            Arrangement.spacedBy(Space.medium),
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column {
                if (title != null) Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
                Text(text, style = if (title == null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium)
            }
        }
        if (buttons != null) FlowRow(Modifier.align(Alignment.End).padding(top = Space.small), content = buttons)
    }
}

@PreviewLightDark
@Composable
private fun MessageCardPreview() = StayTheme {
    MessageCard(R.drawable.ic_info, "Your phone cannot switch during a call.") { TextButton({}) { Text("OK") } }
}
