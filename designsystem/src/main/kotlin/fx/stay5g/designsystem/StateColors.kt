package fx.stay5g.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** What a state looks like: the [area] around the shape with its [text], and the [shape] with its [label]. */
@Immutable
class StateColors(val area: Color, val text: Color, val shape: Color, val label: Color)

/** The more 5G, the deeper the green. Without any it is grey, so that the colour never promises 5G. */
internal fun stateColors(state: ShapeState, colors: ColorScheme, dark: Boolean): StateColors = with(colors) {
    when (state) {
        ShapeState.Pentagon ->
            if (dark) StateColors(primaryContainer, onPrimaryContainer, primary, onPrimary)
            else StateColors(primary, onPrimary, primaryContainer, onPrimaryContainer)
        ShapeState.With4g ->
            if (dark) StateColors(surfaceContainerHigh, onSurface, primaryContainer, onPrimaryContainer)
            else StateColors(primaryContainer, onPrimaryContainer, surface, onPrimaryContainer)
        ShapeState.Checking ->
            if (dark) StateColors(tertiaryContainer, onTertiaryContainer, tertiary, onTertiary)
            else StateColors(tertiaryContainer, onTertiaryContainer, surface, onTertiaryContainer)
        ShapeState.Plain ->
            if (dark) StateColors(surfaceContainerHigh, onSurface, surfaceVariant, onSurface)
            else StateColors(surfaceContainerHighest, onSurface, surface, onSurface)
        ShapeState.Hollow -> {
            val area = if (dark) surfaceContainerHigh else surfaceContainerHighest
            StateColors(area, onSurface, area, onSurfaceVariant)
        }
    }
}

@Composable
fun stateColors(state: ShapeState): StateColors = stateColors(state, MaterialTheme.colorScheme, isSystemInDarkTheme())
