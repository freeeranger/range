package dev.freeranger.range.tasks.ui.detail

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.freeranger.range.tasks.LocalAppContainer
import dev.freeranger.range.tasks.R
import dev.freeranger.range.tasks.data.Completion
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.ui.common.TaskFormat
import dev.freeranger.range.tasks.ui.common.rememberNow
import dev.freeranger.range.tasks.ui.common.rememberTaskFormat
import dev.freeranger.range.ui.components.RangeBarTitle
import dev.freeranger.range.ui.components.RangeCard
import dev.freeranger.range.ui.components.RangeMonthGrid
import dev.freeranger.range.ui.components.RangePeriod
import dev.freeranger.range.ui.components.RangePeriodPager
import dev.freeranger.range.ui.components.RangeTopBar
import dev.freeranger.range.ui.components.rangeSelectionFrame
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeMotion.rollBy
import dev.freeranger.range.ui.theme.RangeSpace
import java.text.NumberFormat
import java.time.LocalDate

/**
 * The row on a repeating task's page that opens its history: the streak so far, the best one and
 * how its last seven days went, or for one counted from when it's done, when that last was. Left out
 * until the task has a day behind it.
 */
@Composable
internal fun HistoryRow(task: Task, completions: List<Completion>, today: LocalDate, format: TaskFormat, onClick: () -> Unit) {
    val history = remember(task, completions, today) { TaskHistory(task, completions, today) }
    val afterDone = task.repeat?.afterDone == true
    if (!history.hasRecord || (afterDone && history.lastDone == null)) return
    val colors = MaterialTheme.colorScheme
    val title = when {
        afterDone -> stringResource(R.string.history_last_done, format.dayInline(history.lastDone!!, today))
        history.streak > 0 -> "${history.streak} ${streakLabel(task, history.streak)}"
        else -> stringResource(R.string.history_title)
    }
    val line = when {
        afterDone -> history.apart?.let { pluralStringResource(R.plurals.history_about_every, it, it) }
        history.best > 0 -> stringResource(R.string.history_row_best, history.best)
        else -> null
    }
    RangeCard {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(RangeSpace.s3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(40.dp).clip(MaterialTheme.shapes.medium).background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (afterDone) RangeIcons.History else RangeIcons.Fire, contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = RangeSpace.s3)) {
                Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
                if (line != null) Text(line, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            if (!afterDone) {
                Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    history.recent(7).forEach { mark ->
                        Canvas(Modifier.size(width = 8.dp, height = 16.dp)) {
                            drawMark(mark, done = colors.primary, idle = colors.surfaceContainerHigh, missed = colors.error, corner = CornerRadius(2.dp.toPx()))
                        }
                    }
                }
            }
            Spacer(Modifier.width(RangeSpace.s2))
            Icon(RangeIcons.ChevronRight, contentDescription = null, tint = colors.outline, modifier = Modifier.size(18.dp))
        }
    }
}

/** "days in a row", "weeks in a row", or "times in a row" when its days don't come one to each. */
@Composable
private fun streakLabel(task: Task, count: Int): String = pluralStringResource(
    when (task.repeat?.streakUnit) {
        StreakUnit.Day -> R.plurals.history_streak_days
        StreakUnit.Week -> R.plurals.history_streak_weeks
        StreakUnit.Month -> R.plurals.history_streak_months
        StreakUnit.Year -> R.plurals.history_streak_years
        StreakUnit.Time, null -> R.plurals.history_streak_times
    },
    count,
)

@Composable
fun TaskHistoryRoute(id: Long, onBack: () -> Unit, onOpenDay: (LocalDate) -> Unit) {
    val container = LocalAppContainer.current
    val task by remember(id) { container.repository.task(id) }.collectAsStateWithLifecycle(null)
    val completions by remember(id) { container.repository.history(id) }.collectAsStateWithLifecycle(emptyList())
    TaskHistoryScreen(
        task = task ?: return,
        completions = completions,
        today = rememberNow().toLocalDate(),
        onBack = onBack,
        onOpenDay = onOpenDay,
    )
}

/**
 * A repeating task's history: the streak, the best one and how much of the month shown was done,
 * then the month itself. Days done one after another join into one soft band, so a good run reads
 * as a line and what breaks it, a missed day in red or one filled part of the way up, stands out; a
 * skipped day is only outlined. A task counted from when it's done has no days to keep up, so its
 * numbers are how many times it's been done and how far apart.
 * Arrows or a swipe go back to the month it started. Tapping a day opens it in the list, where a
 * missed day can still be ticked off.
 */
@Composable
fun TaskHistoryScreen(
    task: Task,
    completions: List<Completion>,
    today: LocalDate,
    onBack: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    initialDay: LocalDate = today,
) {
    val format = rememberTaskFormat()
    val colors = MaterialTheme.colorScheme
    val history = remember(task, completions, today) { TaskHistory(task, completions, today) }
    var selected by rememberSaveable { mutableStateOf(initialDay) }
    val first = RangePeriod.Month.start(history.first)
    val month = RangePeriod.Month.start(selected).coerceIn(first, RangePeriod.Month.start(today))
    val end = month.plusMonths(1).minusDays(1)
    val totals = remember(history, month) { history.totals(month, end) }
    val go = { by: Long -> selected = month.plusMonths(by) }

    Scaffold(
        modifier = modifier,
        topBar = { RangeTopBar(onBack = onBack) { RangeBarTitle(stringResource(R.string.history_title), subtitle = task.title) } },
    ) { padding ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(padding)) {
            Spacer(Modifier.height(RangeSpace.s3))
            RangeCard {
                if (task.repeat?.afterDone == true) {
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        Stat(history.times.toString(), pluralStringResource(R.plurals.history_times_done, history.times), Modifier.weight(1f))
                        VerticalDivider(color = colors.outlineVariant)
                        Stat(history.apart?.toString() ?: "–", pluralStringResource(R.plurals.history_apart, history.apart ?: 0), Modifier.weight(1f))
                    }
                } else Row(Modifier.height(IntrinsicSize.Min)) {
                    Stat(history.streak.toString(), streakLabel(task, history.streak), Modifier.weight(1f))
                    VerticalDivider(color = colors.outlineVariant)
                    Stat(history.best.toString(), stringResource(R.string.history_best), Modifier.weight(1f))
                    VerticalDivider(color = colors.outlineVariant)
                    Stat(
                        totals.percent?.let { NumberFormat.getPercentInstance(format.locale).format(it / 100.0) } ?: "–",
                        stringResource(R.string.history_rate_month, format.monthName(month)),
                        Modifier.weight(1f),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = RangeSpace.s1).padding(top = RangeSpace.s4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { go(-1) }, enabled = month > first) {
                    Icon(RangeIcons.ChevronLeft, contentDescription = stringResource(R.string.history_previous))
                }
                AnimatedContent(
                    month,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    transitionSpec = { rollBy() },
                    contentAlignment = Alignment.Center,
                    label = "monthTitle",
                ) { shown ->
                    Text(format.month(shown, today), modifier = Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                }
                IconButton(onClick = { go(1) }, enabled = end < today) {
                    Icon(RangeIcons.ChevronRight, contentDescription = stringResource(R.string.history_next))
                }
            }
            RangePeriodPager(month, RangePeriod.Month, onSelect = { selected = it }, first = first, last = today) { page ->
                val marks = remember(history, page) { (0L until page.lengthOfMonth()).associate { page.plusDays(it) to history.mark(page.plusDays(it)) } }
                RangeMonthGrid(page, format.firstDayOfWeek, label = format::weekdayShort) { day ->
                    val isDone = { other: LocalDate -> marks[other] is DayMark.Done }
                    HistoryDay(
                        day,
                        marks[day],
                        today,
                        format,
                        joinsBefore = day.dayOfWeek != format.firstDayOfWeek && isDone(day.minusDays(1)),
                        joinsAfter = day.dayOfWeek != format.firstDayOfWeek.minus(1) && isDone(day.plusDays(1)),
                        onOpen = { onOpenDay(day) },
                    )
                }
            }
            if (task.repeat?.afterDone != true && totals.days > 0) {
                val parts = listOfNotNull(
                    stringResource(R.string.detail_progress, totals.done, totals.days),
                    totals.partDone.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.history_part_done, it, it) },
                    totals.missed.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.history_missed, it, it) },
                    totals.skipped.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.history_skipped, it, it) },
                )
                Text(
                    parts.joinToString(" · "),
                    modifier = Modifier.padding(horizontal = RangeSpace.gutter + 2.dp, vertical = RangeSpace.s4),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = RangeSpace.s3 + 2.dp, vertical = RangeSpace.s3).semantics(mergeDescendants = true) {}) {
        AnimatedContent(value, transitionSpec = { RangeMotion.roll(up = true) }, label = "stat") { shown ->
            Text(shown, style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"), maxLines = 1)
        }
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A small mark for one day: whole when done, from the bottom a slice per tick when part done, an outline when missed, faint while still to come. */
private fun DrawScope.drawMark(mark: DayMark, done: Color, idle: Color, missed: Color, corner: CornerRadius) {
    when (mark) {
        is DayMark.Done -> drawRoundRect(done, cornerRadius = corner)
        is DayMark.Part -> drawPart(mark, done, idle, Offset.Zero, size, corner)
        DayMark.Missed -> {
            val width = 1.dp.toPx()
            drawRoundRect(missed, topLeft = Offset(width / 2, width / 2), size = Size(size.width - width, size.height - width), cornerRadius = corner, style = Stroke(width))
        }
        DayMark.Skipped, DayMark.Due -> drawRoundRect(idle, cornerRadius = corner)
    }
}

private fun DrawScope.drawPart(mark: DayMark.Part, done: Color, idle: Color, topLeft: Offset, area: Size, corner: CornerRadius) {
    drawRoundRect(idle, topLeft, area, corner)
    val share = mark.ticks.toFloat() / mark.steps.coerceAtLeast(1)
    clipPath(Path().apply { addRoundRect(RoundRect(Rect(topLeft, area), corner)) }) {
        drawRect(done, topLeft = Offset(topLeft.x, topLeft.y + area.height * (1 - share)), size = Size(area.width, area.height * share))
    }
}

/**
 * One day of the month. A done one is a soft square of the accent that reaches the done days
 * either side of it ([joinsBefore], [joinsAfter]); a missed one is red and a skipped one outlined;
 * today is framed as a selection.
 */
@Composable
private fun HistoryDay(
    day: LocalDate,
    mark: DayMark?,
    today: LocalDate,
    format: TaskFormat,
    joinsBefore: Boolean,
    joinsAfter: Boolean,
    onOpen: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val status = when (mark) {
        is DayMark.Done -> stringResource(R.string.history_day_done)
        is DayMark.Part -> stringResource(R.string.detail_progress, mark.ticks, mark.steps)
        DayMark.Missed -> stringResource(R.string.history_day_missed)
        DayMark.Skipped -> stringResource(R.string.history_day_skipped)
        DayMark.Due, null -> null
    }
    val description = listOfNotNull(format.header(day), status).joinToString(", ")
    Box(
        Modifier.fillMaxWidth().height(SQUARE).drawBehind {
            val corner = CornerRadius(CORNER.toPx())
            val square = SQUARE.toPx()
            val inset = (size.width - square) / 2
            when (mark) {
                is DayMark.Done -> {
                    val left = if (joinsBefore) 0f else inset
                    val right = if (joinsAfter) size.width else size.width - inset
                    val before = if (joinsBefore) CornerRadius.Zero else corner
                    val after = if (joinsAfter) CornerRadius.Zero else corner
                    val band = RoundRect(Rect(left, 0f, right, size.height), topLeft = before, topRight = after, bottomRight = after, bottomLeft = before)
                    drawPath(Path().apply { addRoundRect(band) }, colors.primaryContainer)
                }
                is DayMark.Part -> drawPart(mark, colors.primaryContainer, colors.surfaceContainer, Offset(inset, 0f), Size(square, square), corner)
                DayMark.Missed -> drawRoundRect(colors.errorContainer, Offset(inset, 0f), Size(square, square), corner)
                DayMark.Skipped -> {
                    val width = 1.dp.toPx()
                    drawRoundRect(colors.outlineVariant, Offset(inset + width / 2, width / 2), Size(square - width, square - width), corner, style = Stroke(width))
                }
                DayMark.Due, null -> Unit
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(SQUARE)
                .then(if (day == today) Modifier.rangeSelectionFrame() else Modifier)
                .clip(RoundedCornerShape(CORNER))
                .clickable(enabled = day <= today, role = Role.Button, onClick = onOpen)
                .clearAndSetSemantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = if (mark is DayMark.Done || mark == DayMark.Missed || day == today) FontWeight.SemiBold else FontWeight.Medium,
                color = when (mark) {
                    is DayMark.Done -> colors.onPrimaryContainer
                    is DayMark.Part -> colors.onSurface
                    DayMark.Missed -> colors.onErrorContainer
                    DayMark.Skipped, DayMark.Due -> colors.onSurfaceVariant
                    null -> colors.onSurface.copy(alpha = 0.38f)
                },
            )
        }
    }
}

private val SQUARE = 40.dp
private val CORNER = 9.dp
