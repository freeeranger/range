package dev.freeranger.range.lift.ui.exercise

import androidx.compose.foundation.layout.Arrangement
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

/** What an exercise is called, what it trains, and how its sets are logged. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExerciseEditScreen(
    exercise: Exercise?,
    onSave: (Exercise) -> Unit,
    onCancel: () -> Unit,
    autoFocus: Boolean = exercise == null,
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

            RangeSectionHeader(stringResource(R.string.exercise_muscle))
            FlowRow(
                modifier = Modifier.padding(horizontal = RangeCardMargin),
                horizontalArrangement = Arrangement.spacedBy(RangeSpace.s2),
            ) {
                Muscle.entries.forEach {
                    FilterChip(
                        selected = muscle == it,
                        onClick = { muscle = it },
                        label = { Text(format.muscle(it)) },
                        shape = MaterialTheme.shapes.medium,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = colors.surfaceContainer,
                            selectedContainerColor = colors.primary,
                            selectedLabelColor = colors.onPrimary,
                        ),
                        border = null,
                    )
                }
            }

            RangeSectionHeader(stringResource(R.string.exercise_measure))
            RangeSegmentedControl(
                options = Measure.entries.map { format.measure(it) },
                selected = measure.ordinal,
                onSelect = { measure = Measure.entries[it] },
                modifier = Modifier.padding(horizontal = RangeCardMargin),
            )

            RangeSectionHeader(stringResource(R.string.exercise_load))
            RangeSegmentedControl(
                options = Load.entries.map { format.load(it) },
                selected = load.ordinal,
                onSelect = { load = Load.entries[it] },
                modifier = Modifier.padding(horizontal = RangeCardMargin),
            )
            AnimatedVisibility(
                load == Load.Bodyweight,
                enter = expandVertically(RangeMotion.grow()) + fadeIn(),
                exit = shrinkVertically(RangeMotion.grow()) + fadeOut(),
            ) {
                Hint(stringResource(R.string.load_bodyweight_hint))
            }

            RangeSectionHeader(stringResource(R.string.exercise_more))
            RangeCard {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .toggleable(value = perSide, role = Role.Switch) { perSide = it }
                        .padding(horizontal = RangeSpace.s4, vertical = RangeSpace.s3),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = RangeSpace.s3)) {
                        Text(stringResource(R.string.exercise_each_side), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(R.string.exercise_each_side_hint), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                    Switch(checked = perSide, onCheckedChange = null)
                }
            }
        }
    }

    if (autoFocus) LaunchedEffect(Unit) { focus.requestFocus() }
}

/** A line under a choice that says what the choice can't. */
@Composable
private fun Hint(text: String) {
    Text(
        text,
        modifier = Modifier.padding(horizontal = LiftTextInset).padding(top = RangeSpace.s2),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
