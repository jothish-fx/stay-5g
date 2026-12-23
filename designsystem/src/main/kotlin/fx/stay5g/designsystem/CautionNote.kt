package fx.stay5g.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.PreviewLightDark

/** Amber, and only for "calls may not work". */
@Composable
fun CautionNote(text: String, modifier: Modifier = Modifier) = Surface(
    modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.caution.container,
    contentColor = MaterialTheme.caution.content,
) {
    Row(Modifier.padding(Space.medium), Arrangement.spacedBy(Space.medium), Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_warning), contentDescription = null)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@PreviewLightDark
@Composable
private fun CautionNotePreview() = StayTheme { CautionNote("Calls may not work, including emergency calls.") }
