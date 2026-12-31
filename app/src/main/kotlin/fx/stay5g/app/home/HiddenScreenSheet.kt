package fx.stay5g.app.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import fx.stay5g.app.R
import fx.stay5g.designsystem.CautionNote
import fx.stay5g.designsystem.ModeChoice
import fx.stay5g.designsystem.Space
import fx.stay5g.designsystem.StayTheme
import fx.stay5g.network.Sim

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenScreenSheet(purpose: ModeChoice, sim: Sim?, switchesBack: Boolean, onOpen: () -> Unit, onDismiss: () -> Unit) =
    ModalBottomSheet(onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        HiddenScreenSteps(purpose, sim, switchesBack, onOpen)
    }

/**
 * @param sim null when phone access was refused, so the person has to find their SIM.
 * @param switchesBack whether one-tap runs, which also watches a choice made by hand.
 */
@Composable
fun HiddenScreenSteps(purpose: ModeChoice, sim: Sim?, switchesBack: Boolean = false, onOpen: () -> Unit) = Column(
    Modifier.verticalScroll(rememberScrollState()).padding(Space.large),
    Arrangement.spacedBy(Space.medium),
) {
    val on = purpose == ModeChoice.FiveGOnly
    Text(
        stringResource(if (on) R.string.sheet_title_5g else R.string.sheet_title_automatic),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineSmallEmphasized,
    )
    listOf(
        if (sim == null) stringResource(R.string.sheet_step_sim) else stringResource(R.string.sheet_step_this_sim, sim.slot, sim.name),
        stringResource(R.string.sheet_step_find),
        stringResource(if (on) R.string.sheet_step_nr else R.string.sheet_step_all),
        stringResource(R.string.sheet_step_return),
    ).forEachIndexed { index, step ->
        Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(Space.medium)) {
            Text("${index + 1}.", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMediumEmphasized)
            Text(step, style = MaterialTheme.typography.bodyLarge)
        }
    }
    if (on) CautionNote(stringResource(R.string.call_warning), more = stringResource(if (switchesBack) R.string.call_warning_do else R.string.sheet_no_safety))
    Button(
        onOpen,
        modifier = Modifier.fillMaxWidth().padding(top = Space.small).heightIn(ButtonDefaults.MediumContainerHeight),
        shapes = ButtonDefaults.shapes(),
    ) { Text(stringResource(R.string.open_network_screen), style = MaterialTheme.typography.titleMedium) }
}

@PreviewLightDark
@Composable
private fun StepsPreview() = StayTheme { HiddenScreenSteps(ModeChoice.FiveGOnly, Sim(1, "Jio")) {} }
