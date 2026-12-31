package fx.stay5g.app.setup

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import fx.stay5g.app.R
import fx.stay5g.app.home.beforeAndroid17
import fx.stay5g.designsystem.Choice
import fx.stay5g.designsystem.ChoiceList
import fx.stay5g.designsystem.Space
import fx.stay5g.network.selfhost.adbServerCommand

/** The ways to start the privileged server. Both leave it running until the phone reboots or its USB mode changes. */
private enum class Way(@param:StringRes val title: Int, @param:StringRes val summary: Int) {
    ThisPhone(R.string.way_this_phone, R.string.way_this_phone_more),
    Computer(R.string.way_computer, R.string.way_computer_more),
}

@Composable
internal fun Ways(state: SetupState, onAction: (SetupAction) -> Unit) {
    val ways = Way.entries.filter { if (it == Way.ThisPhone) state.canPair else true }
    var picked by rememberSaveable { mutableStateOf<Way?>(null) }
    ChoiceList(
        ways.map { way ->
            Choice(stringResource(way.title), stringResource(way.summary)) {
                when (way) {
                    Way.ThisPhone -> OnThisPhone(state, onAction)
                    Way.Computer -> WithComputer()
                }
            }
        },
        selected = ways.indexOf(picked ?: if (state.canPair) Way.ThisPhone else Way.Computer),
        onSelect = { picked = ways[it] },
    )
}

/** Pairs the app with its own phone. Each thing it needs is asked for on its own, with the reason. */
@Composable
private fun OnThisPhone(state: SetupState, onAction: (SetupAction) -> Unit) {
    when {
        !state.canNotify -> NextStep(R.string.phone_notify_title, R.string.phone_notify_more) {
            Button({ onAction(SetupAction.AllowNotifications) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.phone_notify)) }
        }
        else -> WithDeveloperOptions(state, onAction) {
            state.pairing?.let { Problem(it.words) }
            val usb = R.string.phone_usb.takeIf { beforeAndroid17 }
            Instructions(*listOfNotNull(R.string.phone_wifi, usb, R.string.phone_debugging, R.string.phone_code, R.string.phone_reply).toIntArray())
            Buttons {
                Button({ onAction(SetupAction.OpenWirelessDebugging) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.phone_open)) }
                // USB debugging is one page further out than the button above leads.
                if (usb != null) DeveloperOptionsButton(onAction)
            }
            Text(
                stringResource(R.string.phone_note),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Wireless debugging is inside the developer options, so those come first. */
@Composable
internal fun WithDeveloperOptions(state: SetupState, onAction: (SetupAction) -> Unit, then: @Composable () -> Unit) {
    var saysTheyAreOn by rememberSaveable { mutableStateOf(false) }
    if (state.hasDeveloperOptions || saysTheyAreOn) {
        then()
    } else {
        NextStep(R.string.phone_developer, R.string.phone_developer_more) {
            Button({ onAction(SetupAction.OpenAboutPhone) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.about_phone)) }
            FilledTonalButton({ saysTheyAreOn = true }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.phone_developer_on)) }
        }
    }
}

@Composable
private fun WithComputer() {
    val context = LocalContext.current
    val command = remember { adbServerCommand(context.packageName) }
    Instructions(R.string.computer_adb, R.string.computer_usb, R.string.computer_run)
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, MaterialTheme.colorScheme.surfaceContainerLowest) {
        SelectionContainer(Modifier.padding(Space.medium)) {
            Text(command, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
        }
    }
    Buttons { Button({ context.share(command) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.computer_share)) } }
}

private fun Context.share(text: String) =
    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))

@Composable
private fun Instructions(@StringRes vararg steps: Int) = Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
    steps.forEachIndexed { i, step -> Text("${i + 1}. ${stringResource(step)}", style = MaterialTheme.typography.bodyLarge) }
}

@Composable
private fun NextStep(@StringRes title: Int, @StringRes help: Int, buttons: @Composable FlowRowScope.() -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
        Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMediumEmphasized)
        Text(stringResource(help), style = MaterialTheme.typography.bodyLarge)
        Buttons(buttons)
    }

@Composable
internal fun Buttons(content: @Composable FlowRowScope.() -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), content = content)

@Composable
private fun Problem(@StringRes text: Int) = Text(
    stringResource(text),
    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    color = MaterialTheme.colorScheme.error,
    style = MaterialTheme.typography.bodyLarge,
)

@Composable
internal fun DeveloperOptionsButton(onAction: (SetupAction) -> Unit) =
    FilledTonalButton({ onAction(SetupAction.OpenDeveloperOptions) }, shapes = ButtonDefaults.shapes()) {
        Text(stringResource(R.string.phone_open_developer))
    }
