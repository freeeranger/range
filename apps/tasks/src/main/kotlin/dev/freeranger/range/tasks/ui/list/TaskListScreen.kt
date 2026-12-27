package dev.freeranger.range.tasks.ui.list

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.freeranger.range.tasks.LocalAllDayReminder
import dev.freeranger.range.tasks.LocalAppContainer
import dev.freeranger.range.tasks.R
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.ui.common.AskToNotifyOnLaunch
import dev.freeranger.range.tasks.ui.common.OfferUndo
import dev.freeranger.range.tasks.ui.common.TaskFormat
import dev.freeranger.range.tasks.ui.common.rememberNotificationPermissionRequest
import dev.freeranger.range.tasks.ui.common.rememberNow
import dev.freeranger.range.tasks.ui.common.rememberTaskFormat
import dev.freeranger.range.ui.components.RangeBarTitle
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeCheckbox
import dev.freeranger.range.ui.components.RangeDayPager
import dev.freeranger.range.ui.components.RangeDays
import dev.freeranger.range.ui.components.RangeFloatingButton
import dev.freeranger.range.ui.components.RangeSectionHeader
import dev.freeranger.range.ui.components.RangeSnackbarHost
import dev.freeranger.range.ui.components.RangeTopBar
import dev.freeranger.range.ui.components.RangeWeekStrip
import dev.freeranger.range.ui.components.rangeCardItem
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeMotion.rollBy
import dev.freeranger.range.ui.theme.RangeSpace
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

/** [showDay] is a day picked in a task's history or among the upcoming ones, to go to; [onDayShown] says it's done. */
@Composable
fun TaskListRoute(
    onOpenTask: (Long) -> Unit,
    onOpenUpcoming: (LocalDate) -> Unit,
    onOpenSettings: () -> Unit,
    showDay: LocalDate? = null,
    onDayShown: () -> Unit = {},
) {
    val container = LocalAppContainer.current
    val viewModel = viewModel { TaskListViewModel(container.repository, container.undo) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val now = rememberNow()
    val usualTime = LocalAllDayReminder.current
    val askToNotify = rememberNotificationPermissionRequest()

    // At launch and each midnight: a repeat whose day is over moves on to its new one.
    LaunchedEffect(now.toLocalDate()) { viewModel.leaveGoneDays() }

    AskToNotifyOnLaunch(remember(state.tasks) { state.tasks.any { it.nextReminder(now, usualTime) != null } })

    OfferUndo(snackbar)

    TaskListScreen(
        state = state,
        now = now,
        snackbar = snackbar,
        showDay = showDay,
        onDayShown = onDayShown,
        actions = TaskListActions(
            add = { title, details, schedule ->
                viewModel.add(title, details, schedule)
                if (schedule?.willRemind(now, usualTime) == true) askToNotify()
            },
            check = viewModel::check,
            untick = viewModel::untick,
            skip = viewModel::skip,
            unskip = viewModel::unskip,
            open = onOpenTask,
            openUpcoming = onOpenUpcoming,
            openSettings = onOpenSettings,
        ),
    )
}

/** Everything the list can ask for, so the screen takes one parameter instead of five. */
data class TaskListActions(
    val add: (title: String, details: String, schedule: Schedule?) -> Unit = { _, _, _ -> },
    /**
     * Ticks off once; from a past day's page, for that [day]. A tick that [finishes] the task waits
     * a moment, so its row can show it before moving on.
     */
    val check: (id: Long, day: LocalDate?, finishes: Boolean) -> Unit = { _, _, _ -> },
    /** Takes back the last tick of a task finished on [day]. */
    val untick: (id: Long, day: LocalDate) -> Unit = { _, _ -> },
    /** Leaves out a repeat's missed day. */
    val skip: (id: Long, day: LocalDate) -> Unit = { _, _ -> },
    /** Puts a skipped day back. */
    val unskip: (id: Long, day: LocalDate) -> Unit = { _, _ -> },
    val open: (id: Long) -> Unit = {},
    /** Opens the coming days, on the month of the [day][LocalDate] on show. */
    val openUpcoming: (day: LocalDate) -> Unit = {},
    val openSettings: () -> Unit = {},
)

/**
 * The task list for one day at a time: today by default, with a week strip above and the list
 * swiped sideways a day at a time. Today shows overdue, today's and undated tasks; later days
 * show what falls on them; earlier days show what was ticked off on them, and what was missed,
 * which can still be ticked off for that day. The strip slides away while a long list scrolls on.
 */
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
    initiallyShowingDone: Boolean = false,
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
    val draft = rememberNewTaskDraft(day)
    var adding by rememberSaveable { mutableStateOf(initiallyAdding) }
    var showDone by rememberSaveable { mutableStateOf(initiallyShowingDone) }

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
    val strip = remember { FoldingStrip() }
    LaunchedEffect(day) {
        buttonExpanded = true
        strip.show()
    }

    // A surface, so text on the page takes the theme's colour.
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            Column(Modifier.fillMaxSize()) {
                RangeTopBar(
                    actions = {
                        AnimatedVisibility(day != today, enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
                            TextButton(onClick = { picked = null }) { Text(stringResource(R.string.date_today)) }
                        }
                        IconButton(onClick = { actions.openUpcoming(day) }) {
                            Icon(RangeIcons.CalendarMonth, contentDescription = stringResource(R.string.upcoming_title))
                        }
                        IconButton(onClick = actions.openSettings) {
                            Icon(RangeIcons.Settings, contentDescription = stringResource(R.string.settings_title))
                        }
                    },
                ) {
                    // The day's name rolls up to a later day and down to an earlier one.
                    AnimatedContent(day, transitionSpec = { rollBy() using SizeTransform(clip = false) }, label = "dayTitle") { shown ->
                        RangeBarTitle(format.dayTitle(shown, today), subtitle = format.daySubtitle(shown, today))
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
                    modifier = Modifier.folds(strip).padding(top = RangeSpace.s2, bottom = RangeSpace.s1),
                )
                RangeDayPager(selected = day, onSelect = select, modifier = Modifier.fillMaxSize().nestedScroll(scrolling).nestedScroll(strip)) { page ->
                    val view = remember(state.tasks, state.completions, page, today) { dayView(state.tasks, state.completions, page, today) }
                    val list = rememberLazyListState()
                    if (page == day) SideEffect { strip.list = list }
                    DayList(
                        day = page,
                        view = view,
                        state = state,
                        now = now,
                        format = format,
                        actions = actions,
                        showDone = showDone,
                        onToggleDone = { showDone = !showDone },
                        listState = list,
                    )
                }
            }
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = RangeSpace.s4),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RangeSnackbarHost(snackbar)
                RangeFloatingButton(
                    RangeIcons.Add,
                    stringResource(R.string.tasks_add),
                    onClick = {
                        // On another day's page it's for that day: a gone day's can then be ticked off there.
                        draft.open(day)
                        adding = true
                    },
                    expanded = buttonExpanded,
                )
            }
        }
    }

    if (adding) NewTaskSheet(draft, now, onSave = actions.add, onDismiss = { adding = false }, autoFocus = !initiallyAdding)
}

/**
 * Folds the week strip away under the bar as the list scrolls on, and brings it back as soon as
 * the list is scrolled back. Only a list too long for the screen folds it: a short one has no
 * use for the room.
 */
@Stable
private class FoldingStrip : NestedScrollConnection {
    var height = 0
    var offset by mutableFloatStateOf(0f)
        private set

    /** The list on the page shown. */
    var list: LazyListState? = null

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (available.y < 0 && list?.let { it.canScrollForward || it.canScrollBackward } != true) return Offset.Zero
        val was = offset
        offset = (offset + available.y).coerceIn(-height.toFloat(), 0f)
        return Offset(0f, offset - was)
    }

    // Never left half folded.
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        settle(if (offset < -height / 2f) -height.toFloat() else 0f)
        return Velocity.Zero
    }

    suspend fun show() = settle(0f)

    private suspend fun settle(target: Float) {
        if (offset != target) animate(offset, target, animationSpec = RangeMotion.slide()) { value, _ -> offset = value.coerceIn(-height.toFloat(), 0f) }
    }
}

private fun Modifier.folds(strip: FoldingStrip): Modifier = clipToBounds().layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    strip.height = placeable.height
    layout(placeable.width, (placeable.height + strip.offset.roundToInt()).coerceAtLeast(0)) {
        placeable.placeWithLayer(0, strip.offset.roundToInt()) { alpha = if (placeable.height == 0) 1f else 1f + strip.offset / placeable.height }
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
    showDone: Boolean,
    onToggleDone: () -> Unit,
    listState: LazyListState,
) {
    val today = now.toLocalDate()
    val empty = when {
        day < today -> view.completed.isEmpty() && view.missed.isEmpty() && view.skipped.isEmpty()
        day > today -> view.completed.isEmpty() && view.due.isEmpty() && view.skipped.isEmpty()
        else -> !view.hasOpenTasks
    }
    // Leaves room for the + button over the end of the list.
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = bottom)) {
        if (state.loaded && empty) {
            item(key = "empty") { EmptyDay(day, view, state.tasks, today, format, animated()) }
        }
        section("overdue", R.string.section_overdue, view.overdue, overdue = true) { task, itemModifier ->
            TaskRow(task, now, format, actions, overdueText = format.moment(task.dueDate!!, task.times.singleOrNull(), today), modifier = itemModifier)
        }
        // The page is already named for its day, so its tasks only need a heading to end Overdue.
        section("due", R.string.section_today.takeIf { view.overdue.isNotEmpty() }, view.due) { task, itemModifier ->
            // A repeat on a later day than the one the task is on is a preview: shown, not tickable.
            TaskRow(task, now, format, actions, preview = day > today && task.dueDate != day, modifier = itemModifier)
        }
        section("anytime", R.string.section_anytime, view.anytime) { task, itemModifier ->
            TaskRow(task, now, format, actions, modifier = itemModifier)
        }
        section("missed", R.string.section_missed, view.missed) { task, itemModifier ->
            TaskRow(task, now, format, actions, missedOn = day, missedTicks = view.missedTicks[task.id] ?: 0, modifier = itemModifier)
        }
        if (day != today) {
            // Little else is listed on another day, so there's nothing to fold these away from.
            section("done", R.string.section_done, view.completed) { task, itemModifier ->
                TaskRow(task, now, format, actions, doneOn = day, modifier = itemModifier)
            }
        } else if (view.completed.isNotEmpty()) {
            item(key = "done-header") {
                DoneHeader(count = view.completed.size, expanded = showDone, onToggle = onToggleDone, modifier = animated())
            }
            if (showDone) {
                itemsIndexed(view.completed, key = { _, task -> task.id }) { index, task ->
                    TaskRow(task, now, format, actions, doneOn = day, modifier = animated().rangeCardItem(index, view.completed.size, ROW_TEXT_INSET))
                }
            }
        }
        // Keys of their own: a repeat skipped here may be on this page too, done after all.
        section("skipped", R.string.section_skipped, view.skipped, key = { "skipped-${it.id}" }) { task, itemModifier ->
            SkippedRow(task, onOpen = { actions.open(task.id) }, onUndo = { actions.unskip(task.id, day) }, modifier = itemModifier)
        }
    }
}

/** A day with nothing left on it: what that means, and on a free today what comes next. */
@Composable
private fun EmptyDay(day: LocalDate, view: DayView, tasks: List<Task>, today: LocalDate, format: TaskFormat, modifier: Modifier = Modifier) {
    val allDone = day == today && view.completed.isNotEmpty()
    val icon: ImageVector
    val title: Int
    val line: String?
    when {
        day < today -> {
            icon = RangeIcons.History
            title = R.string.empty_past
            line = null
        }
        day > today -> {
            icon = RangeIcons.CalendarToday
            title = R.string.empty_later
            line = null
        }
        tasks.isEmpty() -> {
            icon = RangeIcons.Today
            title = R.string.empty_new_title
            line = stringResource(R.string.empty_new)
        }
        allDone -> {
            icon = RangeIcons.Check
            title = R.string.empty_done_title
            line = stringResource(R.string.empty_done)
        }
        else -> {
            icon = RangeIcons.LightMode
            title = R.string.empty_today_title
            val next = tasks.filter { !it.isCompleted && it.dueDate != null && it.dueDate > today }.minByOrNull { it.dueDate!! }
            line = if (next != null) stringResource(R.string.empty_next, next.title, format.dayInline(next.dueDate!!, today)) else stringResource(R.string.empty_today)
        }
    }
    val colors = MaterialTheme.colorScheme
    val tile = remember { Animatable(if (allDone) 0.5f else 1f) }
    LaunchedEffect(Unit) { tile.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) }
    Column(
        // The middle of what the page has under the header, a little high, clear of the + button.
        modifier.fillMaxWidth().heightIn(min = (LocalConfiguration.current.screenHeightDp * 0.5f).dp).padding(horizontal = RangeSpace.s8, vertical = RangeSpace.s6),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .graphicsLayer {
                    scaleX = tile.value
                    scaleY = tile.value
                }
                .size(64.dp)
                .background(if (allDone) colors.primaryFixed else colors.surfaceContainer, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (allDone) colors.onPrimaryFixed else colors.onSurfaceVariant, modifier = Modifier.size(30.dp))
        }
        Text(stringResource(title), modifier = Modifier.padding(top = RangeSpace.s4), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (line != null) {
            Text(
                line,
                modifier = Modifier.padding(top = RangeSpace.s1),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** How rows come, go and make room: springs, so the list settles rather than snaps. */
private fun LazyItemScope.animated(): Modifier =
    Modifier.animateItem(fadeInSpec = tween(220, delayMillis = 60), placementSpec = RangeMotion.placement, fadeOutSpec = tween(160))

/** Where a row's text starts, for the hairlines between rows. */
private val ROW_TEXT_INSET = 57.dp

/** A card of tasks under its [title], or just some space; left out entirely when empty. */
private fun LazyListScope.section(
    name: String,
    title: Int?,
    tasks: List<Task>,
    overdue: Boolean = false,
    key: (Task) -> Any = { it.id },
    row: @Composable (Task, Modifier) -> Unit,
) {
    if (tasks.isEmpty()) return
    item(key = "section-$name") {
        if (title == null) {
            Spacer(Modifier.height(RangeSpace.s3))
        } else {
            RangeSectionHeader(
                stringResource(title),
                modifier = animated(),
                color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    itemsIndexed(tasks, key = { _, task -> key(task) }) { index, task ->
        row(task, animated().rangeCardItem(index, tasks.size, ROW_TEXT_INSET))
    }
}

/**
 * One task: its checkbox, title and a line under it, and on the right when it's next due. A row
 * [doneOn] a day sits under Done, and tapping its box takes that day's last tick back. On open rows
 * the box ticks off once; a task due several times a day fills a slice per tick and is done after
 * the last. A repeating task's next day can be ticked off early, but a [preview] of one of its later
 * days can't. A row [missedOn] a past day ticks off for that day, and shows the [missedTicks] it got
 * if it went by part done; a repeat's can be skipped instead. [overdueText] says when an overdue task was due.
 */
@Composable
private fun TaskRow(
    task: Task,
    now: LocalDateTime,
    format: TaskFormat,
    actions: TaskListActions,
    modifier: Modifier = Modifier,
    overdueText: String? = null,
    preview: Boolean = false,
    doneOn: LocalDate? = null,
    missedOn: LocalDate? = null,
    missedTicks: Int = 0,
) {
    val done = doneOn != null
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
        doneOn == today && !task.isCompleted && task.dueDate != null ->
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
        task.times.isEmpty() -> null
        // Reminders for the same one tick: the next still to come.
        task.tickOnce && task.dueDate == today -> format.time(task.times.firstOrNull { it > now.toLocalTime() } ?: task.times.last())
        else -> format.time(task.times[doneCount.coerceIn(0, task.times.lastIndex)])
    }
    val late = !preview && missedOn == null && task.isOverdue(now)
    // A tick that finishes the task shows here at once, and the row stays put while the box
    // fills before the task moves on; a new state from the data starts over.
    var finishing by remember(task.id, task.doneCount, task.dueDate, done) { mutableStateOf(false) }
    val finishes = (missedOn != null && task.dueDate != missedOn) || doneCount + 1 >= task.steps
    val shownDone = done || finishing

    val canSkip = missedOn != null && task.repeat != null && doneCount == 0
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { actions.open(task.id) }
            // The button's own margin makes up the rest.
            .padding(start = 3.dp, end = if (canSkip) RangeSpace.s1 else RangeSpace.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RangeCheckbox(
            checked = shownDone,
            onCheckedChange = {
                when {
                    doneOn != null -> actions.untick(task.id, doneOn)
                    !finishing -> {
                        finishing = finishes
                        actions.check(task.id, missedOn, finishes)
                    }
                }
            },
            contentDescription = stringResource(if (done) R.string.tasks_reopen else R.string.tasks_complete, task.title),
            enabled = done || canCheck,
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
        if (canSkip) {
            TextButton(onClick = { actions.skip(task.id, missedOn) }) { Text(stringResource(R.string.tasks_skip)) }
        } else if (!done && (due != null || task.repeat != null)) {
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

/** A repeat left out on this day: said quietly, with a way to put it back. */
@Composable
private fun SkippedRow(task: Task, onOpen: () -> Unit, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onOpen).padding(start = 3.dp, end = RangeSpace.s1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Where the other rows have their box.
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(RangeIcons.SkipNext, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        Text(
            task.title,
            modifier = Modifier.weight(1f).padding(start = 6.dp, top = RangeSpace.s2, bottom = RangeSpace.s2),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        TextButton(onClick = onUndo) { Text(stringResource(R.string.snackbar_undo)) }
    }
}

@Composable
private fun DoneHeader(count: Int, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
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
            stringResource(R.string.tasks_done_section, count),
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
