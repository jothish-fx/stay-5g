package fx.stay5g.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Rows that belong together. The group is round, the rows in it hardly are. */
@Composable
fun RowGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(2.dp), content = content)

/** Does something when tapped. Without [onClick] it only says something. */
@Composable
fun ActionRow(@DrawableRes icon: Int, title: String, summary: String?, onClick: (() -> Unit)?) = RowSurface {
    Header(icon, title, summary, if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)) {
        // It leads somewhere else, so it points to the side, where the others open downwards.
        val aside = if (LocalLayoutDirection.current == LayoutDirection.Ltr) -90f else 90f
        if (onClick != null) Icon(painterResource(R.drawable.ic_expand), contentDescription = null, Modifier.rotate(aside))
    }
}

@Composable
fun SwitchRow(@DrawableRes icon: Int, title: String, summary: String, on: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) = RowSurface {
    Header(icon, title, summary, Modifier.toggleable(on, enabled, Role.Switch, onValueChange = onChange)) {
        Switch(on, onCheckedChange = null, enabled = enabled)
    }
}

/** Opens in place to show [content]. For what most people never need, so never put a risk in there. */
@Composable
fun OpeningRow(
    @DrawableRes icon: Int,
    title: String,
    summary: String? = null,
    startsOpen: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) = RowSurface {
    var open by rememberSaveable { mutableStateOf(startsOpen) }
    val words = stringResource(if (open) R.string.row_open else R.string.row_closed)
    val turned by animateFloatAsState(if (open) 180f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "arrow")
    Header(icon, title, summary, Modifier.clickable(role = Role.Button) { open = !open }.semantics { stateDescription = words }) {
        Icon(painterResource(R.drawable.ic_expand), contentDescription = null, Modifier.graphicsLayer { rotationZ = turned })
    }
    AnimatedVisibility(open) {
        Column(
            Modifier.fillMaxWidth().padding(start = Space.medium, end = Space.medium, bottom = Space.medium),
            Arrangement.spacedBy(Space.medium),
            content = content,
        )
    }
}

@Composable
private fun RowSurface(content: @Composable ColumnScope.() -> Unit) =
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(4.dp), MaterialTheme.colorScheme.surfaceContainer) { Column(content = content) }

@Composable
private fun Header(@DrawableRes icon: Int, title: String, summary: String?, modifier: Modifier, end: @Composable () -> Unit = {}) = Row(
    modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = Space.medium, vertical = 12.dp),
    Arrangement.spacedBy(Space.medium),
    Alignment.CenterVertically,
) {
    Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
        if (summary != null) Text(summary, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
    end()
}

@PreviewLightDark
@Composable
private fun RowsPreview() = StayTheme {
    RowGroup {
        ActionRow(R.drawable.ic_bolt, "One-tap", "Ready") {}
        SwitchRow(R.drawable.ic_call, "Calls over 5G (VoNR)", "On.", on = true, enabled = true) {}
        OpeningRow(R.drawable.ic_lock, "Privacy", "No ads, accounts or tracking", startsOpen = true) { Text("Nothing it reads leaves your phone.") }
    }
}
