package fx.stay5g.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import fx.stay5g.designsystem.StayTheme

class MainActivity : ComponentActivity() {
    /** Goes up each time something outside, like the tile, asks for the app. The result it wants to show is on Home. */
    private var asked by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { StayTheme { StayApp(application as StayApplication, asked) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // The tap helper comes back like an icon does, to where the person was.
        if (intent.action != Intent.ACTION_MAIN) asked++
    }
}
