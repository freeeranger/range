package dev.freeranger.range.tasks.ui.schedule

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.freeranger.range.tasks.R
import dev.freeranger.range.tasks.data.Repeat
import dev.freeranger.range.tasks.data.RepeatEnd
import dev.freeranger.range.tasks.data.RepeatUnit
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.data.daysBy
import dev.freeranger.range.tasks.data.lastDay
import dev.freeranger.range.tasks.data.weekOfMonth
import dev.freeranger.range.tasks.ui.common.TaskFormat
import dev.freeranger.range.tasks.ui.common.rememberTaskFormat
import dev.freeranger.range.ui.components.RangeCardDivider
import dev.freeranger.range.ui.components.RangePropertyRow
import dev.freeranger.range.ui.components.RangeSectionHeader
import dev.freeranger.range.ui.components.RangeSegmentedControl
import dev.freeranger.range.ui.components.RangeStepper
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace
import java.time.LocalDate

private enum class Ends { Never, On, After }

/**
 * How often a task comes back, from which day and until when. [initial] is the schedule from the
 * series' start, and [currentDay] the day the task is on now, which it keeps if the repeat is
 * turned off or counted from when it's done. An end can't be set behind what has already been: the
 * earliest is the last day so far, or for one counted from when it's done, the [occurrence] it's on.
 */
@Composable
fun RepeatSheet(
    initial: Schedule?,
    currentDay: LocalDate?,
    today: LocalDate,
    onDone: (Schedule?) -> Unit,
    onDismiss: () -> Unit,
    occurrence: Int = 1,
) {
    val format = rememberTaskFormat()
    val was = initial?.repeat
    var unit by remember { mutableStateOf(was?.unit) }
    var every by remember { mutableIntStateOf(was?.every ?: 1) }
    var weekdays by remember { mutableStateOf(was?.weekdays.orEmpty()) }
    // Monthly: by the start's date, or by a weekday, the start's own until another is picked.
    var byWeekday by remember { mutableStateOf(was?.weekOfMonth != null) }
    var pickedWeek by remember { mutableStateOf(was?.weekOfMonth) }
    var pickedWeekday by remember { mutableStateOf(was?.takeIf { it.weekOfMonth != null }?.weekdays?.firstOrNull()) }
    var afterDone by remember { mutableStateOf(was?.afterDone == true) }
    var start by remember { mutableStateOf(initial?.date ?: today) }
    // One counted from when it's done has no start, only the day it's on.
    var next by remember { mutableStateOf(currentDay ?: start) }
    var ends by remember {
        mutableStateOf(
            when (was?.end) {
                is RepeatEnd.OnDate -> Ends.On
                is RepeatEnd.After -> Ends.After
                RepeatEnd.Never, null -> Ends.Never
            },
        )
    }
    var pickedLastDay by remember { mutableStateOf((was?.end as? RepeatEnd.OnDate)?.date) }
    var pickedCount by remember { mutableIntStateOf((was?.end as? RepeatEnd.After)?.count ?: 10) }
    var pickingFirst by remember { mutableStateOf(false) }
    var pickingLastDay by remember { mutableStateOf(false) }

    // A weekly repeat with no days picked means the start's weekday, so that one shows as picked.
    val shownWeekdays = weekdays.ifEmpty { setOf(start.dayOfWeek.value) }
    val shownWeek = pickedWeek ?: start.weekOfMonth
    val shownMonthWeekday = pickedWeekday ?: start.dayOfWeek.value
    val first = if (afterDone) next else start
    val rule = unit?.let {
        val onWeekday = it == RepeatUnit.Month && byWeekday && !afterDone
        Repeat(
            every,
            it,
            weekdays = when {
                onWeekday -> setOf(shownMonthWeekday)
                it == RepeatUnit.Week && !afterDone -> shownWeekdays
                else -> emptySet()
            },
            weekOfMonth = shownWeek.takeIf { onWeekday },
            afterDone = afterDone,
            skipped = was?.skipped.orEmpty(),
            anchor = first,
        )
    }
    fun end(lastDay: LocalDate, count: Int) = when (ends) {
        Ends.Never -> RepeatEnd.Never
        Ends.On -> RepeatEnd.OnDate(lastDay)
        Ends.After -> RepeatEnd.After(count)
    }
    val earliestLastDay = maxOf(today, first)
    val fewest = remember(rule, today) {
        when {
            rule == null -> 1
            rule.afterDone -> if (was?.afterDone == true) occurrence else 1
            else -> rule.daysBy(today).coerceAtLeast(1)
        }
    }
    // A series already over keeps its end until something about it changes.
    val untouched = was != null && first == initial.date &&
        rule?.copy(end = end(pickedLastDay ?: earliestLastDay, pickedCount)) == was.copy(weekdays = was.weekdays.ifEmpty { rule?.weekdays.orEmpty() }, anchor = first)
    val lastDay = pickedLastDay?.let { if (untouched) it else it.coerceAtLeast(earliestLastDay) } ?: earliestLastDay.plusMonths(1)
    val count = if (untouched) pickedCount else pickedCount.coerceAtLeast(fewest)
    val repeat = if (untouched) was else rule?.copy(end = end(lastDay, count))

    val finish = {
        when {
            repeat != null -> {
                val schedule = initial?.copy(date = first, repeat = repeat) ?: Schedule(first, repeat = repeat)
                if (schedule != initial) onDone(schedule)
            }
            was != null -> onDone(initial.copy(date = currentDay ?: first, repeat = null))
        }
    }

    PropertySheet(stringResource(R.string.property_repeat), onDismiss, onDone = finish) {
        val track = MaterialTheme.colorScheme.surfaceContainerHigh
        RangeSegmentedControl(
            options = listOf(R.string.property_never, R.string.repeat_day, R.string.repeat_week, R.string.repeat_month, R.string.repeat_year).map { stringResource(it) },
            selected = unit?.let { it.ordinal + 1 } ?: 0,
            onSelect = { unit = if (it == 0) null else RepeatUnit.entries[it - 1] },
            modifier = Modifier.padding(horizontal = RangeSpace.s4),
            track = track,
        )
        AnimatedVisibility(
            unit != null,
            enter = expandVertically(RangeMotion.grow()) + fadeIn(),
            exit = shrinkVertically(RangeMotion.grow()) + fadeOut(),
        ) {
            // The unit it had stays on show while this folds away.
            var shownUnit by remember { mutableStateOf(RepeatUnit.Day) }
            unit?.let { shownUnit = it }
            Column {
                SheetCard(Modifier.padding(top = RangeSpace.s3)) {
                    SheetRow(null, stringResource(R.string.repeat_every)) {
                        RangeStepper(
                            value = every,
                            onValueChange = { every = it },
                            decreaseDescription = stringResource(R.string.repeat_every_less),
                            increaseDescription = stringResource(R.string.repeat_every_more),
                            text = format.count(shownUnit, every),
                            filled = false,
                        )
                    }
                    AnimatedVisibility(
                        shownUnit == RepeatUnit.Week && !afterDone,
                        enter = expandVertically(RangeMotion.grow()) + fadeIn(),
                        exit = shrinkVertically(RangeMotion.grow()) + fadeOut(),
                    ) {
                        Column {
                            RangeCardDivider(inset = RangeSpace.s4)
                            Weekdays(shownWeekdays, format) { weekdays = it }
                        }
                    }
                    AnimatedVisibility(
                        shownUnit == RepeatUnit.Month && !afterDone,
                        enter = expandVertically(RangeMotion.grow()) + fadeIn(),
                        exit = shrinkVertically(RangeMotion.grow()) + fadeOut(),
                    ) {
                        Column {
                            RangeCardDivider(inset = RangeSpace.s4)
                            RangeSegmentedControl(
                                options = listOf(stringResource(R.string.repeat_by_date, start.dayOfMonth), stringResource(R.string.repeat_by_weekday)),
                                selected = if (byWeekday) 1 else 0,
                                onSelect = { byWeekday = it == 1 },
                                modifier = Modifier.padding(RangeSpace.s3),
                            )
                            AnimatedVisibility(
                                byWeekday,
                                enter = expandVertically(RangeMotion.grow()) + fadeIn(),
                                exit = shrinkVertically(RangeMotion.grow()) + fadeOut(),
                            ) {
                                Column {
                                    WeeksOfMonth(shownWeek, format) { pickedWeek = it }
                                    MonthWeekdays(shownMonthWeekday, format) { pickedWeekday = it }
                                }
                            }
                        }
                    }
                    RangeCardDivider(inset = RangeSpace.s4)
                    SheetRow(
                        null,
                        stringResource(R.string.repeat_from_done),
                        Modifier.toggleable(value = afterDone, role = Role.Switch) { afterDone = it }.padding(vertical = RangeSpace.s2),
                        description = stringResource(R.string.repeat_from_done_hint, format.count(shownUnit, every)),
                    ) { Switch(checked = afterDone, onCheckedChange = null) }
                    RangeCardDivider(inset = RangeSpace.s4)
                    RangePropertyRow(
                        RangeIcons.CalendarToday,
                        stringResource(if (afterDone) R.string.repeat_next else R.string.repeat_starts),
                        format.day(first, today),
                        onClick = { pickingFirst = true },
                    )
                }
                RangeSectionHeader(stringResource(R.string.repeat_ends))
                RangeSegmentedControl(
                    options = listOf(R.string.property_never, R.string.repeat_ends_on, R.string.repeat_ends_after).map { stringResource(it) },
                    selected = ends.ordinal,
                    onSelect = { ends = Ends.entries[it] },
                    modifier = Modifier.padding(horizontal = RangeSpace.s4),
                    track = track,
                )
                AnimatedVisibility(
                    ends != Ends.Never,
                    enter = expandVertically(RangeMotion.grow()) + fadeIn(),
                    exit = shrinkVertically(RangeMotion.grow()) + fadeOut(),
                ) {
                    var shownEnds by remember { mutableStateOf(ends) }
                    if (ends != Ends.Never) shownEnds = ends
                    SheetCard(Modifier.padding(top = RangeSpace.s3)) {
                        if (shownEnds == Ends.After) {
                            // The days are counted from the start, which for a task being changed may be long gone.
                            // Counted from when it's done, there's no telling which day is the last.
                            val last = remember(rule, count) { rule?.takeUnless { it.afterDone }?.copy(end = RepeatEnd.After(count))?.lastDay() }
                            SheetRow(null, stringResource(if (last == null) R.string.repeat_ends_after else R.string.repeat_last_day), description = last?.let { format.day(it, today) }) {
                                RangeStepper(
                                    value = count,
                                    onValueChange = { pickedCount = it },
                                    decreaseDescription = stringResource(R.string.repeat_count_less),
                                    increaseDescription = stringResource(R.string.repeat_count_more),
                                    range = fewest..maxOf(999, fewest),
                                    text = pluralStringResource(R.plurals.count_times, count, count),
                                    filled = false,
                                )
                            }
                        } else {
                            RangePropertyRow(RangeIcons.CalendarToday, stringResource(R.string.repeat_last_day), format.day(lastDay, today), onClick = { pickingLastDay = true })
                        }
                    }
                }
            }
        }
    }

    if (pickingFirst) {
        DateSheet(
            stringResource(if (afterDone) R.string.repeat_next else R.string.repeat_starts),
            first,
            today,
            onPick = { if (afterDone) next = it else start = it },
            onDismiss = { pickingFirst = false },
        )
    }
    if (pickingLastDay) {
        DateSheet(
            stringResource(R.string.repeat_last_day),
            lastDay,
            today,
            onPick = { pickedLastDay = it },
            onDismiss = { pickingLastDay = false },
            first = earliestLastDay,
        )
    }
}

/** The week's days in one row of equal squares, each on or off; at least one stays on. */
@Composable
private fun Weekdays(picked: Set<Int>, format: TaskFormat, onChange: (Set<Int>) -> Unit) {
    Squares(Modifier.padding(RangeSpace.s3)) {
        format.weekdays.forEach { day ->
            val on = day.value in picked
            Square(
                format.weekdayShort(day),
                format.weekdayFull(day),
                on,
                Modifier.toggleable(value = on, role = Role.Checkbox) {
                    val changed = if (it) picked + day.value else picked - day.value
                    if (changed.isNotEmpty()) onChange(changed)
                },
            )
        }
    }
}

/** Which of the month's: the 1st to the 4th, or the last. */
@Composable
private fun WeeksOfMonth(picked: Int, format: TaskFormat, onPick: (Int) -> Unit) {
    val weeks = listOf(
        1 to R.string.repeat_week_1,
        2 to R.string.repeat_week_2,
        3 to R.string.repeat_week_3,
        4 to R.string.repeat_week_4,
        Repeat.LAST_WEEK to R.string.repeat_week_last,
    )
    Squares(Modifier.selectableGroup().padding(horizontal = RangeSpace.s3).padding(bottom = 6.dp)) {
        weeks.forEach { (week, text) ->
            Square(
                stringResource(text),
                format.weekOfMonth(week),
                week == picked,
                Modifier.selectable(selected = week == picked, role = Role.RadioButton) { onPick(week) },
            )
        }
    }
}

/** The one weekday a monthly repeat falls on. */
@Composable
private fun MonthWeekdays(picked: Int, format: TaskFormat, onPick: (Int) -> Unit) {
    Squares(Modifier.selectableGroup().padding(horizontal = RangeSpace.s3).padding(bottom = RangeSpace.s3)) {
        format.weekdays.forEach { day ->
            Square(
                format.weekdayShort(day),
                format.weekdayFull(day),
                day.value == picked,
                Modifier.selectable(selected = day.value == picked, role = Role.RadioButton) { onPick(day.value) },
            )
        }
    }
}

@Composable
private fun Squares(modifier: Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), content = content)

/** One choice in a row of squares, filled when [on]; [choose] is what tapping it does, and [description] its whole name. */
@Composable
private fun RowScope.Square(text: String, description: String, on: Boolean, choose: Modifier) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (on) colors.primaryFixed else colors.surfaceContainer, RangeMotion.fade(), label = "squareFill")
    val color by animateColorAsState(if (on) colors.onPrimaryFixed else colors.onSurfaceVariant, RangeMotion.fade(), label = "squareText")
    Box(
        Modifier
            .weight(1f)
            .height(44.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(fill)
            .then(choose)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1, softWrap = false)
    }
}
