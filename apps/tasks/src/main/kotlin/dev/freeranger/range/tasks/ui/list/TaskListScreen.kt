package dev.freeranger.range.tasks.ui.list

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.freeranger.range.tasks.LocalAppContainer
import dev.freeranger.range.tasks.R
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.ui.common.TaskFormat
import dev.freeranger.range.tasks.ui.common.rememberNow
import dev.freeranger.range.tasks.ui.common.rememberTaskFormat
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeCheckbox
import dev.freeranger.range.ui.components.RangeDatePickerDialog
import dev.freeranger.range.ui.components.RangeDayPager
import dev.freeranger.range.ui.components.RangeDays
import dev.freeranger.range.ui.components.RangeFloatingButton
import dev.freeranger.range.ui.components.RangeSectionHeader
import dev.freeranger.range.ui.components.RangeWeekStrip
import dev.freeranger.range.ui.components.rangeCardItem
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeMotion.rollBy
import dev.freeranger.range.ui.theme.RangeSpace
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

/**
 * [deleting] is a task just deleted from its page, to delete here so the snackbar can offer Undo;
 * [onDeleted] says it's done. [showDay] is a day picked on a task's page, to go to; [onDayShown] says it's done.
 */
@Composable
fun TaskListRoute(
    onOpenTask: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    deleting: Long? = null,
    onDeleted: () -> Unit = {},
    showDay: LocalDate? = null,
    onDayShown: () -> Unit = {},
) {
    val container = LocalAppContainer.current
    val viewModel = viewModel { TaskListViewModel(container.repository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalContext.current.resources
    val now = rememberNow()

    // At launch and each midnight: a repeat left part done moves on to its new day.
    LaunchedEffect(now.toLocalDate()) { viewModel.leaveGoneDays() }

    // Every tick gets an Undo, as in Google Tasks: the one way to take back any tick.
    LaunchedEffect(viewModel) {
        viewModel.ticked.collect { ticked ->
            val (before, after) = ticked
            val message = if (after.doneCount > before.doneCount && after.doneCount < after.steps) {
                resources.getString(R.string.snackbar_progress, after.title, after.doneCount, after.steps)
            } else {
                resources.getString(R.string.snackbar_done, after.title)
            }
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, actionLabel = resources.getString(R.string.snackbar_undo), duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.undo(ticked)
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.deleted.collect { deleted ->
            snackbar.currentSnackbarData?.dismiss()
            val message = resources.getString(R.string.snackbar_deleted, deleted.task.title)
            val result = snackbar.showSnackbar(message, actionLabel = resources.getString(R.string.snackbar_undo), duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(deleted)
        }
    }
    LaunchedEffect(deleting) {
        if (deleting == null) return@LaunchedEffect
        viewModel.delete(deleting)
        onDeleted()
    }

    TaskListScreen(
        state = state,
        now = now,
        snackbar = snackbar,
        showDay = showDay,
        onDayShown = onDayShown,
        actions = TaskListActions(
            add = viewModel::add,
            check = viewModel::check,
            reopen = viewModel::reopen,
            open = onOpenTask,
            openSettings = onOpenSettings,
        ),
    )
}

/** Everything the list can ask for, so the screen takes one parameter instead of six. */
data class TaskListActions(
    val add: (title: String, details: String, schedule: Schedule?) -> Unit = { _, _, _ -> },
    /**
     * Ticks off once; from a past day's page, for that [day]. A tick that [finishes] the task waits
     * a moment, so its row can show it before moving on.
     */
    val check: (id: Long, day: LocalDate?, finishes: Boolean) -> Unit = { _, _, _ -> },
    val reopen: (id: Long) -> Unit = {},
    val open: (id: Long) -> Unit = {},
    val openSettings: () -> Unit = {},
)

/**
 * The task list for one day at a time: today by default, with a week strip above and the list
 * swiped sideways a day at a time. Today shows overdue, today's and undated tasks; later days
 * show what falls on them; earlier days show what was ticked off on them, and what was missed,
 * which can still be ticked off for that day.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskListScreen(
    state: TaskListState,
    now: LocalDateTime,
    actions: TaskListActions,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    showDay: LocalDate? = null,
    onDayShown: () -> Unit = {},
    initiallySelected: LocalDate? = null,
    initiallyAdding: Boolean = false,
    initiallyShowingCompleted: Boolean = false,
) {
    val format = rememberTaskFormat()
    val today = now.toLocalDate()
    // Null means "today", so the list moves on by itself at midnight.
    var picked by rememberSaveable { mutableStateOf(initiallySelected) }
    val day = picked?.takeIf { it != today } ?: today
    val select = { date: LocalDate -> picked = date.coerceIn(RangeDays.first, RangeDays.last).takeIf { it != today } }
    LaunchedEffect(showDay) {
        if (showDay == null) return@LaunchedEffect
        select(showDay)
        onDayShown()
    }
    var adding by rememberSaveable { mutableStateOf(initiallyAdding) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var showCompleted by rememberSaveable { mutableStateOf(initiallyShowingCompleted) }

    // The selected week and the ones either side, which show while swiping.
    val week = day.with(TemporalAdjusters.previousOrSame(format.firstDayOfWeek))
    val marked = remember(state.tasks, state.completions, today, week) {
        markedDays(state.tasks, state.completions, today, from = week.minusWeeks(1), until = week.plusWeeks(2))
    }

    BackHandler(enabled = day != today) { picked = null }

    // The + button folds to its icon while the list scrolls on, and opens again going back up.
    var buttonExpanded by remember { mutableStateOf(true) }
    val scrolling = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -1f) buttonExpanded = false else if (available.y > 1f) buttonExpanded = true
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(day) { buttonExpanded = true }

    val colors = MaterialTheme.colorScheme
    // A surface, so text on the page takes the theme's colour.
    Surface(modifier.fillMaxSize(), color = colors.background) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().height(48.dp).padding(horizontal = RangeSpace.s1),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                AnimatedVisibility(day != today, enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
                    TextButton(onClick = { picked = null }) { Text(stringResource(R.string.date_today)) }
                }
                IconButton(onClick = { pickingDate = true }) {
                    Icon(RangeIcons.CalendarMonth, contentDescription = stringResource(R.string.action_go_to_date))
                }
                IconButton(onClick = actions.openSettings) {
                    Icon(RangeIcons.Settings, contentDescription = stringResource(R.string.settings_title))
                }
            }
            // The day's name rolls up to a later day and down to an earlier one.
            AnimatedContent(day, transitionSpec = { rollBy() using SizeTransform(clip = false) }, label = "dayTitle") { shown ->
                Column {
                    Text(
                        if (shown == today) stringResource(R.string.date_today) else format.day(shown, today),
                        modifier = Modifier.padding(horizontal = RangeSpace.s4 + 2.dp).semantics { heading() },
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    Text(
                        format.header(shown),
                        modifier = Modifier.padding(horizontal = RangeSpace.s4 + 2.dp).padding(top = 2.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            RangeWeekStrip(
                selected = day,
                today = today,
                firstDayOfWeek = format.firstDayOfWeek,
                onSelect = select,
                label = { format.weekdayShort(it) },
                describe = { format.header(it) },
                marked = { it in marked },
                modifier = Modifier.padding(top = RangeSpace.s4, bottom = RangeSpace.s1),
            )
            RangeDayPager(selected = day, onSelect = select, modifier = Modifier.fillMaxSize().nestedScroll(scrolling)) { page ->
                val view = remember(state.tasks, state.completions, page, today) { dayView(state.tasks, state.completions, page, today) }
                DayList(
                    day = page,
                    view = view,
                    state = state,
                    now = now,
                    format = format,
                    actions = actions,
                    showCompleted = showCompleted,
                    onToggleCompleted = { showCompleted = !showCompleted },
                    // Leaves room for the + button over the end of the list.
                    contentPadding = PaddingValues(bottom = 112.dp),
                )
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = RangeSpace.s4),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SnackbarHost(snackbar)
            RangeFloatingButton(RangeIcons.Add, stringResource(R.string.tasks_add), onClick = { adding = true }, expanded = buttonExpanded)
        }
    }
    }

    if (adding) {
        NewTaskSheet(
            today = today,
            // Added on another day's page, it's for that day: a gone day's can then be ticked off there.
            initialDate = day.takeIf { it != today },
            onSave = actions.add,
            onDismiss = { adding = false },
            autoFocus = !initiallyAdding,
        )
    }

    if (pickingDate) {
        RangeDatePickerDialog(
            initial = day,
            locale = format.locale,
            confirmText = stringResource(R.string.dialog_ok),
            dismissText = stringResource(R.string.dialog_cancel),
            onConfirm = {
                select(it)
                pickingDate = false
            },
            onDismiss = { pickingDate = false },
        )
    }
}

/** One day's page of the list. */
@Composable
private fun DayList(
    day: LocalDate,
    view: DayView,
    state: TaskListState,
    now: LocalDateTime,
    format: TaskFormat,
    actions: TaskListActions,
    showCompleted: Boolean,
    onToggleCompleted: () -> Unit,
    contentPadding: PaddingValues,
) {
    val today = now.toLocalDate()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        val empty = if (day < today) view.completed.isEmpty() && view.missed.isEmpty() else !view.hasOpenTasks
        if (state.loaded && empty) {
            item(key = "empty") {
                val message = when {
                    day < today -> R.string.day_empty_past
                    day != today -> R.string.day_empty
                    state.tasks.isEmpty() -> R.string.tasks_empty
                    view.completed.isNotEmpty() -> R.string.tasks_all_done
                    else -> R.string.day_empty_today
                }
                Text(
                    text = stringResource(message),
                    modifier = animated().padding(horizontal = RangeSpace.gutter, vertical = RangeSpace.s6),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        section("overdue", R.string.section_overdue, view.overdue, overdue = true) { task, itemModifier ->
            TaskRow(task, done = false, now, format, actions, overdueText = format.due(task, today), modifier = itemModifier)
        }
        section("today", R.string.section_today, view.due.takeIf { day == today }.orEmpty()) { task, itemModifier ->
            TaskRow(task, done = false, now, format, actions, modifier = itemModifier)
        }
        if (day > today) {
            item(key = "later-gap") { Spacer(Modifier.height(RangeSpace.s4)) }
            itemsIndexed(view.due, key = { _, task -> task.id }) { index, task ->
                // A repeat on a later day than the one the task is on is a preview: shown, not tickable.
                val preview = task.dueDate != day
                TaskRow(task, done = false, now, format, actions, preview = preview, modifier = animated().rangeCardItem(index, view.due.size, ROW_TEXT_INSET))
            }
        }
        section("anytime", R.string.section_anytime, view.anytime) { task, itemModifier ->
            TaskRow(task, done = false, now, format, actions, modifier = itemModifier)
        }
        section("missed", R.string.section_missed, view.missed) { task, itemModifier ->
            TaskRow(
                task,
                done = false,
                now,
                format,
                actions,
                missedOn = day,
                missedTicks = view.missedTicks[task.id] ?: 0,
                modifier = itemModifier,
            )
        }
        if (day < today) {
            // History: nothing else is listed on a past day, so there's nothing to fold it away from.
            section("completed", R.string.section_completed, view.completed) { task, itemModifier ->
                TaskRow(task, done = true, now, format, actions, history = true, modifier = itemModifier)
            }
        } else if (view.completed.isNotEmpty()) {
            item(key = "completed-header") {
                CompletedHeader(
                    count = view.completed.size,
                    expanded = showCompleted,
                    onToggle = onToggleCompleted,
                    modifier = animated(),
                )
            }
            if (showCompleted) {
                itemsIndexed(view.completed, key = { _, task -> task.id }) { index, task ->
                    TaskRow(task, done = true, now, format, actions, modifier = animated().rangeCardItem(index, view.completed.size, ROW_TEXT_INSET))
                }
            }
        }
    }
}

/** How rows come, go and make room: springs, so the list settles rather than snaps. */
private fun LazyItemScope.animated(): Modifier =
    Modifier.animateItem(fadeInSpec = tween(220, delayMillis = 60), placementSpec = RangeMotion.placement, fadeOutSpec = tween(160))

/** Where a row's text starts, for the hairlines between rows. */
private val ROW_TEXT_INSET = 57.dp

/** A titled card of tasks; left out entirely when empty. */
private fun LazyListScope.section(
    key: String,
    title: Int,
    tasks: List<Task>,
    overdue: Boolean = false,
    row: @Composable (Task, Modifier) -> Unit,
) {
    if (tasks.isEmpty()) return
    item(key = "section-$key") {
        RangeSectionHeader(
            stringResource(title),
            modifier = animated(),
            color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    itemsIndexed(tasks, key = { _, task -> task.id }) { index, task ->
        row(task, animated().rangeCardItem(index, tasks.size, ROW_TEXT_INSET))
    }
}

/**
 * One task: its checkbox, title and a line under it, and on the right when it's next due. [done]
 * rows sit under Completed and untick on tap. On open rows the box ticks off once; a task due
 * several times a day fills a slice per tick and is done after the last. A repeating task on a
 * day that hasn't come yet can't be ticked, and neither can a [preview] of one of its later
 * repeats. A [history] row, on a past day, is read-only. A row [missedOn] a past day ticks off
 * for that day, and shows the [missedTicks] it got if it went by part done. [overdueText] says
 * when an overdue task was due.
 */
@Composable
private fun TaskRow(
    task: Task,
    done: Boolean,
    now: LocalDateTime,
    format: TaskFormat,
    actions: TaskListActions,
    modifier: Modifier = Modifier,
    overdueText: String? = null,
    preview: Boolean = false,
    history: Boolean = false,
    missedOn: LocalDate? = null,
    missedTicks: Int = 0,
) {
    val today = now.toLocalDate()
    val canCheck = missedOn != null || (!preview && task.canCheck(today))
    val colors = MaterialTheme.colorScheme
    // A missed day's ticks are its own: the task's count is for the day it's on now.
    val doneCount = when {
        preview -> 0
        missedOn != null && task.dueDate != missedOn -> missedTicks
        else -> task.doneCount
    }
    val underway = !done && task.steps > 1 && doneCount > 0
    val line = when {
        // A repeating task done for today: say when it's next due.
        done && !history && !task.isCompleted && task.dueDate != null ->
            stringResource(R.string.tasks_next, format.moment(task.dueDate, task.times.firstOrNull(), today))
        done -> null
        else -> listOfNotNull(
            stringResource(R.string.detail_progress, doneCount, task.steps).takeIf { underway },
            task.details.takeIf { it.isNotBlank() },
        ).joinToString(" · ").ifEmpty { null }
    }
    // The next time it's due, or when it was due if overdue.
    val due = when {
        done -> null
        overdueText != null -> overdueText
        task.times.isNotEmpty() -> format.time(task.times[doneCount.coerceIn(0, task.times.lastIndex)])
        else -> null
    }
    val late = !preview && missedOn == null && task.isOverdue(now)
    // A tick that finishes the task shows here at once, and the row stays put while the box
    // fills before the task moves on; a new state from the data starts over.
    var finishing by remember(task.id, task.doneCount, task.dueDate, done) { mutableStateOf(false) }
    val finishes = (missedOn != null && task.dueDate != missedOn) || doneCount + 1 >= task.steps
    val shownDone = done || finishing

    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { actions.open(task.id) }
            .padding(start = 3.dp, end = RangeSpace.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RangeCheckbox(
            checked = shownDone,
            onCheckedChange = {
                when {
                    done -> actions.reopen(task.id)
                    !finishing -> {
                        finishing = finishes
                        actions.check(task.id, missedOn, finishes)
                    }
                }
            },
            contentDescription = stringResource(if (done) R.string.tasks_reopen else R.string.tasks_complete, task.title),
            enabled = !history && (done || canCheck),
            steps = task.steps,
            stepsDone = if (shownDone) task.steps else doneCount,
        )
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f).padding(vertical = RangeSpace.s2)) {
            val titleColor by animateColorAsState(if (shownDone || preview) colors.onSurfaceVariant else colors.onSurface, label = "rowTitle")
            Text(
                task.title,
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor,
                textDecoration = if (shownDone) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (line != null) {
                Text(line, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!done && (due != null || task.repeat != null)) {
            Row(
                Modifier.padding(start = RangeSpace.s3),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val color = if (late) colors.error else colors.onSurfaceVariant
                if (task.repeat != null) Icon(RangeIcons.Repeat, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
                if (due != null) Text(due, style = MaterialTheme.typography.bodyMedium, color = color, maxLines = 1)
            }
        }
    }
}

@Composable
private fun CompletedHeader(count: Int, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, RangeMotion.slide(), label = "chevron")
    val state = stringResource(if (expanded) R.string.state_expanded else R.string.state_collapsed)
    Row(
        modifier
            .padding(horizontal = RangeCardMargin)
            .padding(top = RangeSpace.s4)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onToggle)
            .padding(horizontal = RangeSpace.s1 + 2.dp, vertical = RangeSpace.s2)
            .semantics(mergeDescendants = true) {
                heading()
                stateDescription = state
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(R.string.tasks_completed_section, count),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Icon(
            RangeIcons.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = rotation },
        )
    }
}
