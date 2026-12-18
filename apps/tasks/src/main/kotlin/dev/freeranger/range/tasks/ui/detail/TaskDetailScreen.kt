package dev.freeranger.range.tasks.ui.detail

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.freeranger.range.tasks.LocalAppContainer
import dev.freeranger.range.tasks.R
import dev.freeranger.range.tasks.data.Completion
import dev.freeranger.range.tasks.data.RepeatEnd
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.data.daysBy
import dev.freeranger.range.tasks.data.editableSchedule
import dev.freeranger.range.tasks.data.isPastEnd
import dev.freeranger.range.tasks.data.rescheduled
import dev.freeranger.range.tasks.ui.common.rememberNotificationPermissionRequest
import dev.freeranger.range.tasks.ui.common.rememberNow
import dev.freeranger.range.tasks.ui.common.rememberTaskFormat
import dev.freeranger.range.tasks.ui.schedule.ScheduleSheet
import dev.freeranger.range.ui.components.RangeCard
import dev.freeranger.range.ui.components.RangeCardDivider
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeMainButton
import dev.freeranger.range.ui.components.RangePropertyRow
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeMotion.rollBy
import dev.freeranger.range.ui.theme.RangeSpace
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop

@Composable
fun TaskDetailRoute(id: Long, onBack: () -> Unit, onDelete: () -> Unit, onOpenHistory: () -> Unit) {
    val container = LocalAppContainer.current
    val viewModel = viewModel(key = "task-$id") { TaskDetailViewModel(id, container.repository, container.scope) }
    val task by viewModel.task.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()

    TaskDetailScreen(
        task = task ?: return,
        now = rememberNow(),
        history = history,
        actions = TaskDetailActions(
            back = onBack,
            editText = viewModel::editText,
            setSchedule = viewModel::setSchedule,
            check = { viewModel.check(onDayDone = onBack) },
            uncheck = viewModel::uncheck,
            reopen = viewModel::reopen,
            // The list behind deletes it, so its snackbar can offer Undo.
            delete = onDelete,
            openHistory = onOpenHistory,
        ),
    )
}

/** Everything the task page can ask for. */
data class TaskDetailActions(
    val back: () -> Unit = {},
    val editText: (title: String, details: String) -> Unit = { _, _ -> },
    /** [endNow] ends a repeat whose new end is already behind it, rather than after the day it's on. */
    val setSchedule: (schedule: Schedule?, endNow: Boolean) -> Unit = { _, _ -> },
    val check: () -> Unit = {},
    val uncheck: () -> Unit = {},
    val reopen: () -> Unit = {},
    val delete: () -> Unit = {},
    /** Opens a repeating task's history. */
    val openHistory: () -> Unit = {},
)

/**
 * A task's page, laid out like an inspector: the title and details are edited where they are,
 * saved shortly after typing stops and when leaving, and each property row opens the schedule
 * sheet. There is no separate edit mode. A repeating task gets a row opening its history once its
 * [history] of finished and part-done days has something to show. Mark done sits at the bottom.
 */
@OptIn(ExperimentalMaterial3Api::class, FlowPreview::class)
@Composable
fun TaskDetailScreen(
    task: Task,
    now: LocalDateTime,
    actions: TaskDetailActions,
    modifier: Modifier = Modifier,
    history: List<Completion> = emptyList(),
) {
    val format = rememberTaskFormat()
    val today = now.toLocalDate()
    val done = task.isDone(today)
    val canCheck = task.canCheck(today)
    val colors = MaterialTheme.colorScheme
    val title = rememberTextFieldState(task.title)
    val details = rememberTextFieldState(task.details)
    var editingSchedule by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    // A schedule whose end is already behind the task, while asking what to do about it.
    var pastEnd by remember { mutableStateOf<Schedule?>(null) }
    val requestNotifications = rememberNotificationPermissionRequest()
    val focus = LocalFocusManager.current

    // Typing saves once it pauses, and whatever is left when the page goes. A blank title isn't saved.
    val currentTask by rememberUpdatedState(task)
    val currentActions by rememberUpdatedState(actions)
    val saveText = {
        val newTitle = title.text.toString().trim()
        val newDetails = details.text.toString()
        if (newTitle.isNotEmpty() && (newTitle != currentTask.title || newDetails != currentTask.details)) {
            currentActions.editText(newTitle, newDetails)
        }
    }
    LaunchedEffect(title, details) {
        snapshotFlow { title.text.toString() to details.text.toString() }.drop(1).debounce(600).collect { saveText() }
    }
    DisposableEffect(Unit) { onDispose { saveText() } }

    Scaffold(
        modifier = modifier,
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {},
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                navigationIcon = {
                    IconButton(onClick = actions.back) { Icon(RangeIcons.ArrowBack, contentDescription = stringResource(R.string.action_back)) }
                },
                actions = {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(RangeIcons.MoreHoriz, contentDescription = stringResource(R.string.action_more))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.detail_delete)) },
                                leadingIcon = { Icon(RangeIcons.Delete, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    actions.delete()
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = RangeCardMargin, vertical = RangeSpace.s4),
                verticalArrangement = Arrangement.spacedBy(RangeSpace.s2),
            ) {
                val lockedUntil = task.dueDate?.takeIf { !done && !canCheck }
                if (lockedUntil != null) {
                    Text(
                        stringResource(R.string.detail_locked, format.day(lockedUntil, today)),
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                AnimatedContent(done, transitionSpec = { RangeMotion.swap() }, label = "mainButton") { isDone ->
                    if (isDone) {
                        RangeMainButton(stringResource(R.string.detail_mark_not_done), onClick = actions.reopen, outlined = true)
                    } else {
                        RangeMainButton(stringResource(R.string.detail_mark_done), onClick = actions.check, icon = RangeIcons.Check, enabled = canCheck)
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState()),
        ) {
            val textPadding = Modifier.fillMaxWidth().padding(horizontal = RangeSpace.s4 + 2.dp)
            val titleColor by animateColorAsState(if (done) colors.onSurfaceVariant else colors.onSurface, label = "titleColor")
            BasicTextField(
                state = title,
                modifier = textPadding.padding(top = RangeSpace.s1),
                textStyle = MaterialTheme.typography.headlineMedium.copy(
                    color = titleColor,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                ),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                onKeyboardAction = { focus.clearFocus() },
                lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
            )
            BasicTextField(
                state = details,
                modifier = textPadding.padding(top = RangeSpace.s2),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurfaceVariant),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                decorator = { field ->
                    if (details.text.isEmpty()) {
                        Text(stringResource(R.string.new_task_details), style = MaterialTheme.typography.bodyLarge, color = colors.outline)
                    }
                    field()
                },
            )
            Spacer(Modifier.height(RangeSpace.s6))
            RangeCard {
                val dueColor = if (task.isOverdue(now)) colors.error else colors.onSurfaceVariant
                RangePropertyRow(
                    RangeIcons.CalendarToday,
                    stringResource(R.string.property_date),
                    task.dueDate?.let { format.day(it, today) } ?: stringResource(R.string.detail_no_date),
                    onClick = { editingSchedule = true },
                    valueColor = dueColor,
                )
                RangeCardDivider(inset = 52.dp)
                RangePropertyRow(
                    RangeIcons.Schedule,
                    stringResource(R.string.property_time),
                    task.times.takeIf { it.isNotEmpty() }?.joinToString(", ", transform = format::time) ?: stringResource(R.string.property_none),
                    onClick = { editingSchedule = true },
                )
                RangeCardDivider(inset = 52.dp)
                RangePropertyRow(
                    RangeIcons.Repeat,
                    stringResource(R.string.schedule_repeat),
                    task.repeat?.let { format.repeat(it, today) } ?: stringResource(R.string.property_never),
                    onClick = { editingSchedule = true },
                )
            }
            AnimatedVisibility(
                task.steps > 1 && !done,
                enter = expandVertically(RangeMotion.grow()) + fadeIn(),
                exit = shrinkVertically(RangeMotion.grow()) + fadeOut(),
            ) {
              Column {
                Spacer(Modifier.height(RangeSpace.s3))
                RangeCard {
                    Column(Modifier.padding(start = RangeSpace.s4, end = RangeSpace.s2, top = RangeSpace.s1, bottom = RangeSpace.s4)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 44.dp)) {
                            AnimatedContent(task.doneCount, Modifier.weight(1f), transitionSpec = { rollBy() }, label = "progress") { count ->
                                Text(stringResource(R.string.detail_progress, count, task.steps), style = MaterialTheme.typography.bodyLarge)
                            }
                            if (task.doneCount > 0) {
                                TextButton(onClick = actions.uncheck) { Text(stringResource(R.string.snackbar_undo)) }
                            }
                        }
                        Row(Modifier.padding(end = RangeSpace.s2).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(task.steps) { step ->
                                // Each bar fills from the left as its tick comes in.
                                val fill by animateFloatAsState(if (step < task.doneCount) 1f else 0f, RangeMotion.grow(), label = "step")
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(colors.surfaceContainerHigh)
                                        .drawBehind { drawRect(colors.primary, size = size.copy(width = size.width * fill)) },
                                )
                            }
                        }
                    }
                }
              }
            }
            if (task.repeat != null) {
                Spacer(Modifier.height(RangeSpace.s3))
                HistoryRow(task, history, today, onClick = actions.openHistory)
            }
            Spacer(Modifier.height(RangeSpace.s4))
        }
    }

    if (editingSchedule) {
        ScheduleSheet(
            initial = task.editableSchedule,
            today = today,
            onDone = { schedule ->
                if (task.rescheduled(schedule, now).isPastEnd) pastEnd = schedule else actions.setSchedule(schedule, false)
                requestNotifications()
            },
            onDismiss = { editingSchedule = false },
            onClear = if (task.dueDate != null) {
                { actions.setSchedule(null, false) }
            } else {
                null
            },
        )
    }

    pastEnd?.let { schedule ->
        PastEndDialog(
            task = task.rescheduled(schedule, now),
            today = today,
            onLastDay = {
                actions.setSchedule(schedule, false)
                pastEnd = null
            },
            onEndNow = {
                actions.setSchedule(schedule, true)
                pastEnd = null
            },
            onDismiss = { pastEnd = null },
        )
    }
}

/**
 * Asks what to do when an edit puts a repeat's end behind the day it's on: end it now, or, if
 * that day is today, let today be its last. Cancel goes back to editing.
 */
@Composable
internal fun PastEndDialog(task: Task, today: LocalDate, onLastDay: () -> Unit, onEndNow: () -> Unit, onDismiss: () -> Unit) {
    val format = rememberTaskFormat()
    val repeat = task.repeat ?: return
    val text = when (val end = repeat.end) {
        is RepeatEnd.After -> pluralStringResource(R.plurals.edit_past_end_count, end.count, repeat.daysBy(today), end.count)
        is RepeatEnd.OnDate -> stringResource(R.string.edit_past_end_date, format.day(end.date, today))
        RepeatEnd.Never -> return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_past_end_title)) },
        text = { Text(text) },
        // Three buttons don't fit one row in every language, so they wrap rather than widen the dialog.
        confirmButton = {
            FlowRow(horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) }
                if (task.dueDate == today) {
                    TextButton(onClick = onLastDay) { Text(stringResource(R.string.edit_past_end_last_day)) }
                }
                TextButton(onClick = onEndNow) { Text(stringResource(R.string.edit_past_end_now)) }
            }
        },
    )
}
