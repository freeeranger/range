package dev.freeranger.range.tasks.ui.schedule

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.freeranger.range.tasks.LocalAllDayReminder
import dev.freeranger.range.tasks.R
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.ui.common.rememberTaskFormat
import dev.freeranger.range.ui.components.RangeCardDivider
import dev.freeranger.range.ui.components.RangeSectionHeader
import dev.freeranger.range.ui.components.RangeSegmentedControl
import dev.freeranger.range.ui.components.RangeTimePickerDialog
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

private sealed interface TimeEdit {
    data object New : TimeEdit
    data class Existing(val time: LocalTime) : TimeEdit
}

/**
 * Whether a task reminds and when: at the times picked, or without any at the usual one from
 * Settings. With several, they are a tick each, or all remind about the same one. A task without
 * a day has nothing to remind on, so turning it on gives it the first day that still has the time ahead.
 */
@Composable
fun ReminderSheet(initial: Schedule?, now: LocalDateTime, onDone: (Schedule?) -> Unit, onDismiss: () -> Unit) {
    val format = rememberTaskFormat()
    val usual = LocalAllDayReminder.current
    var on by remember { mutableStateOf(initial?.remind == true) }
    var times by remember { mutableStateOf(initial?.times.orEmpty()) }
    var tickOnce by remember { mutableStateOf(initial?.tickOnce == true) }
    var editing by remember { mutableStateOf<TimeEdit?>(null) }

    val today = now.toLocalDate()
    fun result(): Schedule? {
        val several = times.size > 1
        if (initial != null) return initial.copy(remind = on, times = times.takeIf { on }.orEmpty(), tickOnce = tickOnce && on && several)
        if (!on) return null
        val schedule = Schedule(today, times, tickOnce = tickOnce && several)
        return if (schedule.willRemind(now, usual)) schedule else schedule.copy(date = today.plusDays(1))
    }

    PropertySheet(stringResource(R.string.property_reminder), onDismiss, onDone = { result().let { if (it != initial) onDone(it) } }) {
        SheetCard {
            SheetRow(
                RangeIcons.Notifications,
                stringResource(R.string.reminder_on),
                Modifier.toggleable(value = on, role = Role.Switch) { on = it },
            ) { Switch(checked = on, onCheckedChange = null) }
        }
        AnimatedVisibility(
            on,
            enter = expandVertically(RangeMotion.grow()) + fadeIn(),
            exit = shrinkVertically(RangeMotion.grow()) + fadeOut(),
        ) {
            Column {
                SheetCard(Modifier.padding(top = RangeSpace.s3)) {
                    if (times.isEmpty()) {
                        SheetRow(
                            RangeIcons.Schedule,
                            format.time(usual),
                            Modifier.clickable(role = Role.Button) { editing = TimeEdit.Existing(usual) },
                        ) {
                            Text(stringResource(R.string.reminder_usual_time), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Icon(RangeIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        times.forEach { time ->
                            SheetRow(RangeIcons.Schedule, format.time(time), Modifier.clickable(role = Role.Button) { editing = TimeEdit.Existing(time) }) {
                                IconButton(onClick = { times = times - time }) {
                                    Icon(
                                        RangeIcons.Close,
                                        contentDescription = stringResource(R.string.reminder_remove_time, format.time(time)),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            RangeCardDivider(inset = 52.dp)
                        }
                        SheetRow(
                            RangeIcons.Add,
                            stringResource(R.string.reminder_add_time),
                            Modifier.clickable(role = Role.Button) { editing = TimeEdit.New },
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                val schedule = result()
                val hint = when {
                    initial == null && schedule != null -> stringResource(R.string.reminder_sets_day, format.dayInline(schedule.date, today))
                    schedule?.willRemind(now, usual) == false -> stringResource(if (times.size > 1) R.string.reminder_passed_several else R.string.reminder_passed)
                    else -> null
                }
                if (hint != null) {
                    Text(
                        hint,
                        modifier = Modifier.padding(horizontal = RangeSpace.gutter + RangeSpace.s1).padding(top = RangeSpace.s3),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (times.size > 1) {
                    RangeSectionHeader(stringResource(R.string.reminder_ticks))
                    RangeSegmentedControl(
                        options = listOf(stringResource(R.string.reminder_ticks_once), stringResource(R.string.reminder_ticks_each, times.size)),
                        selected = if (tickOnce) 0 else 1,
                        onSelect = { tickOnce = it == 0 },
                        modifier = Modifier.padding(horizontal = RangeSpace.s4),
                        track = MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                }
            }
        }
    }

    editing?.let { edit ->
        RangeTimePickerDialog(
            initial = when (edit) {
                is TimeEdit.Existing -> edit.time
                TimeEdit.New -> now.toLocalTime().plusHours(1).truncatedTo(ChronoUnit.HOURS)
            },
            title = stringResource(R.string.reminder_select_time),
            confirmText = stringResource(R.string.dialog_ok),
            dismissText = stringResource(R.string.dialog_cancel),
            onConfirm = { picked ->
                val others = if (edit is TimeEdit.Existing) times - edit.time else times
                times = (others + picked).distinct().sorted()
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}

/** A row of a sheet's card, like a property row but with room for a [description] under its text and ending in whatever [trailing] it needs. */
@Composable
internal fun SheetRow(
    icon: ImageVector?,
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    description: String? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = RangeSpace.s4, end = RangeSpace.s2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) {
            val tint = if (color == MaterialTheme.colorScheme.onSurface) MaterialTheme.colorScheme.onSurfaceVariant else color
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = color)
            if (description != null) {
                Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing()
    }
}
