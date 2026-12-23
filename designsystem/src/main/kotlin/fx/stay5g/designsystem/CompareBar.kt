package fx.stay5g.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** One of the bars to compare. It grows from zero to [fraction] of the width. The words carry the meaning on their own. */
@Composable
fun CompareBar(label: String, value: String, fraction: Float, highlighted: Boolean, modifier: Modifier = Modifier) = Column(
    modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    Arrangement.spacedBy(Space.small),
) {
    var grown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { grown = true }
    val width by animateFloatAsState(if (grown) fraction else 0f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "bar")
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val bar = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Row(horizontalArrangement = Arrangement.spacedBy(Space.medium)) {
        Text(label, Modifier.weight(1f).alignByBaseline(), style = MaterialTheme.typography.bodyLarge)
        Text(value, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMediumEmphasized)
    }
    Spacer(
        Modifier.fillMaxWidth().height(12.dp).drawBehind {
            val round = CornerRadius(size.height / 2)
            drawRoundRect(track, cornerRadius = round)
            if (width > 0f) {
                // The spring overshoots, and a short bar still needs both its round ends.
                val length = (size.width * width).coerceIn(size.height, size.width)
                val start = if (layoutDirection == LayoutDirection.Ltr) 0f else size.width - length
                drawRoundRect(bar, Offset(start, 0f), Size(length, size.height), round)
            }
        },
    )
}

@PreviewLightDark
@Composable
private fun CompareBarPreview() = StayTheme {
    Surface {
        Column(Modifier.padding(Space.medium), Arrangement.spacedBy(Space.medium)) {
            CompareBar("Standalone 5G", "412 Mbps", 1f, highlighted = true)
            CompareBar("With 4G", "86 Mbps", .21f, highlighted = false)
        }
    }
}
