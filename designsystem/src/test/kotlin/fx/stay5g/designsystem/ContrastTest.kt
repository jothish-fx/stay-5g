package fx.stay5g.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {
    private fun check(theme: String, c: ColorScheme, caution: CautionColors, dark: Boolean) {
        val states = ShapeState.entries.flatMap { state ->
            val on = stateColors(state, c, dark)
            listOf("$state text" to (on.text to on.area), "$state label" to (on.label to if (state == ShapeState.Hollow) on.area else on.shape))
        }
        mapOf(
            "primary" to (c.onPrimary to c.primary),
            "primaryContainer" to (c.onPrimaryContainer to c.primaryContainer),
            "secondaryContainer" to (c.onSecondaryContainer to c.secondaryContainer),
            "tertiaryContainer" to (c.onTertiaryContainer to c.tertiaryContainer),
            "errorContainer" to (c.onErrorContainer to c.errorContainer),
            "surface" to (c.onSurface to c.surface),
            "surface, quieter" to (c.onSurfaceVariant to c.surface),
            "highest container, quieter" to (c.onSurfaceVariant to c.surfaceContainerHighest),
            "link on surface" to (c.primary to c.surface),
            "inverse surface" to (c.inverseOnSurface to c.inverseSurface),
            "caution" to (caution.content to caution.container),
        ).plus(states).forEach { (name, pair) ->
            val ratio = contrast(pair.first, pair.second)
            assertTrue("$theme $name is %.2f".format(ratio), ratio >= 4.5f)
        }
    }

    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + .05f) / (dark + .05f)
    }

    @Test fun `light text is readable`() = check("light", LightColors, LightCaution, dark = false)
    @Test fun `dark text is readable`() = check("dark", DarkColors, DarkCaution, dark = true)

    @Test fun `without 5G nothing has a colour that stands for 5G`() = listOf(LightColors to false, DarkColors to true).forEach { (scheme, dark) ->
        val green = listOf(ShapeState.Pentagon, ShapeState.With4g).flatMap { state -> stateColors(state, scheme, dark).let { listOf(it.area, it.shape) } }
        listOf(ShapeState.Plain, ShapeState.Hollow).forEach { state ->
            val greys = listOf(scheme.surface, scheme.surfaceVariant, scheme.surfaceContainerHigh, scheme.surfaceContainerHighest)
            assertTrue("$state", stateColors(state, scheme, dark).let { it.area in greys && it.shape in greys })
        }
        assertTrue("each says 5G somewhere", scheme.primaryContainer in green)
    }
}
