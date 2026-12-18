package dev.freeranger.range.lift.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import dev.freeranger.range.lift.ui.common.LiftTitle
import dev.freeranger.range.lift.ui.common.LiftTopBar
import dev.freeranger.range.lift.ui.common.liftCard
import dev.freeranger.range.ui.components.RangeCard
import dev.freeranger.range.ui.components.RangeCardDivider
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeMainButton
import dev.freeranger.range.ui.components.rangeCardItem
import dev.freeranger.range.ui.theme.RangeMotion
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.freeranger.range.lift.LocalAppContainer
import dev.freeranger.range.lift.R
import dev.freeranger.range.lift.data.LiftRepository
import dev.freeranger.range.lift.data.Record
import dev.freeranger.range.lift.data.WorkoutLog
import dev.freeranger.range.lift.data.WorkoutTemplate
import dev.freeranger.range.lift.data.newRecords
import dev.freeranger.range.lift.data.weekTotals
import dev.freeranger.range.lift.ui.common.LiftFormat
import dev.freeranger.range.lift.ui.common.NameSheet
import dev.freeranger.range.lift.ui.common.Stat
import dev.freeranger.range.lift.ui.common.StatsCard
import dev.freeranger.range.lift.ui.common.rememberLiftFormat
import dev.freeranger.range.lift.ui.common.title
import dev.freeranger.range.ui.components.RangeDatePickerDialog
import dev.freeranger.range.ui.components.RangeSectionHeader
import dev.freeranger.range.ui.components.RangeTimePickerDialog
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeSpace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

data class SummaryState(
    val log: WorkoutLog? = null,
    val records: List<Record> = emptyList(),
    /** Every workout, for counting this week's. */
    val logs: List<WorkoutLog> = emptyList(),
    /** The template the workout came from or was saved as, if it still exists. */
    val template: WorkoutTemplate? = null,
)

class SummaryViewModel(
    private val id: Long,
    private val repository: LiftRepository,
    /** Outlives this screen, so notes typed right before leaving are saved. */
    private val appScope: CoroutineScope,
) : ViewModel() {
    val state: StateFlow<SummaryState> = combine(repository.logs, repository.templates) { logs, templates ->
        val log = logs.firstOrNull { it.workout.id == id } ?: return@combine SummaryState()
        SummaryState(
            log = log,
            records = newRecords(log, logs),
            logs = logs,
            template = templates.firstOrNull { it.template.id == log.workout.templateId },
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SummaryState())

    fun setNotes(notes: String) {
        appScope.launch { repository.setNotes(id, notes) }
    }

    fun setTimes(startedAt: Instant, finishedAt: Instant) {
        appScope.launch { repository.setTimes(id, startedAt, finishedAt) }
    }

    fun saveTemplate(name: String) {
        appScope.launch { repository.saveTemplate(id, name) }
    }

    fun updateTemplate(templateId: Long) {
        appScope.launch { repository.updateTemplate(templateId, id) }
    }
}

@Composable
fun SummaryRoute(id: Long, onDone: () -> Unit) {
    val container = LocalAppContainer.current
    val viewModel = viewModel { SummaryViewModel(id, container.repository, container.scope) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    SummaryScreen(
        state = state,
        now = Instant.now(),
        onNotes = viewModel::setNotes,
        onSaveTemplate = viewModel::saveTemplate,
        onUpdateTemplate = viewModel::updateTemplate,
        onDone = onDone,
        onTimes = viewModel::setTimes,
    )
}

/**
 * Right after finishing: how long it took, when it started and ended (to correct, if Finish was
 * tapped late), the records it set, a place for notes, and saving it as a template or updating
 * the one it came from.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(
    state: SummaryState,
    now: Instant,
    onNotes: (String) -> Unit,
    onSaveTemplate: (String) -> Unit,
    onUpdateTemplate: (Long) -> Unit,
    onDone: () -> Unit,
    onTimes: (startedAt: Instant, finishedAt: Instant) -> Unit = { _, _ -> },
    initiallySaving: Boolean = false,
) {
    val format = rememberLiftFormat()
    val log = state.log ?: return
    val workout = log.workout
    val today = now.atZone(format.zone).toLocalDate()
    val notes = rememberTextFieldState(workout.notes)
    var saving by rememberSaveable { mutableStateOf(initiallySaving) }
    var updated by rememberSaveable { mutableStateOf(false) }
    val weekWorkouts = remember(state.logs, today, format) { weekTotals(state.logs, today, format.firstDayOfWeek, format.zone).workouts }

    // However the screen is left, the notes are kept.
    val saveNotes by rememberUpdatedState(onNotes)
    DisposableEffect(Unit) { onDispose { saveNotes(notes.text.toString()) } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { LiftTopBar(onBack = onDone, backIcon = RangeIcons.Close, backDescription = stringResource(R.string.summary_done)) },
        bottomBar = {
            RangeMainButton(
                stringResource(R.string.summary_done),
                onClick = onDone,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.background)
                    .navigationBarsPadding()
                    .padding(horizontal = RangeCardMargin, vertical = RangeSpace.s4),
                icon = RangeIcons.Check,
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().imePadding(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + RangeSpace.s4),
        ) {
            item(key = "hero") {
                LiftTitle(
                    stringResource(R.string.summary_title),
                    format.labelled(format.name(workout), pluralStringResource(R.plurals.summary_week, weekWorkouts, weekWorkouts)),
                    modifier = Modifier.padding(bottom = RangeSpace.s6),
                )
            }
            item(key = "stats") {
                StatsCard(
                    listOf(
                        Stat(stringResource(R.string.stat_duration), format.duration(workout.startedAt, workout.finishedAt ?: now)),
                        Stat(stringResource(R.string.stat_sets), log.doneSets.size.toString()),
                        Stat(stringResource(R.string.stat_volume), format.volume(log.volume)),
                    ),
                )
            }
            item(key = "times") { Times(workout.startedAt, workout.finishedAt ?: now, today, format, onTimes) }
            if (state.records.isNotEmpty()) {
                item(key = "records header") { RangeSectionHeader(stringResource(R.string.summary_records)) }
                itemsIndexed(state.records, key = { _, it -> "record ${it.exercise.id} ${it.metric}" }) { index, record ->
                    RecordRow(record, format, Modifier.rangeCardItem(index, state.records.size, 52.dp))
                }
            }
            item(key = "notes") {
                RangeSectionHeader(stringResource(R.string.workout_notes))
                NotesField(notes)
            }
            item(key = "template") {
                TemplateChoice(state, log, format, updated, onSave = { saving = true }, onUpdate = {
                    onUpdateTemplate(it)
                    updated = true
                })
            }
        }
    }

    if (saving) {
        NameSheet(
            placeholder = stringResource(R.string.workout_default_name),
            saveLabel = stringResource(R.string.template_save),
            onSave = onSaveTemplate,
            onDismiss = { saving = false },
            initial = format.name(workout),
            autoFocus = !initiallySaving,
        )
    }
}

/** The workout's notes, written straight onto a card. */
@Composable
private fun NotesField(notes: TextFieldState) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        state = notes,
        modifier = Modifier.liftCard().padding(RangeSpace.s4),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 3),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        decorator = { field ->
            if (notes.text.isEmpty()) {
                Text(stringResource(R.string.workout_notes_placeholder), style = MaterialTheme.typography.bodyLarge, color = colors.outline)
            }
            field()
        },
    )
}

/** Save the workout as a template, or bring the template it came from up to date with it; once done, says so. */
@Composable
private fun TemplateChoice(state: SummaryState, log: WorkoutLog, format: LiftFormat, updated: Boolean, onSave: () -> Unit, onUpdate: (Long) -> Unit) {
    val template = state.template
    val choice = when {
        template == null -> TemplateChoiceState.Save
        template.matches(log) -> TemplateChoiceState.Done
        else -> TemplateChoiceState.Update
    }
    AnimatedContent(choice, Modifier.padding(top = RangeSpace.s3), transitionSpec = { RangeMotion.swap() }, label = "templateChoice") { shown ->
        Row(
            Modifier
                .liftCard()
                .then(
                    when (shown) {
                        TemplateChoiceState.Save -> Modifier.clickable(role = Role.Button, onClick = onSave)
                        TemplateChoiceState.Update -> Modifier.clickable(role = Role.Button) { template?.let { onUpdate(it.template.id) } }
                        TemplateChoiceState.Done -> Modifier
                    },
                )
                .heightIn(min = 56.dp)
                .padding(horizontal = RangeSpace.s4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val colors = MaterialTheme.colorScheme
            when (shown) {
                TemplateChoiceState.Done -> {
                    Icon(RangeIcons.CheckCircle, contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp))
                    Text(stringResource(if (updated) R.string.template_updated else R.string.template_saved), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                }
                else -> {
                    Icon(if (shown == TemplateChoiceState.Save) RangeIcons.BookmarkAdd else RangeIcons.Bookmarks, contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp))
                    Text(
                        if (shown == TemplateChoiceState.Save) {
                            stringResource(R.string.template_save)
                        } else {
                            stringResource(R.string.template_update, template?.template?.name?.ifEmpty { format.name(log.workout) }.orEmpty())
                        },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private enum class TemplateChoiceState { Save, Update, Done }

/** "Bench press · Estimated 1RM, was 98 kg" and the new record. */
@Composable
private fun RecordRow(record: Record, format: LiftFormat, modifier: Modifier = Modifier) {
    val was = record.previous?.let { stringResource(R.string.summary_records_was, format.metric(record.metric, it)) }
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = RangeSpace.s4, vertical = RangeSpace.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(RangeIcons.EmojiEvents, contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f).padding(start = 14.dp, end = RangeSpace.s3)) {
            Text(format.name(record.exercise), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(stringResource(record.metric.title), was).joinToString(", "),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(format.metric(record.metric, record.value), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
    }
}

enum class TimeField { StartDate, StartTime, EndDate, EndTime }

/**
 * When the workout started and ended, each day and time a button that opens a picker. Moving one
 * past the other takes the other along, keeping the workout's length.
 */
@Composable
private fun Times(startedAt: Instant, finishedAt: Instant, today: LocalDate, format: LiftFormat, onTimes: (Instant, Instant) -> Unit) {
    var picking by rememberSaveable { mutableStateOf<TimeField?>(null) }
    val length = Duration.between(startedAt, finishedAt)
    val start = startedAt.atZone(format.zone)
    val end = finishedAt.atZone(format.zone)
    fun newStart(at: ZonedDateTime) = at.toInstant().let { onTimes(it, if (it > finishedAt) it + length else finishedAt) }
    fun newEnd(at: ZonedDateTime) = at.toInstant().let { onTimes(if (it < startedAt) it - length else startedAt, it) }

    RangeCard(Modifier.padding(top = RangeSpace.s3)) {
        TimeRow(RangeIcons.PlayArrow, stringResource(R.string.summary_started), format.day(startedAt, today), format.time(startedAt), { picking = TimeField.StartDate }, { picking = TimeField.StartTime })
        RangeCardDivider(inset = 52.dp)
        TimeRow(RangeIcons.CheckCircle, stringResource(R.string.summary_ended), format.day(finishedAt, today), format.time(finishedAt), { picking = TimeField.EndDate }, { picking = TimeField.EndTime })
    }

    val close = { picking = null }
    when (picking) {
        TimeField.StartDate, TimeField.EndDate -> {
            val at = if (picking == TimeField.StartDate) start else end
            RangeDatePickerDialog(
                initial = at.toLocalDate(),
                locale = format.locale,
                confirmText = stringResource(R.string.dialog_ok),
                dismissText = stringResource(R.string.dialog_cancel),
                onConfirm = { date ->
                    val moved = at.with(date)
                    if (picking == TimeField.StartDate) newStart(moved) else newEnd(moved)
                    close()
                },
                onDismiss = close,
                last = today,
            )
        }
        TimeField.StartTime, TimeField.EndTime -> {
            val isStart = picking == TimeField.StartTime
            val at = if (isStart) start else end
            RangeTimePickerDialog(
                initial = at.toLocalTime(),
                title = stringResource(if (isStart) R.string.summary_started else R.string.summary_ended),
                confirmText = stringResource(R.string.dialog_ok),
                dismissText = stringResource(R.string.dialog_cancel),
                onConfirm = { time ->
                    val moved = at.with(time)
                    if (isStart) newStart(moved) else newEnd(moved)
                    close()
                },
                onDismiss = close,
            )
        }
        null -> Unit
    }
}

/** When the workout started or ended: its day and time, each a field that opens a picker. */
@Composable
private fun TimeRow(icon: ImageVector, label: String, day: String, time: String, onDay: () -> Unit, onTime: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = RangeSpace.s4, end = RangeSpace.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Text(
            label,
            modifier = Modifier.weight(1f).padding(start = 14.dp),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        TimeField(day, onDay)
        TimeField(time, onTime)
    }
}

/** A day or time in a raised grey field, opening its picker. */
@Composable
private fun TimeField(text: String, onClick: () -> Unit) {
    AnimatedContent(text, transitionSpec = { RangeMotion.roll(up = true) { it / 3 } using SizeTransform(clip = false) }, label = "timeField") { shown ->
        Text(
            shown,
            modifier = Modifier
                .padding(horizontal = 2.dp)
                .heightIn(min = 44.dp)
                .padding(vertical = 4.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            maxLines = 1,
        )
    }
}
