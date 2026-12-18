package dev.freeranger.range.lift.ui.exercise

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import dev.freeranger.range.ui.components.RangeCardDivider
import dev.freeranger.range.ui.components.RangePropertyRow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.freeranger.range.lift.ui.common.LiftTextInset
import dev.freeranger.range.lift.ui.common.LiftTopBar
import dev.freeranger.range.ui.components.RangeCard
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeMainButton
import dev.freeranger.range.ui.components.RangeSegmentedControl
import dev.freeranger.range.ui.theme.RangeMotion
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.freeranger.range.lift.LocalAppContainer
import dev.freeranger.range.lift.R
import dev.freeranger.range.lift.data.Exercise
import dev.freeranger.range.lift.data.Load
import dev.freeranger.range.lift.data.Measure
import dev.freeranger.range.lift.data.Muscle
import dev.freeranger.range.lift.data.PickTarget
import dev.freeranger.range.lift.ui.common.rememberLiftFormat
import dev.freeranger.range.ui.components.RangeSectionHeader
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeSpace

/**
 * Adds an exercise when [id] is null, straight to where [target] says if it was being picked, or
 * edits exercise [id].
 */
@Composable
fun ExerciseEditRoute(id: Long?, target: PickTarget?, onSaved: () -> Unit, onCancel: () -> Unit) {
    val container = LocalAppContainer.current
    val viewModel = viewModel { ExerciseEditViewModel(id, target, container.repository, container.scope) }
    val exercise by viewModel.exercise.collectAsStateWithLifecycle()
    // Wait for the exercise being edited, so the form starts from it.
    if (id != null && exercise == null) return
    ExerciseEditScreen(
        exercise = exercise,
        onSave = {
            viewModel.save(it)
            onSaved()
        },
        onCancel = onCancel,
    )
}

/**
 * What an exercise is called, typed as the page's title, then one card of what it trains and how
 * its sets are logged, each a row opening a menu.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExerciseEditScreen(
    exercise: Exercise?,
    onSave: (Exercise) -> Unit,
    onCancel: () -> Unit,
    autoFocus: Boolean = exercise == null,
    initiallyChoosing: ExerciseChoice? = null,
) {
    val format = rememberLiftFormat()
    val builtInName = exercise?.let(format::builtInName)
    val name = rememberTextFieldState(exercise?.let(format::name).orEmpty())
    var muscle by rememberSaveable { mutableStateOf(exercise?.muscle) }
    var measure by rememberSaveable { mutableStateOf(exercise?.measure ?: Measure.Reps) }
    var load by rememberSaveable { mutableStateOf(exercise?.load ?: Load.Weight) }
    var perSide by rememberSaveable { mutableStateOf(exercise?.perSide ?: false) }
    val focus = remember { FocusRequester() }
    val canSave = name.text.isNotBlank() && muscle != null
    val nameLabel = stringResource(R.string.exercise_name)

    val save = {
        val typed = name.text.toString().trim()
        onSave(
            (exercise ?: Exercise(muscle = muscle!!)).copy(
                // A built-in exercise left with its own name keeps following the app's language.
                name = if (typed == builtInName) "" else typed,
                muscle = muscle!!,
                measure = measure,
                load = load,
                perSide = perSide,
            ),
        )
    }

    val colors = MaterialTheme.colorScheme
    Scaffold(
        containerColor = colors.background,
        topBar = { LiftTopBar(onBack = onCancel, backIcon = RangeIcons.Close, backDescription = stringResource(R.string.dialog_cancel)) },
        bottomBar = {
            RangeMainButton(
                stringResource(R.string.exercise_save),
                onClick = save,
                enabled = canSave,
                icon = RangeIcons.Check,
                modifier = Modifier
                    .background(colors.background)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = RangeCardMargin, vertical = RangeSpace.s4),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = RangeSpace.s6),
        ) {
            // The name is the page's title, typed where it shows.
            BasicTextField(
                state = name,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LiftTextInset)
                    .focusRequester(focus)
                    .semantics { contentDescription = nameLabel },
                textStyle = MaterialTheme.typography.headlineMedium.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                decorator = { field ->
                    if (name.text.isEmpty()) {
                        Text(nameLabel, style = MaterialTheme.typography.headlineMedium, color = colors.outline)
                    }
                    field()
                },
            )

            // Everything else about it is a property of it, each row showing its value and opening a menu to change it.
            var choosing by rememberSaveable { mutableStateOf(initiallyChoosing) }
            RangeCard(Modifier.padding(top = RangeSpace.s6)) {
                Choice(
                    icon = RangeIcons.Fire,
                    label = stringResource(R.string.exercise_muscle),
                    value = muscle?.let(format::muscle) ?: stringResource(R.string.exercise_choose),
                    valueColor = if (muscle == null) colors.primary else colors.onSurfaceVariant,
                    open = choosing == ExerciseChoice.Muscle,
                    onOpen = { choosing = if (it) ExerciseChoice.Muscle else null },
                    options = Muscle.entries.map { ChoiceOption(format.muscle(it), selected = it == muscle) { muscle = it } },
                )
                RangeCardDivider(inset = PropertyTextInset)
                Choice(
                    icon = RangeIcons.Timer,
                    label = stringResource(R.string.exercise_measure),
                    value = format.measure(measure),
                    open = choosing == ExerciseChoice.Measure,
                    onOpen = { choosing = if (it) ExerciseChoice.Measure else null },
                    options = Measure.entries.map { ChoiceOption(format.measure(it), selected = it == measure) { measure = it } },
                )
                RangeCardDivider(inset = PropertyTextInset)
                Choice(
                    icon = RangeIcons.FitnessCenter,
                    label = stringResource(R.string.exercise_load),
                    value = format.load(load),
                    open = choosing == ExerciseChoice.Load,
                    onOpen = { choosing = if (it) ExerciseChoice.Load else null },
                    options = Load.entries.map {
                        // How a bodyweight set's sign works shows nowhere else, so its option says.
                        val about = if (it == Load.Bodyweight) stringResource(R.string.load_bodyweight_hint) else null
                        ChoiceOption(format.load(it), about = about, selected = it == load) { load = it }
                    },
                )
                RangeCardDivider(inset = PropertyTextInset)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .toggleable(value = perSide, role = Role.Switch) { perSide = it }
                        .padding(start = RangeSpace.s4, end = RangeSpace.s4),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(RangeIcons.SwapHoriz, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(22.dp))
                    Text(stringResource(R.string.exercise_each_side), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = perSide, onCheckedChange = null)
                }
            }
        }
    }

    if (autoFocus) LaunchedEffect(Unit) { focus.requestFocus() }
}

/** Where a property row's label starts, for the hairlines between rows. */
private val PropertyTextInset = 52.dp

/** The property of an exercise whose menu is open. */
enum class ExerciseChoice { Muscle, Measure, Load }

/** One option in a property's menu, with a line [about] it if it needs one. */
private class ChoiceOption(val label: String, val about: String? = null, val selected: Boolean, val onPick: () -> Unit)

/** A property row with its value, opening a menu of [options] at its value's end of the row. */
@Composable
private fun Choice(
    icon: ImageVector,
    label: String,
    value: String,
    open: Boolean,
    onOpen: (Boolean) -> Unit,
    options: List<ChoiceOption>,
    valueColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Box(Modifier.fillMaxWidth()) {
        RangePropertyRow(icon, label, value, onClick = { onOpen(true) }, valueColor = valueColor)
        Box(Modifier.align(Alignment.BottomEnd)) {
            DropdownMenu(expanded = open, onDismissRequest = { onOpen(false) }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Column(Modifier.widthIn(max = 240.dp).padding(vertical = if (option.about != null) RangeSpace.s2 else 0.dp)) {
                                Text(option.label, style = MaterialTheme.typography.bodyLarge)
                                option.about?.let {
                                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        },
                        trailingIcon = {
                            if (option.selected) Icon(RangeIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        onClick = {
                            option.onPick()
                            onOpen(false)
                        },
                    )
                }
            }
        }
    }
}
