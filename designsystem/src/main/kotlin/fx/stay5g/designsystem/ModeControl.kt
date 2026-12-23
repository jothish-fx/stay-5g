package fx.stay5g.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.RowScope

enum class ModeChoice { Automatic, FiveGOnly }

/** Two connected buttons. With [selected] null, neither looks chosen, for when the phone's mode can't be read. */
@Composable
fun ModeControl(
    selected: ModeChoice?,
    automatic: String,
    fiveGOnly: String,
    onSelect: (ModeChoice) -> Unit,
    modifier: Modifier = Modifier,
) = Row(
    // Both sides grow together when large text makes one of them wrap.
    modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
    Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
) {
    Side(automatic, selected == ModeChoice.Automatic, selected != null, ButtonGroupDefaults.connectedLeadingButtonShapes()) {
        onSelect(ModeChoice.Automatic)
    }
    Side(fiveGOnly, selected == ModeChoice.FiveGOnly, selected != null, ButtonGroupDefaults.connectedTrailingButtonShapes()) {
        onSelect(ModeChoice.FiveGOnly)
    }
}

@Composable
private fun RowScope.Side(text: String, on: Boolean, isChoice: Boolean, shapes: ToggleButtonShapes, onClick: () -> Unit) {
    // Large text needs both sides equal, or the narrow one splits its word.
    val wide = if (LocalDensity.current.fontScale > 1.3f) 1f else 1.25f
    val weight by animateFloatAsState(if (on) wide else 1f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "width")
    ToggleButton(
        checked = on,
        onCheckedChange = { if (it) onClick() },
        modifier = Modifier
            .weight(weight)
            .fillMaxHeight()
            .heightIn(min = 64.dp)
            .semantics { role = if (isChoice) Role.RadioButton else Role.Button },
        shapes = shapes,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(text, style = MaterialTheme.typography.titleMediumEmphasized, textAlign = TextAlign.Center)
    }
}

@PreviewLightDark
@Composable
private fun ModeControlPreview() = StayTheme { ModeControl(ModeChoice.FiveGOnly, "Automatic", "5G only", {}) }
