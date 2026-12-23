package fx.stay5g.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable

@Composable
fun StayTheme(content: @Composable () -> Unit) = MaterialExpressiveTheme(
    colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
    motionScheme = MotionScheme.expressive(),
    content = content,
)

@Suppress("UnusedReceiverParameter")
val MaterialTheme.caution: CautionColors
    @Composable get() = if (isSystemInDarkTheme()) DarkCaution else LightCaution
