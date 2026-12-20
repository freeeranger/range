package dev.freeranger.range.lift.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.freeranger.range.lift.LocalAppContainer
import dev.freeranger.range.lift.R
import dev.freeranger.range.lift.ui.common.LiftPageHeader
import dev.freeranger.range.lift.ui.common.rememberLiftFormat
import dev.freeranger.range.lift.ui.common.rememberNow
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeDatePickerDialog
import dev.freeranger.range.ui.components.RangeDayPager
import dev.freeranger.range.ui.components.RangePeriod
import dev.freeranger.range.ui.components.RangePeriodPager
import dev.freeranger.range.ui.components.RangeSegmentedControl
import dev.freeranger.range.ui.components.RangeWeekStrip
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

@Composable
fun WorkoutsRoute(onBack: () -> Unit, onOpenWorkout: (Long) -> Unit) {
    val container = LocalAppContainer.current
    val viewModel = viewModel { HomeViewModel(container.repository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    WorkoutsScreen(state, rememberNow(), onBack, HomeActions(openWorkout = onOpenWorkout))
}

/**
 * The workout log: by day under a week strip, by week, by month on a calendar or all at once, with
 * Today and a date picker at the top right as in Tasks. It opens on the last day trained, which is
 * more use than today's usually empty page.
 */
@Composable
fun WorkoutsScreen(
    state: HomeState,
    now: Instant,
    onBack: () -> Unit,
    actions: HomeActions,
    modifier: Modifier = Modifier,
    initialDay: LocalDate? = null,
    initialRange: HistoryRange = HistoryRange.Day,
) {
    val format = rememberLiftFormat()
    val today = now.atZone(format.zone).toLocalDate()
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

    val title = when (range) {
        HistoryRange.Week -> format.week(period!!.start(day), today)
        HistoryRange.All -> stringResource(R.string.tab_workouts)
        else -> format.month(day, today)
    }
    val contentPadding = PaddingValues(top = RangeSpace.s2, bottom = RangeSpace.s8)

    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            LiftPageHeader(
                title,
                navigation = {
                    IconButton(onClick = onBack) { Icon(RangeIcons.ArrowBack, contentDescription = stringResource(R.string.action_back)) }
                },
            ) {
                if (range != HistoryRange.All) {
                    val away = period?.let { it.start(day) != it.start(today) } ?: (day != today)
                    AnimatedVisibility(away, enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
                        TextButton(onClick = { select(today) }) { Text(stringResource(R.string.date_today)) }
                    }
                    IconButton(onClick = { pickingDate = true }) {
                        Icon(RangeIcons.CalendarMonth, contentDescription = stringResource(R.string.action_go_to_date))
                    }
                }
            }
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
private fun HistoryRange.period(firstDayOfWeek: DayOfWeek): RangePeriod? = when (this) {
    HistoryRange.Week -> RangePeriod.Week(firstDayOfWeek)
    HistoryRange.Month -> RangePeriod.Month
    else -> null
}
