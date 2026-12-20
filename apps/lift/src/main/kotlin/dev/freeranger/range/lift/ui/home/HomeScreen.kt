package dev.freeranger.range.lift.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.freeranger.range.lift.LocalAppContainer
import dev.freeranger.range.lift.R
import dev.freeranger.range.lift.ui.common.LiftPageHeader
import dev.freeranger.range.lift.ui.common.LiftTab
import dev.freeranger.range.lift.ui.common.LiftTabBar
import dev.freeranger.range.lift.ui.common.liftTabBarWidth
import dev.freeranger.range.lift.ui.common.rememberLiftFormat
import dev.freeranger.range.lift.ui.common.rememberNow
import dev.freeranger.range.lift.ui.exercise.ExerciseList
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeDatePickerDialog
import dev.freeranger.range.ui.components.RangeDayPager
import dev.freeranger.range.ui.components.RangeFloatingButton
import dev.freeranger.range.ui.components.RangePeriod
import dev.freeranger.range.ui.components.RangePeriodPager
import dev.freeranger.range.ui.components.RangeSegmentedControl
import dev.freeranger.range.ui.components.RangeWeekStrip
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

@Composable
fun HomeRoute(
    onOpenWorkout: (Long) -> Unit,
    onOpenTemplates: (creating: Boolean) -> Unit,
    onOpenTools: () -> Unit,
    onOpenExercise: (Long) -> Unit,
    onNewExercise: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel = viewModel { HomeViewModel(container.repository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeScreen(
        state = state,
        now = rememberNow(),
        actions = HomeActions(
            start = { viewModel.start(onOpenWorkout) },
            startTemplate = { viewModel.startTemplate(it, onOpenWorkout) },
            openTemplates = onOpenTemplates,
            openTools = onOpenTools,
            openWorkout = onOpenWorkout,
            openExercise = onOpenExercise,
            newExercise = onNewExercise,
            openSettings = onOpenSettings,
        ),
    )
}

/** Everything the home screen can ask for. */
data class HomeActions(
    /** Starts an empty workout. */
    val start: () -> Unit = {},
    val startTemplate: (templateId: Long) -> Unit = {},
    /** The templates page, [creating] a new one straight away. */
    val openTemplates: (creating: Boolean) -> Unit = {},
    val openTools: () -> Unit = {},
    val openWorkout: (id: Long) -> Unit = {},
    val openExercise: (id: Long) -> Unit = {},
    val newExercise: () -> Unit = {},
    val openSettings: () -> Unit = {},
)

/** How far the page is covered under the floating tabs: the bar, its margin and a short fade above. */
private val BottomBarHeight = 100.dp

/** Where the fade above the floating tabs reaches the page's colour, as a share of [BottomBarHeight]. */
private const val BottomFade = 0.28f

/** A floating button's width besides its words: padding, icon and the gaps around the text. */
private val FloatingButtonChrome = 16.dp + 24.dp + 8.dp + 6.dp + 16.dp + 4.dp

enum class HomeTab { Workouts, Home, Exercises }

/**
 * Three tabs: past workouts by day under a week strip, by week, by month on a calendar or all at
 * once, the dashboard in the middle where the app opens, and the exercise library. Each has a
 * large title under its icon buttons, and the tabs float at the bottom beside the main action. Starting a workout offers an
 * empty one or a template; the templates have their own page, from the dashboard's icons, as do the tools.
 */
@Composable
fun HomeScreen(
    state: HomeState,
    now: Instant,
    actions: HomeActions,
    modifier: Modifier = Modifier,
    initialTab: HomeTab = HomeTab.Home,
    initialDay: LocalDate? = null,
    initialRange: HistoryRange = HistoryRange.Day,
    initiallyStarting: Boolean = false,
) {
    val format = rememberLiftFormat()
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    val today = now.atZone(format.zone).toLocalDate()
    // The log opens on the last day trained, which is more use than today's usually empty page.
    val trained = remember(state.history, format) { state.history.map { it.workout.startedAt.atZone(format.zone).toLocalDate() }.toSet() }
    val lastTrained = trained.maxOrNull()?.coerceAtMost(today) ?: today
    var picked by rememberSaveable { mutableStateOf(initialDay) }
    val day = picked ?: lastTrained
    val select = { date: LocalDate -> picked = date.coerceAtMost(today) }
    var range by rememberSaveable { mutableStateOf(initialRange) }
    val period = range.period(format.firstDayOfWeek)
    // Swiping to another week or month keeps the day on its last workout, so going back to Day lands on one.
    val selectPeriod = { shown: RangePeriod, start: LocalDate ->
        val until = shown.plus(start, 1)
        select(trained.filter { it >= start && it < until }.maxOrNull() ?: start)
    }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var starting by rememberSaveable { mutableStateOf(initiallyStarting) }
    val log = tab == HomeTab.Workouts

    BackHandler(enabled = log && picked != null) { picked = null }

    val colors = MaterialTheme.colorScheme
    val weekStart = today.with(TemporalAdjusters.previousOrSame(format.firstDayOfWeek))
    val title = when (tab) {
        HomeTab.Home -> stringResource(R.string.home_this_week)
        HomeTab.Exercises -> stringResource(R.string.tab_exercises)
        HomeTab.Workouts -> when (range) {
            HistoryRange.Week -> format.week(period!!.start(day), today)
            HistoryRange.All -> stringResource(R.string.tab_workouts)
            else -> format.month(day, today)
        }
    }
    val subtitle = when (tab) {
        HomeTab.Home -> stringResource(R.string.history_week_range, format.shortDate(weekStart), format.shortDate(weekStart.plusDays(6)))
        else -> null
    }

    // A surface, so text on the page takes the theme's colour.
    Surface(modifier.fillMaxSize(), color = colors.background) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize()) {
                    LiftPageHeader(title, subtitle = subtitle) {
                        if (log && range != HistoryRange.All) {
                            val away = period?.let { it.start(day) != it.start(today) } ?: (day != today)
                            AnimatedVisibility(away, enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
                                TextButton(onClick = { select(today) }) { Text(stringResource(R.string.date_today)) }
                            }
                            IconButton(onClick = { pickingDate = true }) {
                                Icon(RangeIcons.CalendarMonth, contentDescription = stringResource(R.string.action_go_to_date))
                            }
                        }
                        IconButton(onClick = actions.openSettings) {
                            Icon(RangeIcons.Settings, contentDescription = stringResource(R.string.settings_title))
                        }
                        // Templates and tools are a page away, named in a menu rather than as a row of icons.
                        if (tab == HomeTab.Home) {
                            Box {
                                var menu by remember { mutableStateOf(false) }
                                IconButton(onClick = { menu = true }) {
                                    Icon(RangeIcons.MoreHoriz, contentDescription = stringResource(R.string.action_more))
                                }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.home_templates)) },
                                        leadingIcon = { Icon(RangeIcons.Bookmarks, contentDescription = null) },
                                        onClick = {
                                            menu = false
                                            actions.openTemplates(false)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.tools_title)) },
                                        leadingIcon = { Icon(RangeIcons.Handyman, contentDescription = null) },
                                        onClick = {
                                            menu = false
                                            actions.openTools()
                                        },
                                    )
                                }
                            }
                        }
                    }
                    // Leaves room for the button over the end of the list.
                    val contentPadding = PaddingValues(top = RangeSpace.s2, bottom = 112.dp)
                    AnimatedContent(tab, transitionSpec = { RangeMotion.swap() }, label = "homeTab") { shown ->
                        when (shown) {
                            HomeTab.Workouts -> Column {
                                val labels = listOf(R.string.history_day, R.string.history_week, R.string.history_month, R.string.history_all)
                                RangeSegmentedControl(
                                    options = labels.map { stringResource(it) },
                                    selected = range.ordinal,
                                    onSelect = { range = HistoryRange.entries[it] },
                                    modifier = Modifier.padding(horizontal = RangeCardMargin).padding(top = RangeSpace.s4, bottom = RangeSpace.s1),
                                )
                                AnimatedContent(range, transitionSpec = { RangeMotion.swap() }, label = "historyRange") { shownRange ->
                                    val shownPeriod = shownRange.period(format.firstDayOfWeek)
                                    when (shownRange) {
                                        HistoryRange.Day -> Column {
                                            RangeWeekStrip(
                                                selected = day,
                                                today = today,
                                                firstDayOfWeek = format.firstDayOfWeek,
                                                onSelect = select,
                                                label = format::weekdayShort,
                                                describe = format::header,
                                                marked = { it in trained },
                                                modifier = Modifier.padding(top = RangeSpace.s3, bottom = RangeSpace.s1),
                                                last = today,
                                                // A log looks back: it's the days still to come that are grayed out.
                                                faded = { it > today },
                                            )
                                            RangeDayPager(selected = day, onSelect = select, modifier = Modifier.fillMaxSize(), last = today) { page ->
                                                DayLog(state, page, format, actions, contentPadding)
                                            }
                                        }
                                        HistoryRange.Week -> RangePeriodPager(day, shownPeriod!!, { selectPeriod(shownPeriod, it) }, Modifier.fillMaxSize(), last = today) { start ->
                                            WeekLog(state, start, format, actions, contentPadding)
                                        }
                                        HistoryRange.Month -> RangePeriodPager(day, shownPeriod!!, { selectPeriod(shownPeriod, it) }, Modifier.fillMaxSize(), last = today) { start ->
                                            MonthLog(state, start, today, trained, format, actions, onOpenDay = {
                                                select(it)
                                                range = HistoryRange.Day
                                            }, contentPadding)
                                        }
                                        HistoryRange.All -> AllLog(state, today, format, actions, contentPadding)
                                    }
                                }
                            }
                            HomeTab.Home -> Dashboard(state, now, format, contentPadding)
                            HomeTab.Exercises -> ExerciseList(
                                exercises = state.exercises,
                                bests = state.bests,
                                onClick = { actions.openExercise(it.id) },
                                contentPadding = contentPadding,
                                showEmpty = state.loaded,
                            )
                        }
                    }
                }
                // The page fades out under the tabs and the tab's main action, which float together at
                // the bottom within thumb reach, so what scrolls under them doesn't clash with them:
                // a short fade above the bar, then the page's own colour behind it.
                val page = colors.background
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .drawBehind { drawRect(Brush.verticalGradient(0f to page.copy(alpha = 0f), BottomFade to page, 1f to page)) }
                        .navigationBarsPadding()
                        .height(BottomBarHeight),
                )
                BoxWithConstraints(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = RangeSpace.s4)
                        .padding(bottom = RangeSpace.s4),
                ) {
                    val exercises = tab == HomeTab.Exercises
                    val inProgress = state.inProgress
                    val label = stringResource(
                        when {
                            exercises -> R.string.exercise_new
                            inProgress != null -> R.string.workout_continue
                            else -> R.string.workout_start
                        },
                    )
                    // The button spells out its action when the words fit beside the tabs (with the
                    // phone's text size and width), else it's just its icon: never a cut-off word.
                    val measurer = rememberTextMeasurer()
                    val style = MaterialTheme.typography.titleMedium
                    val textWidth = with(LocalDensity.current) { measurer.measure(label, style, maxLines = 1, softWrap = false).size.width.toDp() }
                    val room = maxWidth - liftTabBarWidth(HomeTab.entries.size) - RangeSpace.s2
                    val spelled = textWidth + FloatingButtonChrome <= room
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(RangeSpace.s2),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LiftTabBar(
                            tabs = listOf(
                                LiftTab(RangeIcons.History, stringResource(R.string.tab_workouts)),
                                LiftTab(RangeIcons.Home, stringResource(R.string.tab_home)),
                                LiftTab(RangeIcons.FitnessCenter, stringResource(R.string.tab_exercises)),
                            ),
                            selected = tab.ordinal,
                            onSelect = { tab = HomeTab.entries[it] },
                        )
                        if (!spelled) Spacer(Modifier.weight(1f))
                        AnimatedContent(
                            exercises,
                            if (spelled) Modifier.weight(1f) else Modifier,
                            transitionSpec = { RangeMotion.swap() },
                            contentAlignment = Alignment.CenterEnd,
                            label = "homeButton",
                        ) { shown ->
                            val width = if (spelled) Modifier.fillMaxWidth() else Modifier
                            if (shown) {
                                RangeFloatingButton(RangeIcons.Add, label, onClick = actions.newExercise, modifier = width, expanded = spelled)
                            } else {
                                RangeFloatingButton(
                                    if (inProgress != null) RangeIcons.PlayArrow else RangeIcons.FitnessCenter,
                                    label,
                                    onClick = { inProgress?.let { actions.openWorkout(it.workout.id) } ?: run { starting = true } },
                                    modifier = width,
                                    expanded = spelled,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (starting) {
        StartSheet(state.templates.filter { it.exercises.isNotEmpty() }, actions, onDismiss = { starting = false })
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
            last = today,
        )
    }
}

/** The pager's period for a range of the log, or null for Day and All, which page otherwise. */
private fun HistoryRange.period(firstDayOfWeek: java.time.DayOfWeek): RangePeriod? = when (this) {
    HistoryRange.Week -> RangePeriod.Week(firstDayOfWeek)
    HistoryRange.Month -> RangePeriod.Month
    else -> null
}
