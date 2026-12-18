package dev.freeranger.range.tasks.ui.detail

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.freeranger.range.tasks.LocalAppContainer
import dev.freeranger.range.tasks.R
import dev.freeranger.range.tasks.data.Completion
import dev.freeranger.range.tasks.data.HistoryView
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.ui.common.TaskFormat
import dev.freeranger.range.tasks.ui.common.rememberNow
import dev.freeranger.range.tasks.ui.common.rememberTaskFormat
import dev.freeranger.range.ui.components.RangeCard
import dev.freeranger.range.ui.components.RangeCardDivider
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeMonthGrid
import dev.freeranger.range.ui.components.RangePeriod
import dev.freeranger.range.ui.components.RangePeriodPager
import dev.freeranger.range.ui.components.RangeSegmentedControl
import dev.freeranger.range.ui.components.rangeSelectionFrame
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * The row on a repeating task's page that opens its history: the streak so far, the best one and
 * how the last seven days went. Left out until the task has a day behind it.
 */
@Composable
internal fun HistoryRow(task: Task, completions: List<Completion>, today: LocalDate, onClick: () -> Unit) {
    val history = remember(task, completions, today) { TaskHistory(task, completions, today) }
    if (!history.hasRecord) return
    val colors = MaterialTheme.colorScheme
    val headline = if (history.streak > 0) {
        pluralStringResource(R.plurals.history_row_streak, history.streak, history.streak)
    } else {
        stringResource(R.string.history_title)
    }
    RangeCard {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = RangeSpace.s3, end = RangeSpace.s3, top = RangeSpace.s3, bottom = RangeSpace.s3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(40.dp).clip(MaterialTheme.shapes.medium).background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(RangeIcons.Fire, contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = RangeSpace.s3)) {
                Text(headline, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
                if (history.best > 0) {
                    Text(stringResource(R.string.history_row_best, history.best), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
            Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (back in 6L downTo 0L) {
                    val day = today.minusDays(back)
                    val mark = history.mark(day)
                    Canvas(Modifier.size(width = 8.dp, height = 16.dp)) {
                        drawMark(mark, day == today, colors.primary, colors.surfaceContainerHigh, colors.error, corner = 2.dp.toPx())
                    }
                }
            }
            Spacer(Modifier.width(RangeSpace.s2))
            Icon(RangeIcons.ChevronRight, contentDescription = null, tint = colors.outline, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun TaskHistoryRoute(id: Long, onBack: () -> Unit, onOpenDay: (LocalDate) -> Unit) {
    val container = LocalAppContainer.current
    val task by remember(id) { container.repository.task(id) }.collectAsStateWithLifecycle(null)
    val completions by remember(id) { container.repository.history(id) }.collectAsStateWithLifecycle(emptyList())
    val view by container.preferences.historyView.collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    TaskHistoryScreen(
        task = task ?: return,
        completions = completions,
        today = rememberNow().toLocalDate(),
        view = view ?: return,
        onPickView = { scope.launch { container.preferences.setHistoryView(it) } },
        onBack = onBack,
        onOpenDay = onOpenDay,
    )
}

/**
 * A repeating task's history: the streak, the best one and how much of the period shown was done,
 * then that week, month or year. Each day is filled when done, has an arc per tick when part done
 * and a red ring when missed. Arrows or a swipe go back to the task's first period. Tapping a day
 * opens it in the list, where a missed day can still be ticked off; tapping a month of the year
 * opens it in Month. [view] is kept between visits through [onPickView].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskHistoryScreen(
    task: Task,
    completions: List<Completion>,
    today: LocalDate,
    view: HistoryView,
    onPickView: (HistoryView) -> Unit,
    onBack: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    initialDay: LocalDate = today,
) {
    val format = rememberTaskFormat()
    val colors = MaterialTheme.colorScheme
    val history = remember(task, completions, today) { TaskHistory(task, completions, today) }
    var selected by rememberSaveable { mutableStateOf(initialDay) }
    val period = view.period(format.firstDayOfWeek)
    val first = period.start(history.first)
    val start = period.start(selected).coerceIn(first, period.start(today))
    val end = period.plus(start, 1).minusDays(1)
    val totals = history.totals(start, end)
    val go = { by: Long -> selected = period.plus(start, by) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(RangeIcons.ArrowBack, contentDescription = stringResource(R.string.action_back)) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            Text(
                stringResource(R.string.history_title),
                modifier = Modifier.padding(horizontal = RangeSpace.gutter, vertical = RangeSpace.s2),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                task.title,
                modifier = Modifier.padding(horizontal = RangeSpace.gutter),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant,
            )
            RangeSegmentedControl(
                options = HistoryView.entries.map { stringResource(it.label) },
                selected = view.ordinal,
                onSelect = { onPickView(HistoryView.entries[it]) },
                modifier = Modifier.padding(horizontal = RangeCardMargin).padding(top = RangeSpace.s6, bottom = RangeSpace.s3),
            )
            RangeCard {
                Row(Modifier.height(IntrinsicSize.Min)) {
                    Stat(history.streak.toString(), pluralStringResource(R.plurals.history_streak, history.streak), Modifier.weight(1f))
                    VerticalDivider(color = colors.outlineVariant)
                    Stat(history.best.toString(), stringResource(R.string.history_best), Modifier.weight(1f))
                    VerticalDivider(color = colors.outlineVariant)
                    Stat(
                        totals.percent?.let { NumberFormat.getPercentInstance(format.locale).format(it / 100.0) } ?: "–",
                        rateLabel(view, start, today, format),
                        Modifier.weight(1f),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = RangeSpace.s1).padding(top = RangeSpace.s4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { go(-1) }, enabled = start > first) {
                    Icon(RangeIcons.ChevronLeft, contentDescription = stringResource(R.string.history_previous))
                }
                AnimatedContent(
                    when (view) {
                        HistoryView.Week -> format.span(start, end, today)
                        HistoryView.Month -> format.month(start, today)
                        HistoryView.Year -> start.year.toString()
                    },
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    transitionSpec = { RangeMotion.roll(up = true) { it / 3 } },
                    contentAlignment = Alignment.Center,
                    label = "periodTitle",
                ) { title ->
                    Text(title, modifier = Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                }
                IconButton(onClick = { go(1) }, enabled = end < today) {
                    Icon(RangeIcons.ChevronRight, contentDescription = stringResource(R.string.history_next))
                }
            }
            // A pager per view, each with its own pages, giving way to the next when the view changes.
            AnimatedContent(view, transitionSpec = { RangeMotion.swap() using SizeTransform(clip = false) }, label = "historyView") { shown ->
                val shownPeriod = shown.period(format.firstDayOfWeek)
                val shownFirst = shownPeriod.start(history.first)
                val shownStart = shownPeriod.start(selected).coerceIn(shownFirst, shownPeriod.start(today))
                RangePeriodPager(shownStart, shownPeriod, onSelect = { selected = it }, first = shownFirst, last = today) { page ->
                    when (shown) {
                        HistoryView.Week -> WeekPage(page, history, today, format, onOpenDay)
                        HistoryView.Month -> RangeMonthGrid(page, format.firstDayOfWeek, label = format::weekdayShort) { day ->
                            HistoryDay(day, history.mark(day), today, format, onOpen = { onOpenDay(day) }.takeIf { day <= today })
                        }
                        HistoryView.Year -> YearPage(page, history, today, format) { month ->
                            selected = month
                            onPickView(HistoryView.Month)
                        }
                    }
                }
            }
            if (totals.days > 0) {
                val parts = listOfNotNull(
                    pluralStringResource(R.plurals.history_days, totals.days, totals.done, totals.days),
                    totals.partDone.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.history_part_done, it, it) },
                    totals.missed.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.history_missed, it, it) },
                )
                Text(
                    parts.joinToString(" · "),
                    modifier = Modifier.padding(horizontal = RangeSpace.gutter, vertical = RangeSpace.s4),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

private val HistoryView.label: Int
    get() = when (this) {
        HistoryView.Week -> R.string.history_week
        HistoryView.Month -> R.string.history_month
        HistoryView.Year -> R.string.history_year
    }

private fun HistoryView.period(firstDayOfWeek: DayOfWeek): RangePeriod = when (this) {
    HistoryView.Week -> RangePeriod.Week(firstDayOfWeek)
    HistoryView.Month -> RangePeriod.Month
    HistoryView.Year -> RangePeriod.Year
}

/** What the share of days done is for: "this week", "in October", "in 2025". */
@Composable
private fun rateLabel(view: HistoryView, start: LocalDate, today: LocalDate, format: TaskFormat): String = when (view) {
    HistoryView.Week -> stringResource(if (start == RangePeriod.Week(format.firstDayOfWeek).start(today)) R.string.history_rate_this_week else R.string.history_rate_that_week)
    HistoryView.Month -> stringResource(R.string.history_rate_month, format.monthName(start))
    HistoryView.Year -> stringResource(R.string.history_rate_year, start.year.toString())
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = RangeSpace.s3 + 2.dp, vertical = RangeSpace.s3).semantics(mergeDescendants = true) {}) {
        AnimatedContent(value, transitionSpec = { RangeMotion.roll(up = true) }, label = "stat") { shown ->
            Text(shown, style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"), maxLines = 1)
        }
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** A week as a list: each day with its mark, its name and how many of its ticks were done. */
@Composable
private fun WeekPage(start: LocalDate, history: TaskHistory, today: LocalDate, format: TaskFormat, onOpenDay: (LocalDate) -> Unit) {
    val colors = MaterialTheme.colorScheme
    RangeCard(Modifier.padding(top = RangeSpace.s1)) {
        for (offset in 0L until 7L) {
            if (offset > 0) RangeCardDivider(inset = 64.dp)
            val day = start.plusDays(offset)
            val mark = history.mark(day)
            val status = when (mark) {
                is DayMark.Done -> if (mark.steps > 1) {
                    stringResource(R.string.detail_progress, mark.steps, mark.steps)
                } else {
                    stringResource(R.string.history_status_done)
                }
                is DayMark.Part -> stringResource(R.string.detail_progress, mark.ticks, mark.steps)
                DayMark.Missed -> stringResource(R.string.history_status_missed)
                DayMark.Due, null -> null
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = day <= today, role = Role.Button) { onOpenDay(day) }
                    .padding(horizontal = RangeSpace.s3, vertical = 6.dp)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HistoryDay(day, mark, today, format, onOpen = null, size = 36.dp)
                Spacer(Modifier.width(RangeSpace.s4))
                Text(
                    format.weekdayName(day, today),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (day > today || mark == null) colors.onSurfaceVariant else colors.onSurface,
                )
                if (status != null) {
                    Text(
                        status,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (mark == DayMark.Missed) colors.error else colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** A year as twelve small months of dots; tapping one opens it in Month. */
@Composable
private fun YearPage(start: LocalDate, history: TaskHistory, today: LocalDate, format: TaskFormat, onOpenMonth: (LocalDate) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val firstMonth = history.first.withDayOfMonth(1)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = RangeSpace.gutter).padding(top = RangeSpace.s2),
        verticalArrangement = Arrangement.spacedBy(RangeSpace.s4),
    ) {
        for (row in 0 until 3) {
            Row(horizontalArrangement = Arrangement.spacedBy(RangeSpace.s3)) {
                for (column in 0 until 4) {
                    val month = start.plusMonths((row * 4 + column).toLong())
                    val enabled = month in firstMonth..today
                    val totals = history.totals(month, month.plusMonths(1).minusDays(1))
                    val name = format.month(month, today)
                    val description = if (totals.days > 0) {
                        name + ", " + pluralStringResource(R.plurals.history_days, totals.days, totals.done, totals.days)
                    } else {
                        name
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.small)
                            .clickable(enabled = enabled, role = Role.Button) { onOpenMonth(month) }
                            .clearAndSetSemantics { contentDescription = description },
                    ) {
                        Text(
                            format.monthShort(month),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (enabled) colors.onSurfaceVariant else colors.onSurface.copy(alpha = 0.38f),
                            modifier = Modifier.padding(bottom = RangeSpace.s1),
                        )
                        MiniMonth(month, format.firstDayOfWeek, history, today)
                    }
                }
            }
        }
    }
}

/** A month's days as dots in weekday columns, marked like the calendar's days. */
@Composable
private fun MiniMonth(month: LocalDate, firstDayOfWeek: DayOfWeek, history: TaskHistory, today: LocalDate) {
    val colors = MaterialTheme.colorScheme
    val marks = remember(history, month) {
        (0 until month.lengthOfMonth()).map { month.plusDays(it.toLong()).let { day -> day to history.mark(day) } }
    }
    val lead = (month.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
    Canvas(Modifier.fillMaxWidth().aspectRatio(7f / 6f)) {
        val cell = size.width / 7
        val dot = cell * 0.82f
        marks.forEachIndexed { index, (day, mark) ->
            val slot = lead + index
            val topLeft = Offset((slot % 7) * cell + (cell - dot) / 2, (slot / 7) * cell + (cell - dot) / 2)
            translate(topLeft.x, topLeft.y) {
                drawMark(mark, day == today, colors.primary, colors.surfaceContainerHigh, colors.error, Size(dot, dot))
            }
        }
    }
}

/** A small square for one day: filled when done, filled from the bottom a slice per tick when part done, a red outline when missed, faint when still to come. */
private fun DrawScope.drawMark(mark: DayMark?, isToday: Boolean, lit: Color, idle: Color, missed: Color, area: Size = size, corner: Float = area.minDimension * 0.22f) {
    val radius = CornerRadius(corner)
    when (mark) {
        is DayMark.Done -> drawRoundRect(lit, size = area, cornerRadius = radius)
        is DayMark.Part -> {
            drawRoundRect(idle, size = area, cornerRadius = radius)
            val share = mark.ticks.toFloat() / mark.steps.coerceAtLeast(1)
            clipPath(Path().apply { addRoundRect(RoundRect(0f, 0f, area.width, area.height, radius)) }) {
                drawRect(lit, topLeft = Offset(0f, area.height * (1 - share)), size = Size(area.width, area.height * share))
            }
        }
        DayMark.Missed -> {
            val width = (area.minDimension * 0.14f).coerceAtMost(1.5.dp.toPx())
            drawRoundRect(missed, topLeft = Offset(width / 2, width / 2), size = Size(area.width - width, area.height - width), cornerRadius = radius, style = Stroke(width))
        }
        DayMark.Due -> drawRoundRect(idle.copy(alpha = if (isToday) 1f else 0.5f), size = area, cornerRadius = radius)
        null -> Unit
    }
}

/** One day of the calendar as a square: filled when done, filled from the bottom a slice per tick when part done; today framed as a selection. */
@Composable
private fun HistoryDay(day: LocalDate, mark: DayMark?, today: LocalDate, format: TaskFormat, onOpen: (() -> Unit)?, size: Dp = 40.dp) {
    val colors = MaterialTheme.colorScheme
    val status = when (mark) {
        is DayMark.Done -> stringResource(R.string.history_day_done)
        is DayMark.Part -> stringResource(R.string.detail_progress, mark.ticks, mark.steps)
        DayMark.Missed -> stringResource(R.string.history_day_missed)
        DayMark.Due, null -> null
    }
    val description = listOfNotNull(format.header(day), status).joinToString(", ")
    val shape = RoundedCornerShape(9.dp)
    Box(
        Modifier
            .size(size)
            .then(if (day == today) Modifier.rangeSelectionFrame() else Modifier)
            .clip(shape)
            .then(if (onOpen != null) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawMark(mark, day == today, colors.primary, colors.surfaceContainerHigh, colors.error, corner = 9.dp.toPx())
        }
        val filled = mark is DayMark.Done || (mark is DayMark.Part && mark.ticks * 2 >= mark.steps)
        Text(
            day.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = if (mark is DayMark.Done || day == today) FontWeight.SemiBold else FontWeight.Medium,
            color = when {
                filled -> colors.onPrimary
                mark == DayMark.Missed -> colors.error
                mark == null -> colors.onSurface.copy(alpha = 0.38f)
                mark == DayMark.Due -> colors.onSurfaceVariant
                else -> colors.onSurface
            },
        )
    }
}
