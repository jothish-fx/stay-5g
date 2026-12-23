package fx.stay5g.app

import android.app.Activity
import android.app.PictureInPictureParams
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer

/**
 * Shrinks the app to a small window when the person leaves it while [isWanted]. Where picture-in-picture is missing or
 * turned off, only [onClosed] is called.
 */
@Composable
fun Floating(isWanted: () -> Boolean, onClosed: (wasOpen: Boolean) -> Unit, content: @Composable () -> Unit) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    var small by remember { mutableStateOf(activity.isInPictureInPictureMode) }
    DisposableEffect(activity) {
        val leaving = Runnable { if (isWanted() && !activity.float()) onClosed(false) }
        val changed = Consumer<PictureInPictureModeChangedInfo> {
            small = it.isInPictureInPictureMode
            if (!small) onClosed(true)
        }
        activity.addOnUserLeaveHintListener(leaving)
        activity.addOnPictureInPictureModeChangedListener(changed)
        onDispose {
            activity.removeOnUserLeaveHintListener(leaving)
            activity.removeOnPictureInPictureModeChangedListener(changed)
        }
    }
    if (small) content()
}

/** False when the phone or the person doesn't allow it. */
fun Activity.float() = enterPictureInPictureMode(smallWindow)

private val smallWindow = PictureInPictureParams.Builder().setAspectRatio(Rational(3, 2)).build()
