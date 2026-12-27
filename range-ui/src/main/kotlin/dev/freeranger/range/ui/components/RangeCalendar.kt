package dev.freeranger.range.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.freeranger.range.ui.R
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace
import java.time.DayOfWeek
import java.time.LocalDate

/** How [RangeCalendar] writes its dates, from the app's own formatter. */
class RangeCalendarText(
    /** "Fri", above the days. */
    val weekday: (LocalDate) -> String,
    /** "October 2026", above the month. */
    val month: (LocalDate) -> String,
    /** "Oct", when picking another month. */
    val monthShort: (LocalDate) -> String,
    /** "Friday, October 23", read out by screen readers. */
    val describe: (LocalDate) -> String,
)

/**
 * A month to pick a day from, in the look of the week strip: the [selected] day filled with the
 * accent, today's date in the accent, days before [first] out of reach. Swipe or use the arrows for
 * another month; tapping the month's name picks one of any year. [marked] days get a dot, as in
 * the week strip, and [onMonth] hears which month is on show. It's as tall as the longest month, so
 * what's around it stays put, unless there's more under it that should close up: then [hugMonth].
 * Material's has round days and its own idea of margins.
 */
@Composable
fun RangeCalendar(
    selected: LocalDate?,
    today: LocalDate,
    firstDayOfWeek: DayOfWeek,
    onSelect: (LocalDate) -> Unit,
    text: RangeCalendarText,
    modifier: Modifier = Modifier,
    first: LocalDate = RangeDays.first,
    last: LocalDate = RangeDays.last,
    marked: (LocalDate) -> Boolean = { false },
    onMonth: (LocalDate) -> Unit = {},
    hugMonth: Boolean = false,
) {
    var month by rememberSaveable { mutableStateOf((selected ?: today).coerceIn(first, last).withDayOfMonth(1)) }
    var pickingMonth by rememberSaveable { mutableStateOf(false) }
    val firstMonth = first.withDayOfMonth(1)
    val lastMonth = last.withDayOfMonth(1)
    val step = if (pickingMonth) 12L else 1L
    val go = { by: Long -> month = month.plusMonths(by).coerceIn(firstMonth, lastMonth) }
    val tellMonth by rememberUpdatedState(onMonth)
    LaunchedEffect(month) { tellMonth(month) }

    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = RangeSpace.s2, end = RangeSpace.s1), verticalAlignment = Alignment.CenterVertically) {
            val rotation by animateFloatAsState(if (pickingMonth) 180f else 0f, RangeMotion.slide(), label = "monthChevron")
            Row(
                Modifier
                    .heightIn(min = 44.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.range_calendar_pick_month)) { pickingMonth = !pickingMonth }
                    .padding(horizontal = RangeSpace.s2)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RangeSpace.s1),
            ) {
                Text(if (pickingMonth) month.year.toString() else text.month(month), style = MaterialTheme.typography.titleMedium)
                Icon(
                    RangeIcons.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = rotation },
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { go(-step) }, enabled = month > firstMonth) {
                Icon(RangeIcons.ChevronLeft, contentDescription = stringResource(R.string.range_previous))
            }
            IconButton(onClick = { go(step) }, enabled = month < lastMonth) {
                Icon(RangeIcons.ChevronRight, contentDescription = stringResource(R.string.range_next))
            }
        }
        Box(if (hugMonth) Modifier.animateContentSize(RangeMotion.grow()) else Modifier.heightIn(min = 44.dp * 6 + 32.dp)) {
            AnimatedContent(pickingMonth, transitionSpec = { RangeMotion.swap() using SizeTransform(clip = false) }, label = "calendar") { months ->
                if (months) {
                    MonthsOfYear(month, today, firstMonth, lastMonth, text.monthShort) {
                        month = it
                        pickingMonth = false
                    }
                } else {
                    RangePeriodPager(month, RangePeriod.Month, onSelect = { month = it }, first = first, last = last) { page ->
                        RangeMonthGrid(page, firstDayOfWeek, text.weekday) { day ->
                            CalendarCell(
                                day.dayOfMonth.toString(),
                                description = text.describe(day),
                                selected = day == selected,
                                current = day == today,
                                enabled = day in first..last,
                                onClick = { onSelect(day) },
                                modifier = Modifier.size(40.dp),
                                marked = marked(day),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthsOfYear(
    selected: LocalDate,
    today: LocalDate,
    first: LocalDate,
    last: LocalDate,
    label: (LocalDate) -> String,
    onSelect: (LocalDate) -> Unit,
) {
    Column(Modifier.padding(horizontal = RangeSpace.s3).padding(top = RangeSpace.s2), verticalArrangement = Arrangement.spacedBy(RangeSpace.s3)) {
        for (row in 0 until 4) {
            Row(horizontalArrangement = Arrangement.spacedBy(RangeSpace.s2)) {
                for (column in 0 until 3) {
                    val month = selected.withMonth(row * 3 + column + 1)
                    CalendarCell(
                        label(month),
                        description = null,
                        selected = month == selected,
                        current = month == today.withDayOfMonth(1),
                        enabled = month in first..last,
                        onClick = { onSelect(month) },
                        modifier = Modifier.weight(1f).height(52.dp),
                    )
                }
            }
        }
    }
}

/** A day or month to pick: filled when [selected], in the accent when it's the [current] one, with a dot when [marked]. */
@Composable
private fun CalendarCell(
    text: String,
    description: String?,
    selected: Boolean,
    current: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    marked: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (selected) colors.primaryFixed else colors.primaryFixed.copy(alpha = 0f), RangeMotion.fade(), label = "cellFill")
    val content by animateColorAsState(
        when {
            selected -> colors.onPrimaryFixed
            !enabled -> colors.onSurface.copy(alpha = 0.38f)
            current -> colors.primary
            else -> colors.onSurface
        },
        RangeMotion.fade(),
        label = "cellText",
    )
    Box(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(fill)
            .selectable(selected = selected, enabled = enabled, role = Role.Button, onClick = onClick)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
            fontWeight = if (selected || current) FontWeight.SemiBold else FontWeight.Normal,
            color = content,
            maxLines = 1,
        )
        if (marked) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 3.dp)
                    .size(4.dp)
                    .background(content.copy(alpha = if (selected) 1f else 0.6f), CircleShape),
            )
        }
    }
}
