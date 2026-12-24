package fx.stay5g.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp

/** One of several ways to do the same thing. [content] shows how. */
class Choice(val title: String, val summary: String, val content: @Composable ColumnScope.() -> Unit)

/** Connected rows, of which the [selected] one opens and lifts off from the others. */
@Composable
fun ChoiceList(choices: List<Choice>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) =
    Column(modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(2.dp)) {
        choices.forEachIndexed { i, choice ->
            ChoiceRow(choice, selected == i, first = i == 0, last = i == choices.lastIndex) { onSelect(i) }
        }
    }

@Composable
private fun ChoiceRow(choice: Choice, selected: Boolean, first: Boolean, last: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val top by animateDpAsState(if (selected || first) OUTER else INNER, motion.fastSpatialSpec(), label = "top corners")
    val bottom by animateDpAsState(if (selected || last) OUTER else INNER, motion.fastSpatialSpec(), label = "bottom corners")
    val color by animateColorAsState(
        if (selected) colors.surfaceContainerHigh else colors.surfaceContainerLow,
        motion.fastEffectsSpec(),
        label = "colour",
    )
    // The spring swings past its end, and a corner can't be smaller than none.
    val shape = RoundedCornerShape(top.coerceAtLeast(0.dp), top.coerceAtLeast(0.dp), bottom.coerceAtLeast(0.dp), bottom.coerceAtLeast(0.dp))
    Surface(Modifier.fillMaxWidth(), shape, color) {
        Column {
            Row(
                Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onSelect).padding(Space.medium),
                Arrangement.spacedBy(Space.medium),
                Alignment.CenterVertically,
            ) {
                RadioButton(selected, onClick = null)
                Column(Modifier.weight(1f)) {
                    Text(choice.title, style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(choice.summary, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            AnimatedVisibility(selected) {
                Column(
                    Modifier.fillMaxWidth().padding(start = Space.medium, end = Space.medium, bottom = Space.medium),
                    Arrangement.spacedBy(Space.medium),
                    content = choice.content,
                )
            }
        }
    }
}

private val OUTER = 28.dp
private val INNER = 4.dp

@PreviewLightDark
@Composable
private fun ChoiceListPreview() = StayTheme {
    ChoiceList(
        listOf(
            Choice("On this phone", "About two minutes.") { Text("Turn on “Wireless debugging”.") },
            Choice("With a computer", "One command.") {},
        ),
        selected = 0,
        onSelect = {},
    )
}
