package dev.freeranger.range.tasks.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.freeranger.range.tasks.data.Completion
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.data.TaskRepository
import dev.freeranger.range.tasks.data.UndoStack
import dev.freeranger.range.tasks.data.Undoable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

class TaskDetailViewModel(
    private val id: Long,
    private val repository: TaskRepository,
    private val undo: UndoStack,
    /** Outlives this screen, for changes made right before leaving it. */
    private val appScope: CoroutineScope,
) : ViewModel() {
    /** Keeps the task it last had once it's deleted, so the page doesn't go blank as it slides away. */
    val task: StateFlow<Task?> = repository.task(id).filterNotNull().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The task's finished and part-done days, for its record. */
    val history: StateFlow<List<Completion>> = repository.history(id).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The text being saved, which a tick or delete waits for, so undoing that never brings back the old words. */
    private var saving: Job? = null

    /** Saves the title and details as typed on the page. */
    fun editText(title: String, details: String) {
        saving = appScope.launch { repository.editText(id, title, details) }
    }

    fun setSchedule(schedule: Schedule?) {
        appScope.launch { repository.setSchedule(id, schedule) }
    }

    /**
     * Ticks off once, like the list's checkbox. If that finished the task for its day, [onDayDone]
     * leaves for the list, whose snackbar offers Undo; a tick that didn't has Undo on the page.
     */
    fun check(onDayDone: () -> Unit) {
        viewModelScope.launch {
            saving?.join()
            val before = repository.check(id) ?: return@launch
            val after = repository.get(id) ?: return@launch
            if (after == before || !after.isDone(LocalDate.now())) return@launch
            undo.push(Undoable.Tick(before, after))
            onDayDone()
        }
    }

    /** Skips the [day] the repeat is on and leaves for the list with [onSkipped], where it can be undone. */
    fun skip(day: LocalDate, onSkipped: () -> Unit) {
        viewModelScope.launch {
            saving?.join()
            undo.push(Undoable.Skip(repository.skip(id, day) ?: return@launch))
            onSkipped()
        }
    }

    /** Takes back one tick. */
    fun uncheck() {
        viewModelScope.launch { repository.uncheck(id) }
    }

    fun reopen() {
        viewModelScope.launch { repository.reopen(id) }
    }

    /** Deletes the task; the list offers Undo. */
    fun delete() {
        appScope.launch {
            saving?.join()
            repository.delete(id)?.let { undo.push(Undoable.Delete(it)) }
        }
    }
}
