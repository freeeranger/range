package dev.freeranger.range.tasks.ui.list

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.freeranger.range.tasks.LocalAllDayReminder
import dev.freeranger.range.tasks.R
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.data.onFirstDay
import dev.freeranger.range.tasks.ui.common.rememberTaskFormat
import dev.freeranger.range.tasks.ui.schedule.DateSheet
import dev.freeranger.range.tasks.ui.schedule.OpenSheet
import dev.freeranger.range.tasks.ui.schedule.ReminderSheet
import dev.freeranger.range.tasks.ui.schedule.RepeatSheet
import dev.freeranger.range.tasks.ui.schedule.SheetCard
import dev.freeranger.range.ui.components.RangeCardDivider
import dev.freeranger.range.ui.components.RangeMainButton
import dev.freeranger.range.ui.components.RangePropertyRow
import dev.freeranger.range.ui.components.RangeSegmentedControl
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeSpace
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The quick-add sheet behind the + button: a title, optional details, and the day, today unless
 * another was being looked at. Reminder and Repeat each open their own sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewTaskSheet(
    draft: NewTaskDraft,
    now: LocalDateTime,
    onSave: (title: String, details: String, schedule: Schedule?) -> Unit,
    onDismiss: () -> Unit,
    autoFocus: Boolean = true,
) {
    val format = rememberTaskFormat()
    val usualTime = LocalAllDayReminder.current
    val today = now.toLocalDate()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var open by rememberSaveable { mutableStateOf<OpenSheet?>(null) }
    var saved by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val schedule = draft.schedule

    val save = {
        if (draft.title.text.isNotBlank() && !saved) {
            saved = true
            onSave(draft.title.text.toString(), draft.details.text.toString(), draft.schedule)
            scope.launch { sheetState.hide() }.invokeOnCompletion {
                draft.clear()
                onDismiss()
            }
        }
    }
    // Another day keeps the reminders and repeat already picked, with the repeat starting that day.
    val onDay = { day: LocalDate ->
        draft.schedule = draft.schedule?.let { it.copy(date = day, repeat = it.repeat?.copy(anchor = day)) } ?: Schedule(day)
    }
    // Borderless fields: the sheet is the field.
    val bare = TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
    )

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            TextField(
                state = draft.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = RangeSpace.s1)
                    .focusRequester(focus),
                placeholder = { Text(stringResource(R.string.new_task_title), style = MaterialTheme.typography.headlineSmall) },
                textStyle = MaterialTheme.typography.headlineSmall,
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                onKeyboardAction = { save() },
                colors = bare,
            )
            TextField(
                state = draft.details,
                modifier = Modifier.fillMaxWidth().padding(horizontal = RangeSpace.s1),
                placeholder = { Text(stringResource(R.string.new_task_details)) },
                textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = bare,
            )
            val near = listOf(today, today.plusDays(1))
            RangeSegmentedControl(
                options = listOf(
                    stringResource(R.string.date_today),
                    stringResource(R.string.date_tomorrow),
                    when (schedule?.date) {
                        null -> stringResource(R.string.section_anytime)
                        in near -> stringResource(R.string.new_task_pick_day)
                        else -> format.day(schedule.date, today)
                    },
                ),
                selected = near.indexOf(schedule?.date).takeIf { it >= 0 } ?: 2,
                onSelect = { if (it == 2) open = OpenSheet.Date else onDay(near[it]) },
                modifier = Modifier.padding(horizontal = RangeSpace.s4).padding(top = RangeSpace.s3),
                track = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            SheetCard(Modifier.padding(top = RangeSpace.s3)) {
                RangePropertyRow(
                    RangeIcons.Notifications,
                    stringResource(R.string.property_reminder),
                    when {
                        schedule == null || !schedule.remind -> stringResource(R.string.property_none)
                        schedule.times.isNotEmpty() -> schedule.times.joinToString(", ", transform = format::time)
                        // The usual time may have gone by today: then nothing would come, so it doesn't claim to.
                        schedule.willRemind(now, usualTime) -> format.time(usualTime)
                        else -> stringResource(R.string.property_none)
                    },
                    onClick = { open = OpenSheet.Reminder },
                )
                RangeCardDivider(inset = 52.dp)
                RangePropertyRow(
                    RangeIcons.Repeat,
                    stringResource(R.string.property_repeat),
                    schedule?.repeat?.let { format.repeat(it, today) } ?: stringResource(R.string.property_never),
                    onClick = { open = OpenSheet.Repeat },
                )
            }
        }
        RangeMainButton(
            stringResource(R.string.new_task_add),
            onClick = save,
            enabled = draft.title.text.isNotBlank(),
            modifier = Modifier.padding(horizontal = RangeSpace.s4).padding(top = RangeSpace.s4, bottom = RangeSpace.s4),
        )
    }

    if (autoFocus) LaunchedEffect(Unit) { focus.requestFocus() }

    val close = { open = null }
    when (open) {
        OpenSheet.Date -> DateSheet(
            stringResource(R.string.property_date),
            schedule?.date,
            today,
            onPick = onDay,
            onDismiss = close,
            onAnytime = { draft.schedule = null },
        )
        OpenSheet.Reminder -> ReminderSheet(schedule, now, onDone = { draft.schedule = it }, onDismiss = close)
        OpenSheet.Repeat -> RepeatSheet(schedule, schedule?.date, today, onDone = { draft.schedule = it?.onFirstDay() }, onDismiss = close)
        null -> Unit
    }
}
