package dev.freeranger.range.tasks.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.freeranger.range.tasks.R
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.ui.common.rememberNotificationPermissionRequest
import dev.freeranger.range.tasks.ui.common.rememberTaskFormat
import dev.freeranger.range.tasks.ui.schedule.ScheduleSheet
import dev.freeranger.range.ui.components.RangeCardDivider
import dev.freeranger.range.ui.components.RangeMainButton
import dev.freeranger.range.ui.components.RangePropertyRow
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeSpace
import kotlinx.coroutines.launch
import java.time.LocalDate

/** The quick-add sheet behind the + button: a title, optional details, a day picked with one tap, and times and repeat if wanted. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewTaskSheet(
    today: LocalDate,
    /** Pre-fills the date, for tasks added while looking at a future day. */
    initialDate: LocalDate? = null,
    onSave: (title: String, details: String, schedule: Schedule?) -> Unit,
    onDismiss: () -> Unit,
    autoFocus: Boolean = true,
) {
    val format = rememberTaskFormat()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val title = rememberTextFieldState()
    val details = rememberTextFieldState()
    var schedule by remember { mutableStateOf(initialDate?.let { Schedule(it) }) }
    var editingSchedule by remember { mutableStateOf(false) }
    val requestNotifications = rememberNotificationPermissionRequest()
    val focus = remember { FocusRequester() }

    val save = {
        if (title.text.isNotBlank()) {
            onSave(title.text.toString(), details.text.toString(), schedule)
            scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
        }
    }
    val tomorrow = today.plusDays(1)
    // A day chip keeps the times and repeat already picked, moving the repeat to start that day.
    val onDay = { date: LocalDate? ->
        schedule = date?.let { day -> schedule?.let { it.copy(date = day, repeat = it.repeat?.copy(anchor = day)) } ?: Schedule(day) }
    }
    // Borderless fields: the sheet is the field.
    val bare = TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
    )
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = RangeSpace.s1)
                .padding(bottom = RangeSpace.s4),
        ) {
            TextField(
                state = title,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus),
                placeholder = { Text(stringResource(R.string.new_task_title), style = MaterialTheme.typography.headlineSmall) },
                textStyle = MaterialTheme.typography.headlineSmall,
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                onKeyboardAction = { save() },
                colors = bare,
            )
            TextField(
                state = details,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.new_task_details)) },
                textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = bare,
            )
            val date = schedule?.date
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = RangeSpace.s3)
                    .padding(top = RangeSpace.s2),
                horizontalArrangement = Arrangement.spacedBy(RangeSpace.s2),
            ) {
                FilterChip(date == today, onClick = { onDay(today) }, label = { Text(stringResource(R.string.date_today)) }, colors = chipColors, border = null)
                FilterChip(date == tomorrow, onClick = { onDay(tomorrow) }, label = { Text(stringResource(R.string.date_tomorrow)) }, colors = chipColors, border = null)
                val other = date != null && date != today && date != tomorrow
                FilterChip(
                    other,
                    onClick = { editingSchedule = true },
                    label = { Text(if (other) format.day(date, today) else stringResource(R.string.new_task_pick_day)) },
                    leadingIcon = { Icon(RangeIcons.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    colors = chipColors,
                    border = null,
                )
                FilterChip(date == null, onClick = { onDay(null) }, label = { Text(stringResource(R.string.section_anytime)) }, colors = chipColors, border = null)
            }
            Surface(
                Modifier.fillMaxWidth().padding(horizontal = RangeSpace.s3).padding(top = RangeSpace.s4),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column {
                    val current = schedule
                    RangePropertyRow(
                        RangeIcons.Schedule,
                        stringResource(R.string.property_time),
                        current?.times?.takeIf { it.isNotEmpty() }?.joinToString(", ", transform = format::time) ?: stringResource(R.string.property_none),
                        onClick = { editingSchedule = true },
                    )
                    RangeCardDivider(inset = 52.dp)
                    RangePropertyRow(
                        RangeIcons.Repeat,
                        stringResource(R.string.schedule_repeat),
                        current?.repeat?.let { format.repeat(it, today) } ?: stringResource(R.string.property_never),
                        onClick = { editingSchedule = true },
                    )
                }
            }
            RangeMainButton(
                stringResource(R.string.new_task_add),
                onClick = save,
                enabled = title.text.isNotBlank(),
                modifier = Modifier.padding(horizontal = RangeSpace.s3).padding(top = RangeSpace.s4),
            )
        }
    }

    if (autoFocus) LaunchedEffect(Unit) { focus.requestFocus() }

    if (editingSchedule) {
        ScheduleSheet(
            initial = schedule,
            today = today,
            onDone = {
                schedule = it
                requestNotifications()
            },
            onDismiss = { editingSchedule = false },
        )
    }
}
