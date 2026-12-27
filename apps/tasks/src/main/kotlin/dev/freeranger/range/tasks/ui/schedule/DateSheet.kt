package dev.freeranger.range.tasks.ui.schedule

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.freeranger.range.tasks.R
import dev.freeranger.range.tasks.ui.common.rememberTaskFormat
import dev.freeranger.range.ui.components.RangeCalendar
import dev.freeranger.range.ui.components.RangeDays
import dev.freeranger.range.ui.components.RangeSegmentedControl
import dev.freeranger.range.ui.theme.RangeSpace
import java.time.LocalDate

/**
 * Picks a day from a calendar; tapping one picks it and closes. With [onAnytime], for a task's own
 * date, there are shortcuts above it for today, tomorrow and, unless it repeats, no date at all.
 */
@Composable
fun DateSheet(
    title: String,
    selected: LocalDate?,
    today: LocalDate,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    onAnytime: (() -> Unit)? = null,
    canBeAnytime: Boolean = true,
    first: LocalDate = RangeDays.first,
) {
    val format = rememberTaskFormat()
    // Shows the pick while the sheet slides away.
    var picked by remember { mutableStateOf(selected) }
    PropertySheet(title, onDismiss) { close ->
        val pick = { day: LocalDate ->
            picked = day
            close { onPick(day) }
        }
        if (onAnytime != null) {
            RangeSegmentedControl(
                options = listOfNotNull(R.string.date_today, R.string.date_tomorrow, R.string.section_anytime.takeIf { canBeAnytime }).map { stringResource(it) },
                selected = when (picked) {
                    today -> 0
                    today.plusDays(1) -> 1
                    null -> 2
                    else -> -1
                },
                onSelect = {
                    if (it == 2) {
                        picked = null
                        close(onAnytime)
                    } else {
                        pick(today.plusDays(it.toLong()))
                    }
                },
                modifier = Modifier.padding(horizontal = RangeSpace.s4).padding(bottom = RangeSpace.s2),
                track = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
        }
        RangeCalendar(
            selected = picked,
            today = today,
            firstDayOfWeek = format.firstDayOfWeek,
            onSelect = pick,
            text = format.calendar,
            first = first,
            modifier = Modifier.padding(horizontal = RangeSpace.s1).padding(bottom = RangeSpace.s4),
        )
    }
}
