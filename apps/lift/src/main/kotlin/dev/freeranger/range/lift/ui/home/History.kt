package dev.freeranger.range.lift.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.freeranger.range.lift.R
import dev.freeranger.range.lift.data.Totals
import dev.freeranger.range.lift.data.WorkoutLog
import dev.freeranger.range.lift.data.totals
import dev.freeranger.range.lift.ui.common.LiftFormat
import dev.freeranger.range.lift.ui.common.LiftTextInset
import dev.freeranger.range.lift.ui.common.Stat
import dev.freeranger.range.lift.ui.common.StatsCard
import dev.freeranger.range.lift.ui.common.animated
import dev.freeranger.range.lift.ui.common.liftCard
import dev.freeranger.range.ui.components.RangeCardDivider
import dev.freeranger.range.ui.components.RangeMonthGrid
import dev.freeranger.range.ui.components.RangeSectionHeader
import dev.freeranger.range.ui.components.rangeCardItem
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeSpace
import java.time.LocalDate

/** How much of the log the Workouts tab shows at once. */
enum class HistoryRange { Day, Week, Month, All }

private fun WorkoutLog.date(format: LiftFormat): LocalDate = workout.startedAt.atZone(format.zone).toLocalDate()

/** The finished workouts started from [from] up to, not including, [until], oldest first. */
private fun HomeState.between(from: LocalDate, until: LocalDate, format: LiftFormat): List<WorkoutLog> =
    history.filter { it.date(format).let { date -> date >= from && date < until } }.sortedBy { it.workout.startedAt }

/** One day's page of the log: the workouts done that day, or a rest day. */
@Composable
internal fun DayLog(state: HomeState, day: LocalDate, format: LiftFormat, actions: HomeActions, contentPadding: PaddingValues) {
    val workouts = remember(state.history, day, format) { state.between(day, day.plusDays(1), format) }
    if (workouts.isEmpty()) {
        Empty(state, R.string.workouts_rest_day, contentPadding)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(RangeSpace.s3)) {
        items(workouts, key = { it.workout.id }) { log ->
            WorkoutCard(log, format, onClick = { actions.openWorkout(log.workout.id) }, modifier = animated())
        }
    }
}

/** A week's page: what it added up to, then its workouts in full under the day they were done. */
@Composable
internal fun WeekLog(state: HomeState, start: LocalDate, format: LiftFormat, actions: HomeActions, contentPadding: PaddingValues) {
    val until = start.plusWeeks(1)
    val workouts = remember(state.history, start, format) { state.between(start, until, format) }
    if (workouts.isEmpty()) {
        Empty(state, R.string.history_none, contentPadding)
        return
    }
    val totals = remember(state.history, start, format) { totals(state.history, start, until, format.zone) }
    val days = workouts.groupBy { it.date(format) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item(key = "totals") { TotalsCard(totals, format, animated()) }
        days.forEach { (day, logs) ->
            item(key = day.toString()) { RangeSectionHeader(format.header(day), animated()) }
            itemsIndexed(logs, key = { _, it -> it.workout.id }) { index, log ->
                WorkoutCard(
                    log,
                    format,
                    onClick = { actions.openWorkout(log.workout.id) },
                    modifier = animated().padding(top = if (index > 0) RangeSpace.s3 else 0.dp),
                )
            }
        }
    }
}

/** A month's page: a calendar with the days trained filled in, what it added up to, and a row per workout. */
@Composable
internal fun MonthLog(
    state: HomeState,
    start: LocalDate,
    today: LocalDate,
    trained: Set<LocalDate>,
    format: LiftFormat,
    actions: HomeActions,
    onOpenDay: (LocalDate) -> Unit,
    contentPadding: PaddingValues,
) {
    val until = start.plusMonths(1)
    val workouts = remember(state.history, start, format) { state.between(start, until, format) }
    val totals = remember(state.history, start, format) { totals(state.history, start, until, format.zone) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item(key = "calendar") {
            RangeMonthGrid(
                month = start,
                today = today,
                firstDayOfWeek = format.firstDayOfWeek,
                onSelect = onOpenDay,
                label = format::weekdayShort,
                describe = format::header,
                marked = { it in trained },
                markedDescription = stringResource(R.string.history_trained),
                last = today,
            )
        }
        if (workouts.isEmpty()) {
            if (state.loaded) {
                item(key = "none") {
                    Text(
                        stringResource(if (state.history.isEmpty()) R.string.workouts_empty else R.string.history_none),
                        animated().fillMaxWidth().padding(RangeSpace.s8),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            item(key = "totals") { TotalsCard(totals, format, animated().padding(top = RangeSpace.s4)) }
            item(key = "gap") { Spacer(Modifier.height(RangeSpace.s3)) }
            itemsIndexed(workouts, key = { _, it -> it.workout.id }) { index, log ->
                WorkoutRow(log, format, onClick = { actions.openWorkout(log.workout.id) }, modifier = animated().rangeCardItem(index, workouts.size, ROW_TEXT_INSET))
            }
        }
    }
}

/** Every workout, newest first, under the month it was done in. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AllLog(state: HomeState, today: LocalDate, format: LiftFormat, actions: HomeActions, contentPadding: PaddingValues) {
    if (state.history.isEmpty()) {
        Empty(state, R.string.workouts_empty, contentPadding)
        return
    }
    val months = remember(state.history, format) {
        state.history.sortedByDescending { it.workout.startedAt }.groupBy { it.date(format).withDayOfMonth(1) }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        months.forEach { (month, logs) ->
            stickyHeader(key = month.toString()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = LiftTextInset)
                        .padding(top = RangeSpace.s4, bottom = RangeSpace.s2)
                        .semantics(mergeDescendants = true) { heading() },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        format.month(month, today),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        pluralStringResource(R.plurals.exercise_workouts, logs.size, logs.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            itemsIndexed(logs, key = { _, it -> it.workout.id }) { index, log ->
                WorkoutRow(log, format, onClick = { actions.openWorkout(log.workout.id) }, modifier = animated().rangeCardItem(index, logs.size, ROW_TEXT_INSET))
            }
        }
    }
}

/** Where a workout row's text starts, for the hairlines between rows. */
private val ROW_TEXT_INSET = 68.dp

@Composable
private fun Empty(state: HomeState, text: Int, contentPadding: PaddingValues) {
    if (!state.loaded) return
    Box(Modifier.fillMaxSize().padding(contentPadding).padding(RangeSpace.s8), contentAlignment = Alignment.TopCenter) {
        Text(
            stringResource(if (state.history.isEmpty()) R.string.workouts_empty else text),
            modifier = Modifier.padding(top = RangeSpace.s8),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** What a week or month added up to: workouts, sets and volume. */
@Composable
private fun TotalsCard(totals: Totals, format: LiftFormat, modifier: Modifier = Modifier) {
    StatsCard(
        listOf(
            Stat(stringResource(R.string.stat_workouts), totals.workouts.toString()),
            Stat(stringResource(R.string.stat_sets), totals.sets.toString()),
            Stat(stringResource(R.string.stat_volume), format.volume(totals.volume)),
        ),
        modifier = modifier,
    )
}

/** A workout in full: when, how long and how much, then each exercise's sets and best set. */
@Composable
private fun WorkoutCard(log: WorkoutLog, format: LiftFormat, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val workout = log.workout
    val colors = MaterialTheme.colorScheme
    Column(modifier.liftCard().clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = RangeSpace.s4, end = RangeSpace.s3, top = RangeSpace.s3, bottom = RangeSpace.s3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(format.name(workout), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    stringResource(
                        R.string.workout_summary,
                        format.time(workout.startedAt),
                        format.duration(workout.startedAt, workout.finishedAt ?: workout.startedAt),
                        format.volume(log.volume),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(RangeIcons.ChevronRight, contentDescription = null, tint = colors.outline, modifier = Modifier.size(18.dp))
        }
        if (log.exercises.isNotEmpty()) {
            RangeCardDivider(inset = RangeSpace.s4)
            Column(
                Modifier.padding(horizontal = RangeSpace.s4, vertical = RangeSpace.s3),
                verticalArrangement = Arrangement.spacedBy(RangeSpace.s1 + 2.dp),
            ) {
                log.exercises.forEach { logged ->
                    Row(horizontalArrangement = Arrangement.spacedBy(RangeSpace.s3)) {
                        Text(
                            logged.sets.count { it.done }.toString(),
                            modifier = Modifier.width(20.dp),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = colors.onSurfaceVariant,
                        )
                        Text(
                            format.name(logged.exercise),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        logged.best?.let {
                            Text(format.set(it, logged.exercise), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/** A workout on one row, for scanning many: the date, its name and exercises, and how long it took. */
@Composable
private fun WorkoutRow(log: WorkoutLog, format: LiftFormat, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val workout = log.workout
    val date = log.date(format)
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(start = RangeSpace.s2, end = RangeSpace.s4, top = RangeSpace.s2, bottom = RangeSpace.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(52.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(format.weekdayShort(date), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
            Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
        }
        Column(Modifier.weight(1f).padding(start = RangeSpace.s2, end = RangeSpace.s3)) {
            Text(format.name(workout), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (log.exercises.isNotEmpty()) {
                Text(
                    log.exercises.joinToString(", ") { format.name(it.exercise) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            format.duration(workout.startedAt, workout.finishedAt ?: workout.startedAt),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
    }
}
