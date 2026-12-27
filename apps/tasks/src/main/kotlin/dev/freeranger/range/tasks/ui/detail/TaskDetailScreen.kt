package dev.freeranger.range.tasks.ui.detail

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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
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
import dev.freeranger.range.tasks.LocalAllDayReminder
import dev.freeranger.range.tasks.R
import dev.freeranger.range.tasks.data.Completion
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.data.editableSchedule
import dev.freeranger.range.tasks.ui.common.TaskFormat
import dev.freeranger.range.tasks.ui.common.rememberNotificationPermissionRequest
import dev.freeranger.range.tasks.ui.common.rememberNow
import dev.freeranger.range.tasks.ui.common.rememberTaskFormat
import dev.freeranger.range.tasks.ui.schedule.DateSheet
import dev.freeranger.range.tasks.ui.schedule.OpenSheet
import dev.freeranger.range.tasks.ui.schedule.ReminderSheet
import dev.freeranger.range.tasks.ui.schedule.RepeatSheet
import dev.freeranger.range.ui.components.RangeCard
import dev.freeranger.range.ui.components.RangeCardDivider
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeMainButton
import dev.freeranger.range.ui.components.RangePropertyRow
import dev.freeranger.range.ui.components.RangeTopBar
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeMotion.rollBy
import dev.freeranger.range.ui.theme.RangeSpace
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop

@Composable
fun TaskDetailRoute(id: Long, onBack: () -> Unit, onOpenHistory: () -> Unit) {
    val container = LocalAppContainer.current
    val viewModel = viewModel(key = "task-$id") { TaskDetailViewModel(id, container.repository, container.undo, container.scope) }
    val task by viewModel.task.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val now = rememberNow()
    val usualTime = LocalAllDayReminder.current
    val askToNotify = rememberNotificationPermissionRequest()

    TaskDetailScreen(
        task = task ?: return,
        now = now,
        history = history,
        actions = TaskDetailActions(
            back = onBack,
            editText = viewModel::editText,
            setSchedule = { schedule ->
                viewModel.setSchedule(schedule)
                if (schedule?.willRemind(now, usualTime) == true) askToNotify()
            },
            check = { viewModel.check(onDayDone = onBack) },
            skip = { day -> viewModel.skip(day, onSkipped = onBack) },
            uncheck = viewModel::uncheck,
            reopen = viewModel::reopen,
            // The list behind offers Undo.
            delete = {
                viewModel.delete()
                onBack()
            },
            openHistory = onOpenHistory,
        ),
    )
}

/** Everything the task page can ask for. */
data class TaskDetailActions(
    val back: () -> Unit = {},
    val editText: (title: String, details: String) -> Unit = { _, _ -> },
    val setSchedule: (schedule: Schedule?) -> Unit = {},
    val check: () -> Unit = {},
    /** Leaves out the day a repeat is on. */
    val skip: (day: LocalDate) -> Unit = {},
    val uncheck: () -> Unit = {},
    val reopen: () -> Unit = {},
    val delete: () -> Unit = {},
    /** Opens a repeating task's history. */
    val openHistory: () -> Unit = {},
)

/**
 * A task's page, laid out like an inspector: the title and details are edited where they are,
 * saved shortly after typing stops and when leaving, and each property row opens its own sheet.
 * There is no separate edit mode. A repeating task gets a row opening its history once its
 * [history] of finished and part-done days has something to show. Mark done sits at the bottom.
 */
@OptIn(FlowPreview::class)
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
    val colors = MaterialTheme.colorScheme
    val title = rememberTextFieldState(task.title)
    val details = rememberTextFieldState(task.details)
    var open by rememberSaveable { mutableStateOf<OpenSheet?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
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
            RangeTopBar(
                onBack = actions.back,
                actions = {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(RangeIcons.MoreHoriz, contentDescription = stringResource(R.string.action_more))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            val skippable = task.dueDate?.takeIf { task.repeat != null && !task.isCompleted }
                            if (skippable != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.detail_skip, format.dayInline(skippable, today))) },
                                    leadingIcon = { Icon(RangeIcons.SkipNext, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        saveText()
                                        actions.skip(skippable)
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.detail_delete)) },
                                leadingIcon = { Icon(RangeIcons.Delete, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    saveText()
                                    actions.delete()
                                },
                            )
                        }
                    }
                },
                title = {},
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
                // Done ahead of time, a repeat's tick is still for the day it was for, unless it's counted from when it's done.
                val early = task.dueDate?.takeIf { !done && task.repeat?.afterDone == false && it > today }
                if (early != null) {
                    Text(
                        stringResource(R.string.detail_early, format.dayInline(early, today)),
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
                        RangeMainButton(
                            stringResource(R.string.detail_mark_done),
                            onClick = {
                                saveText()
                                actions.check()
                            },
                            icon = RangeIcons.Check,
                        )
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
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                decorator = { field ->
                    if (details.text.isEmpty()) {
                        Text(stringResource(R.string.new_task_details), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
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
                    task.dueDate?.let { format.day(it, today) } ?: stringResource(R.string.section_anytime),
                    // A repeat's day follows from its start and its rule, but one counted from when it's done can be moved.
                    onClick = { open = if (task.repeat?.afterDone == false) OpenSheet.Repeat else OpenSheet.Date },
                    valueColor = dueColor,
                )
                RangeCardDivider(inset = 52.dp)
                RangePropertyRow(
                    RangeIcons.Notifications,
                    stringResource(R.string.property_reminder),
                    reminderText(task, now, format),
                    onClick = { open = OpenSheet.Reminder },
                )
                RangeCardDivider(inset = 52.dp)
                RangePropertyRow(
                    RangeIcons.Repeat,
                    stringResource(R.string.property_repeat),
                    task.repeat?.let { format.repeat(it, today) } ?: stringResource(R.string.property_never),
                    onClick = { open = OpenSheet.Repeat },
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
                HistoryRow(task, history, today, format, onClick = actions.openHistory)
            }
            Spacer(Modifier.height(RangeSpace.s4))
        }
    }

    val close = { open = null }
    when (open) {
        OpenSheet.Date -> DateSheet(
            stringResource(R.string.property_date),
            task.dueDate,
            today,
            onPick = { day -> if (day != task.dueDate) actions.setSchedule(task.schedule?.copy(date = day) ?: Schedule(day)) },
            onDismiss = close,
            onAnytime = { if (task.dueDate != null) actions.setSchedule(null) },
            canBeAnytime = task.repeat == null,
        )
        OpenSheet.Reminder -> ReminderSheet(task.editableSchedule, now, onDone = actions.setSchedule, onDismiss = close)
        OpenSheet.Repeat -> RepeatSheet(task.editableSchedule, task.dueDate, today, onDone = actions.setSchedule, onDismiss = close, occurrence = task.occurrence)
        null -> Unit
    }
}

/** When the task reminds: its times, or the usual one from Settings unless that had already gone by when the task was made for the day. */
@Composable
private fun reminderText(task: Task, now: LocalDateTime, format: TaskFormat): String {
    val usualTime = LocalAllDayReminder.current
    val none = stringResource(R.string.property_none)
    val day = task.dueDate ?: return none
    if (!task.remind) return none
    if (task.times.isNotEmpty()) return task.times.joinToString(", ", transform = format::time)
    val reminded = day.atTime(usualTime).atZone(ZoneId.systemDefault()).toInstant() > task.createdAt
    return if (reminded || task.nextReminder(now, usualTime) != null) format.time(usualTime) else none
}
