package dev.freeranger.range.tasks.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.freeranger.range.tasks.data.Completion
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.data.TaskRepository
import dev.freeranger.range.tasks.data.UndoStack
import dev.freeranger.range.tasks.data.Undoable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class TaskListState(
    val tasks: List<Task> = emptyList(),
    /** Every finished day, so each day can list what was ticked off on it. */
    val completions: List<Completion> = emptyList(),
    /** False until the database has answered, so the empty state doesn't flash on launch. */
    val loaded: Boolean = false,
)

class TaskListViewModel(private val repository: TaskRepository, private val undo: UndoStack) : ViewModel() {
    val state: StateFlow<TaskListState> = combine(repository.tasks, repository.completions) { tasks, completions ->
        TaskListState(tasks = tasks, completions = completions, loaded = true)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TaskListState())

    fun add(title: String, details: String, schedule: Schedule?) {
        viewModelScope.launch { repository.add(title, details, schedule) }
    }

    /**
     * Ticks off once, or from a past [day]'s page, for that day: the task's own tick if it's still
     * on that day, otherwise the day is logged as done after all.
     */
    fun check(id: Long, day: LocalDate? = null, finishes: Boolean = false) {
        viewModelScope.launch {
            // Long enough for the box to fill before the row moves away.
            if (finishes) delay(FINISH_PAUSE_MS)
            val task = repository.get(id) ?: return@launch
            if (day != null && (task.isCompleted || task.dueDate != day)) {
                repository.backfill(id, day)?.let { undo.push(Undoable.Tick(task, task, it)) }
                return@launch
            }
            val before = repository.check(id, on = day) ?: return@launch
            val after = repository.get(id) ?: return@launch
            if (after != before) undo.push(Undoable.Tick(before, after))
        }
    }

    /** Takes back a finished [day]'s last tick, from the Done rows on that day's page. */
    fun untick(id: Long, day: LocalDate) {
        viewModelScope.launch { repository.untick(id, day) }
    }

    /** Leaves a missed [day] out of a repeat's record. */
    fun skip(id: Long, day: LocalDate) {
        viewModelScope.launch { repository.skip(id, day)?.let { undo.push(Undoable.Skip(it)) } }
    }

    /** Puts a skipped [day] back. */
    fun unskip(id: Long, day: LocalDate) {
        viewModelScope.launch { repository.unskip(id, day) }
    }

    /** Moves repeats whose day is over on to the new one, so today starts fresh. */
    fun leaveGoneDays() {
        viewModelScope.launch { repository.leaveGoneDays() }
    }
}

private const val FINISH_PAUSE_MS = 420L
