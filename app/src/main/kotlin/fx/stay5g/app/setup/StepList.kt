package fx.stay5g.app.setup

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import fx.stay5g.app.R
import fx.stay5g.designsystem.MessageCard
import fx.stay5g.designsystem.OpeningRow
import fx.stay5g.designsystem.RowGroup
import fx.stay5g.designsystem.Space
import fx.stay5g.network.adb.Pairing
import fx.stay5g.network.selfhost.adbServerCommand
import fx.stay5g.designsystem.R as DesignR

/** Only the first step that isn't done is open. The others are a line each. */
@Composable
internal fun StepList(steps: List<SetupStep>, latest: SetupState, onAction: (SetupAction) -> Unit) {
    // Some phones say they are off when they are on.
    var saysTheyAreOn by rememberSaveable { mutableStateOf(false) }
    val state = latest.copy(hasDeveloperOptions = latest.hasDeveloperOptions || saysTheyAreOn)
    val now = steps.firstOrNull { !state.isDone(it) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.medium)) {
        steps.forEachIndexed { index, step ->
            Step(index + 1, step, now = step == now, done = state.isDone(step)) {
                when (step) {
                    SetupStep.Phone -> OneThing(R.string.setup_phone_more, R.string.allow) { onAction(SetupAction.AllowPhone) }
                    SetupStep.Notifications -> OneThing(R.string.phone_notify_more, R.string.allow) { onAction(SetupAction.AllowNotifications) }
                    SetupStep.Developer -> {
                        Help(R.string.phone_developer_more)
                        Buttons {
                            Button({ onAction(SetupAction.OpenAboutPhone) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.about_phone)) }
                            FilledTonalButton({ saysTheyAreOn = true }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.phone_developer_on)) }
                        }
                    }
                    SetupStep.Usb -> OneThing(R.string.phone_usb, R.string.phone_open_developer) { onAction(SetupAction.OpenDeveloperOptions) }
                    SetupStep.Wifi -> OneThing(R.string.phone_wifi, R.string.phone_open_wifi) { onAction(SetupAction.OpenWifi) }
                    SetupStep.Pair -> Pair(state.pairing) { onAction(SetupAction.OpenWirelessDebugging) }
                }
            }
        }
    }
}

@Composable
private fun Step(number: Int, step: SetupStep, now: Boolean, done: Boolean, content: @Composable () -> Unit) = Column {
    val colors = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(Space.medium), verticalAlignment = Alignment.CenterVertically) {
        val (circle, tint) = when {
            now -> colors.primary to colors.onPrimary
            done -> colors.secondaryContainer to colors.onSecondaryContainer
            else -> colors.surfaceContainerHighest to colors.onSurfaceVariant
        }
        Box(Modifier.size(40.dp).background(circle, CircleShape), Alignment.Center) {
            when {
                now -> Icon(painterResource(step.icon), contentDescription = null, tint = tint)
                done -> Icon(painterResource(DesignR.drawable.ic_check), stringResource(R.string.step_done), tint = tint)
                else -> Text("$number", color = tint, style = MaterialTheme.typography.titleMediumEmphasized)
            }
        }
        Text(
            stringResource(step.title),
            Modifier.weight(1f).semantics { heading() },
            color = if (now) colors.onSurface else colors.onSurfaceVariant,
            style = if (now) MaterialTheme.typography.titleLargeEmphasized else MaterialTheme.typography.titleMedium,
        )
    }
    AnimatedVisibility(now) {
        // Large words need the whole width.
        val start = if (LocalDensity.current.fontScale > 1.3f) 0.dp else 56.dp
        Column(Modifier.padding(start = start, top = Space.small, bottom = Space.small), Arrangement.spacedBy(Space.medium)) { content() }
    }
}

@Composable
private fun Help(@StringRes text: Int) = Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)

@Composable
private fun OneThing(@StringRes help: Int, @StringRes button: Int, onClick: () -> Unit) {
    Help(help)
    Button(onClick, shapes = ButtonDefaults.shapes()) { Text(stringResource(button)) }
}

/** Says what it changes before the button that starts it. */
@Composable
private fun Pair(pairing: Pairing?, onOpen: () -> Unit) {
    if (pairing != null && pairing != Pairing.Done) {
        MessageCard(DesignR.drawable.ic_error, stringResource(pairing.words), container = MaterialTheme.colorScheme.surfaceContainerHigh)
    }
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(Space.medium), Arrangement.spacedBy(Space.small)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(DesignR.drawable.ic_shield), contentDescription = null)
                Text(stringResource(R.string.pair_before_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMediumEmphasized)
            }
            listOf(R.string.pair_before_key, R.string.pair_before_timeout, R.string.pair_before_undo).forEach {
                Text(stringResource(it), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    Instructions(R.string.phone_debugging, R.string.phone_code, R.string.phone_reply)
    Button(onOpen, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.phone_open)) }
    RowGroup {
        OpeningRow(DesignR.drawable.ic_help, stringResource(R.string.pair_help_title)) {
            listOf(R.string.pair_help_list, R.string.pair_help_code, R.string.pair_help_xiaomi, R.string.pair_help_oppo).forEach { Text(stringResource(it)) }
        }
        OpeningRow(DesignR.drawable.ic_info, stringResource(R.string.pair_why_title)) { Text(stringResource(R.string.pair_why)) }
    }
}

@Composable
internal fun WithComputer() {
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
internal fun Buttons(content: @Composable FlowRowScope.() -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), content = content)

@Composable
internal fun DeveloperOptionsButton(onAction: (SetupAction) -> Unit) =
    FilledTonalButton({ onAction(SetupAction.OpenDeveloperOptions) }, shapes = ButtonDefaults.shapes()) {
        Text(stringResource(R.string.phone_open_developer))
    }
