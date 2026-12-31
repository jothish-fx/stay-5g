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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.RowScope

enum class ModeChoice { Automatic, FiveGOnly }

/**
 * Two connected buttons, of which one is chosen. With [selected] null, for when the phone's mode can't be read, they are
 * two buttons apart from each other instead, because there is no choice to show.
 */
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
    Arrangement.spacedBy(if (selected == null) Space.small else ButtonGroupDefaults.ConnectedSpaceBetween),
) {
    val apart = ToggleButtonShapes(CircleShape, pressedShape = MaterialTheme.shapes.large, checkedShape = CircleShape).takeIf { selected == null }
    Side(automatic, selected == ModeChoice.Automatic, selected != null, apart ?: ButtonGroupDefaults.connectedLeadingButtonShapes()) {
        onSelect(ModeChoice.Automatic)
    }
    Side(fiveGOnly, selected == ModeChoice.FiveGOnly, selected != null, apart ?: ButtonGroupDefaults.connectedTrailingButtonShapes()) {
        onSelect(ModeChoice.FiveGOnly)
    }
}

@Composable
private fun RowScope.Side(text: String, on: Boolean, isChoice: Boolean, shapes: ToggleButtonShapes, onClick: () -> Unit) {
    // Large text needs both sides equal, or the narrow one splits its word.
    val large = LocalDensity.current.fontScale > 1.3f
    val wide = if (large) 1f else 1.25f
    val weight by animateFloatAsState(if (on) wide else 1f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "width")
    ToggleButton(
        checked = on,
        onCheckedChange = { onClick() },
        modifier = Modifier
            .weight(weight)
            .fillMaxHeight()
            .heightIn(min = 64.dp)
            .semantics { role = if (isChoice) Role.RadioButton else Role.Button },
        shapes = shapes,
        contentPadding = PaddingValues(Space.small),
    ) {
        if (on && !large) Icon(painterResource(R.drawable.ic_check), contentDescription = null, Modifier.testTag("chosen").padding(end = Space.small).size(20.dp))
        Text(text, style = MaterialTheme.typography.titleMediumEmphasized, textAlign = TextAlign.Center)
    }
}

@PreviewLightDark
@Composable
private fun ModeControlPreview() = StayTheme { ModeControl(ModeChoice.FiveGOnly, "Automatic", "5G only", {}) }
