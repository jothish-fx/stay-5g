package fx.stay5g.app.setup

import android.content.Context
import android.content.Intent
import android.os.Build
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
import androidx.compose.runtime.rememberCoroutineScope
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
import fx.stay5g.app.openAppInfo
import fx.stay5g.app.openLink
import fx.stay5g.designsystem.Choice
import fx.stay5g.designsystem.ChoiceList
import fx.stay5g.designsystem.Space
import fx.stay5g.network.HelperState
import fx.stay5g.network.ShizukuShell
import fx.stay5g.network.ShizukuState
import fx.stay5g.network.grantCommand
import kotlinx.coroutines.launch

private const val PLAY = "https://play.google.com/store/apps/details?id=${ShizukuShell.SHIZUKU_PACKAGE}"
private const val GITHUB = "https://github.com/RikkaApps/Shizuku/releases"

/** The ways to give the permission, and the one to do without it. */
private enum class Way(@param:StringRes val title: Int, @param:StringRes val summary: Int) {
    ThisPhone(R.string.way_this_phone, R.string.way_this_phone_more),
    Shizuku(R.string.way_shizuku, R.string.way_shizuku_more),
    Computer(R.string.way_computer, R.string.way_computer_more),
    ByHand(R.string.way_by_hand, R.string.way_by_hand_more),
}

@Composable
internal fun Ways(state: SetupState, onAction: (SetupAction) -> Unit, onGivePermission: suspend () -> Boolean) {
    val ways = Way.entries.filter {
        when (it) {
            Way.ThisPhone -> state.canPair
            Way.Shizuku -> state.shizuku != ShizukuState.Unsupported
            Way.Computer, Way.ByHand -> true
        }
    }
    var picked by rememberSaveable { mutableStateOf<Way?>(null) }
    ChoiceList(
        ways.map { way ->
            Choice(stringResource(way.title), stringResource(way.summary)) {
                when (way) {
                    Way.ThisPhone -> OnThisPhone(state, onAction)
                    Way.Shizuku -> WithShizuku(state, onAction, onGivePermission)
                    Way.Computer -> WithComputer()
                    Way.ByHand -> ByHand(state) { onAction(SetupAction.OpenSwitch) }
                }
            }
        },
        selected = ways.indexOf(picked ?: likely(state)),
        onSelect = { picked = ways[it] },
    )
}

/** What this person has probably begun already. */
private fun likely(state: SetupState) = when {
    state.helper == HelperState.Stuck -> Way.ByHand
    state.shizuku >= ShizukuState.NotRunning -> Way.Shizuku
    state.canPair -> Way.ThisPhone
    else -> Way.ByHand
}

/** Pairs the app with its own phone. Each thing it needs is asked for on its own, with the reason. */
@Composable
private fun OnThisPhone(state: SetupState, onAction: (SetupAction) -> Unit) {
    var saysTheyAreOn by rememberSaveable { mutableStateOf(false) }
    when {
        !state.canNotify -> NextStep(R.string.phone_notify_title, R.string.phone_notify_more) {
            Button({ onAction(SetupAction.AllowNotifications) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.phone_notify)) }
        }
        !state.hasDeveloperOptions && !saysTheyAreOn -> NextStep(R.string.phone_developer, R.string.phone_developer_more) {
            Button({ onAction(SetupAction.OpenAboutPhone) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.about_phone)) }
            FilledTonalButton({ saysTheyAreOn = true }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.phone_developer_on)) }
        }
        else -> {
            state.pairing?.let { Problem(it.words) }
            Instructions(R.string.phone_wifi, R.string.phone_debugging, R.string.phone_code, R.string.phone_reply)
            Buttons {
                Button({ onAction(SetupAction.OpenWirelessDebugging) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.phone_open)) }
            }
            Text(
                stringResource(R.string.phone_note),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun WithComputer() {
    val context = LocalContext.current
    val command = remember { "adb shell ${grantCommand(context)}" }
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

/** Shows only the next step, because Shizuku says how far it is. */
@Composable
internal fun WithShizuku(state: SetupState, onAction: (SetupAction) -> Unit, onGivePermission: suspend () -> Boolean) {
    val context = LocalContext.current
    when (state.shizuku) {
        ShizukuState.Unsupported -> Unit
        ShizukuState.NotInstalled -> NextStep(R.string.setup_install, R.string.setup_install_more) {
            Button({ context.openLink(PLAY) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.google_play)) }
            FilledTonalButton({ context.openLink(GITHUB) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.github)) }
        }
        ShizukuState.NotRunning -> NextStep(R.string.setup_start, R.string.setup_start_more) {
            Button(
                { context.packageManager.getLaunchIntentForPackage(ShizukuShell.SHIZUKU_PACKAGE)?.let(context::startActivity) },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.open_shizuku)) }
        }
        ShizukuState.NotAllowed -> NextStep(R.string.setup_allow, R.string.setup_allow_more) {
            Button({ onAction(SetupAction.AllowShizuku) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.allow)) }
        }
        ShizukuState.Ready -> if (state.helper != HelperState.OnDemand) GivePermission(onGivePermission)
    }
    if (state.shizuku >= ShizukuState.NotRunning) KeepRunning()
}

@Composable
private fun GivePermission(onGive: suspend () -> Boolean) {
    val scope = rememberCoroutineScope()
    var refused by remember { mutableStateOf(false) }
    NextStep(R.string.setup_give, R.string.setup_give_more) {
        Button({ scope.launch { refused = !onGive() } }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.setup_give_button)) }
    }
    if (refused) Problem(R.string.setup_refused)
}

@Composable
private fun KeepRunning() {
    val context = LocalContext.current
    NextStep(R.string.setup_stops, R.string.setup_stops_more) {
        FilledTonalButton({ context.openDeveloperOptions() }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.developer_options)) }
    }
}

/** Android has no way to ask for this in the app, so it says what to tap there. */
@Composable
private fun ByHand(state: SetupState, onOpen: () -> Unit) {
    val context = LocalContext.current
    val stuck = state.helper == HelperState.Stuck
    var tried by rememberSaveable { mutableStateOf(false) }
    if (Build.MANUFACTURER.equals("samsung", ignoreCase = true)) {
        Instructions(R.string.switch_samsung, R.string.switch_find, if (stuck) R.string.switch_again else R.string.switch_on, R.string.switch_allow)
    } else {
        Instructions(R.string.switch_find, if (stuck) R.string.switch_again else R.string.switch_on, R.string.switch_allow)
    }
    Text(
        stringResource(R.string.setup_switch_note),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
    Buttons {
        Button(
            {
                tried = true
                onOpen()
            },
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.setup_switch_open)) }
    }
    if (tried && !stuck && !state.helper.isSetUp && !state.showsIcon) {
        Text(stringResource(R.string.switch_blocked), style = MaterialTheme.typography.bodyLarge)
        Buttons { FilledTonalButton(context::openAppInfo, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.app_info)) } }
    }
}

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
