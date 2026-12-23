package fx.stay5g.designsystem

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// The only file with raw colours. All of them come from one green, #0F6E56, except amber.
// There is no wallpaper colour, because amber has to keep its meaning.

internal val LightColors = lightColorScheme(
    primary = Color(0xFF016B53),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF82F4CF),
    onPrimaryContainer = Color(0xFF014736),
    inversePrimary = Color(0xFF67DAB6),
    secondary = Color(0xFF46655A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC8EADD),
    onSecondaryContainer = Color(0xFF2A483E),
    tertiary = Color(0xFF256581),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC3E8FE),
    onTertiaryContainer = Color(0xFF024860),
    background = Color(0xFFF2FAF7),
    onBackground = Color(0xFF171D1B),
    surface = Color(0xFFF2FAF7),
    onSurface = Color(0xFF171D1B),
    surfaceVariant = Color(0xFFD5E6E0),
    onSurfaceVariant = Color(0xFF404E49),
    surfaceTint = Color(0xFF016B53),
    inverseSurface = Color(0xFF2C322F),
    inverseOnSurface = Color(0xFFEBF2EF),
    outline = Color(0xFF667570),
    outlineVariant = Color(0xFFBACAC4),
    surfaceBright = Color(0xFFF2FAF7),
    surfaceDim = Color(0xFFD4DCD9),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFECF4F1),
    surfaceContainer = Color(0xFFE7EEEB),
    surfaceContainerHigh = Color(0xFFE1E8E5),
    surfaceContainerHighest = Color(0xFFDBE3E0),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFF67DAB6),
    onPrimary = Color(0xFF003326),
    primaryContainer = Color(0xFF025642),
    onPrimaryContainer = Color(0xFF85F7D2),
    inversePrimary = Color(0xFF016B53),
    secondary = Color(0xFFACCEC1),
    onSecondary = Color(0xFF19362C),
    secondaryContainer = Color(0xFF2F4C42),
    onSecondaryContainer = Color(0xFFC8EADD),
    tertiary = Color(0xFF95CEEE),
    onTertiary = Color(0xFF013548),
    tertiaryContainer = Color(0xFF024D66),
    onTertiaryContainer = Color(0xFFC3E8FE),
    background = Color(0xFF111715),
    onBackground = Color(0xFFDDE4E1),
    surface = Color(0xFF111715),
    onSurface = Color(0xFFDDE4E1),
    surfaceVariant = Color(0xFF3C4A44),
    onSurfaceVariant = Color(0xFFBACAC4),
    surfaceTint = Color(0xFF67DAB6),
    inverseSurface = Color(0xFFDDE4E1),
    inverseOnSurface = Color(0xFF2C322F),
    outline = Color(0xFF84948E),
    outlineVariant = Color(0xFF3C4A44),
    surfaceBright = Color(0xFF353A38),
    surfaceDim = Color(0xFF111715),
    surfaceContainerLowest = Color(0xFF08100D),
    surfaceContainerLow = Color(0xFF171D1B),
    surfaceContainer = Color(0xFF1C2220),
    surfaceContainerHigh = Color(0xFF262B29),
    surfaceContainerHighest = Color(0xFF303634),
)

/** Amber. Means "calls may not work" and nothing else. */
@Immutable
class CautionColors(val container: Color, val content: Color)

internal val LightCaution = CautionColors(container = Color(0xFFFFDDB7), content = Color(0xFF503300))
internal val DarkCaution = CautionColors(container = Color(0xFF503300), content = Color(0xFFFFD6A6))

object Space {
    val small = 8.dp
    val medium = 16.dp
    val large = 24.dp
    val extraLarge = 40.dp

    /** Text gets hard to read any wider than this. */
    val contentWidth = 480.dp
}
