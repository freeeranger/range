package dev.freeranger.range.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.cellOffset
import dev.freeranger.range.ui.theme.cellWidth
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * A week of days, swiped a week at a time: weekday above the date, the selected day filled with
 * the accent, today's date in the accent, [faded] days grayed out (by default those already
 * gone), and a dot under days that have something on them. Days after [last] can't be picked.
 * Swiping to another week selects the same weekday there. [label] gives the short weekday;
 * [describe] the full date read out by screen readers.
 */
@Composable
fun RangeWeekStrip(
    selected: LocalDate,
    today: LocalDate,
    firstDayOfWeek: DayOfWeek,
    onSelect: (LocalDate) -> Unit,
    label: (LocalDate) -> String,
    describe: (LocalDate) -> String,
    marked: (LocalDate) -> Boolean,
    modifier: Modifier = Modifier,
    last: LocalDate = RangeDays.last,
    faded: (LocalDate) -> Boolean = { it < today },
) {
    fun LocalDate.weekStart(): LocalDate = with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
    val origin = RangeDays.first.weekStart()
    fun pageOf(day: LocalDate) = ChronoUnit.WEEKS.between(origin, day.coerceIn(RangeDays.first, last).weekStart()).toInt()

    val state = rememberPagerState(initialPage = pageOf(selected)) { pageOf(last) + 1 }
    FollowSelection(state, pageOf(selected)) { page ->
        val weekday = ChronoUnit.DAYS.between(selected.weekStart(), selected)
        onSelect(origin.plusWeeks(page.toLong()).plusDays(weekday).coerceIn(RangeDays.first, last))
    }

    HorizontalPager(state, modifier, key = { it }) { page ->
        val start = origin.plusWeeks(page.toLong())
        val index = ChronoUnit.DAYS.between(start, selected).toInt()
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            // The selected day's fill is one block that slides from day to day.
            if (index in 0..6) {
                val x by animateDpAsState(cellOffset(maxWidth, 7, CELL_GAP, index), RangeMotion.slide(), label = "selectedDay")
                Box(
                    Modifier
                        .matchParentSize()
                        .wrapContentWidth(Alignment.Start)
                        .offset(x = x)
                        .width(cellWidth(maxWidth, 7, CELL_GAP))
                        .background(MaterialTheme.colorScheme.primaryFixed, MaterialTheme.shapes.medium),
                )
            }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(CELL_GAP),
        ) {
            for (offset in 0L until 7L) {
                val day = start.plusDays(offset)
                DayCell(
                    weekday = label(day),
                    number = day.dayOfMonth.toString(),
                    description = describe(day),
                    selected = day == selected,
                    today = day == today,
                    faded = faded(day) || day > last,
                    enabled = day in RangeDays.first..last,
                    marked = marked(day),
                    onClick = { onSelect(day) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        }
    }
}

@Composable
private fun DayCell(
    weekday: String,
    number: String,
    description: String,
    selected: Boolean,
    today: Boolean,
    faded: Boolean,
    enabled: Boolean,
    marked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    // Only a day that can't be picked looks disabled. One that has gone still opens, so its date
    // steps back to the grey of the weekdays and no further.
    val content by animateColorAsState(
        when {
            selected -> colors.onPrimaryFixed
            today -> colors.primary
            !enabled -> colors.onSurface.copy(alpha = DISABLED_ALPHA)
            faded -> colors.onSurfaceVariant
            else -> colors.onSurface
        },
        label = "dayContent",
    )
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected = selected, enabled = enabled, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            weekday,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected || !enabled) content else colors.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            number,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = if (today || selected) FontWeight.SemiBold else FontWeight.Medium,
            color = content,
        )
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(if (marked) content.copy(alpha = if (selected) 1f else 0.6f) else Color.Transparent),
        )
    }
}

private const val DISABLED_ALPHA = 0.38f
private val CELL_GAP = 4.dp
