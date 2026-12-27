package dev.freeranger.range.tasks.ui.upcoming

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.freeranger.range.tasks.LocalAppContainer
import dev.freeranger.range.tasks.R
import dev.freeranger.range.tasks.data.Completion
import dev.freeranger.range.tasks.data.RepeatEnd
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.data.lastDay
import dev.freeranger.range.tasks.ui.common.OfferUndo
import dev.freeranger.range.tasks.ui.common.TaskFormat
import dev.freeranger.range.tasks.ui.common.rememberNow
import dev.freeranger.range.tasks.ui.common.rememberTaskFormat
import dev.freeranger.range.tasks.ui.list.Upcoming
import dev.freeranger.range.tasks.ui.list.markedDays
import dev.freeranger.range.tasks.ui.list.upcoming
import dev.freeranger.range.ui.components.RangeBarTitle
import dev.freeranger.range.ui.components.RangeCalendar
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeSectionHeader
import dev.freeranger.range.ui.components.RangeSnackbarHost
import dev.freeranger.range.ui.components.RangeTopBar
import dev.freeranger.range.ui.components.rangeCardItem
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeSpace
import java.time.LocalDate

@Composable
fun UpcomingRoute(day: LocalDate, onBack: () -> Unit, onOpenTask: (Long) -> Unit, onOpenDay: (LocalDate) -> Unit) {
    val repository = LocalAppContainer.current.repository
    val tasks by repository.tasks.collectAsStateWithLifecycle(null)
    val completions by repository.completions.collectAsStateWithLifecycle(emptyList())
    // A task opened from here comes back here once it's done, so Undo is offered here too.
    val snackbar = remember { SnackbarHostState() }
    OfferUndo(snackbar)
    UpcomingScreen(
        tasks = tasks ?: return,
        completions = completions,
        selected = day,
        today = rememberNow().toLocalDate(),
        onBack = onBack,
        onOpenTask = onOpenTask,
        onOpenDay = onOpenDay,
        snackbar = snackbar,
    )
}

/**
 * What's coming, at a glance: a month with a dot on each day that has something on it, and under it
 * those days one after another with their tasks. It runs a month on from today, or through whichever
 * later month the calendar is turned to. Tasks repeated every day are listed once, first. Tapping
 * a day, in the calendar or as a heading, opens it in the list, gone days too; [selected] is the one
 * the list was on.
 */
@Composable
fun UpcomingScreen(
    tasks: List<Task>,
    completions: List<Completion>,
    selected: LocalDate,
    today: LocalDate,
    onBack: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    val format = rememberTaskFormat()
    val thisMonth = today.withDayOfMonth(1)
    var month by rememberSaveable { mutableStateOf(selected.withDayOfMonth(1)) }
    // The months either side show while swiping.
    val marked = remember(tasks, completions, today, month) {
        markedDays(tasks, completions, today, from = month.minusMonths(1), until = month.plusMonths(2))
    }
    val coming = remember(tasks, today, month) {
        if (month < thisMonth) Upcoming() else upcoming(tasks, today, from = month, until = if (month == thisMonth) today.plusMonths(1) else month.plusMonths(1).minusDays(1))
    }

    Scaffold(
        modifier = modifier,
        topBar = { RangeTopBar(onBack = onBack) { RangeBarTitle(stringResource(R.string.upcoming_title)) } },
        snackbarHost = { RangeSnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
            contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + RangeSpace.s8),
        ) {
            item(key = "calendar") {
                RangeCalendar(
                    selected = selected,
                    today = today,
                    firstDayOfWeek = format.firstDayOfWeek,
                    onSelect = onOpenDay,
                    text = format.calendar,
                    marked = { it in marked },
                    onMonth = { month = it },
                    hugMonth = true,
                )
            }
            if (coming.everyDay.isNotEmpty()) {
                item(key = "every-day") { RangeSectionHeader(pluralStringResource(R.plurals.repeat_days, 1, 1)) }
                rows("every-day", coming.everyDay) { task, itemModifier ->
                    // Every day, but not for ever: say until when.
                    val lastDay = task.repeat?.let { (it.end as? RepeatEnd.OnDate)?.date ?: it.lastDay() }
                    UpcomingRow(task, format, line = lastDay?.let { format.until(it, today) }, onOpen = onOpenTask, modifier = itemModifier)
                }
            }
            coming.days.forEach { (day, onDay) ->
                item(key = day.toString()) { DayHeader(format.day(day, today), onOpen = { onOpenDay(day) }) }
                rows(day.toString(), onDay) { task, itemModifier ->
                    UpcomingRow(task, format, line = null, onOpen = onOpenTask, modifier = itemModifier)
                }
            }
            if (coming.isEmpty && month >= thisMonth) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.empty_later),
                        modifier = Modifier.fillMaxWidth().padding(RangeSpace.s8),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private fun LazyListScope.rows(section: String, tasks: List<Task>, row: @Composable (Task, Modifier) -> Unit) =
    itemsIndexed(tasks, key = { _, task -> "$section-${task.id}" }) { index, task -> row(task, Modifier.rangeCardItem(index, tasks.size, RangeSpace.s4)) }

/** A day's name over its tasks, which opens it in the list. */
@Composable
private fun DayHeader(text: String, onOpen: () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = RangeCardMargin)
            .padding(top = RangeSpace.s2)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onOpen)
            .heightIn(min = 44.dp)
            .padding(horizontal = RangeSpace.s1 + 2.dp)
            .semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(RangeIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(16.dp))
    }
}

/** A coming task: its title and when it's due. Nothing to tick, since its day isn't here. */
@Composable
private fun UpcomingRow(task: Task, format: TaskFormat, line: String?, onOpen: (Long) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onOpen(task.id) }.padding(horizontal = RangeSpace.s4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RangeSpace.s3),
    ) {
        Column(Modifier.weight(1f).padding(vertical = RangeSpace.s2)) {
            Text(task.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (line != null) Text(line, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (task.repeat != null) Icon(RangeIcons.Repeat, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(14.dp))
            if (task.times.isNotEmpty()) {
                Text(task.times.joinToString(", ", transform = format::time), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}
