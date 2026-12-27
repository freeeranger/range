package dev.freeranger.range.tasks.ui.list

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.freeranger.range.tasks.data.Schedule
import kotlinx.serialization.json.Json
import java.time.LocalDate

/**
 * A task being written in the new-task sheet. The list keeps it, so swiping the sheet away or
 * turning the phone loses nothing: + brings it back until it's added.
 */
@Stable
class NewTaskDraft(title: String = "", details: String = "", schedule: Schedule? = null) {
    val title = TextFieldState(title)
    val details = TextFieldState(details)

    /** Null for a task without a day. */
    var schedule by mutableStateOf(schedule)

    private val isBlank: Boolean get() = title.text.isBlank() && details.text.isBlank()

    /** Opens the draft on [day]'s page. Words already written keep the day they were for; otherwise it starts fresh, on that day. */
    fun open(day: LocalDate) {
        if (isBlank) {
            clear()
            schedule = Schedule(day)
        }
    }

    fun clear() {
        title.clearText()
        details.clearText()
        schedule = null
    }

    companion object {
        @Suppress("UNCHECKED_CAST")
        val Saver: Saver<NewTaskDraft, Any> = Saver(
            save = { arrayListOf(it.title.text.toString(), it.details.text.toString(), Json.encodeToString(it.schedule)) },
            restore = {
                val (title, details, schedule) = it as List<String>
                NewTaskDraft(title, details, Json.decodeFromString<Schedule?>(schedule))
            },
        )
    }
}

@Composable
fun rememberNewTaskDraft(day: LocalDate): NewTaskDraft = rememberSaveable(saver = NewTaskDraft.Saver) { NewTaskDraft(schedule = Schedule(day)) }
