package dev.freeranger.range.tasks.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.freeranger.range.tasks.data.Completion
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.data.TaskRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

class TaskDetailViewModel(
    private val id: Long,
    private val repository: TaskRepository,
    /** Outlives this screen, for changes made right before leaving it. */
    private val appScope: CoroutineScope,
) : ViewModel() {
    val task: StateFlow<Task?> = repository.task(id).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The task's finished and part-done days, for its record. */
    val history: StateFlow<List<Completion>> = repository.history(id).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Saves the title and details as typed on the page. */
    fun editText(title: String, details: String) {
        appScope.launch { repository.editText(id, title, details) }
    }

    /** Saves a schedule from the sheet; [endNow] ends a repeat whose new end is behind it. */
    fun setSchedule(schedule: Schedule?, endNow: Boolean) {
        appScope.launch { repository.setSchedule(id, schedule, endNow) }
    }

    /** Ticks off once, like the list's checkbox. [onDayDone] runs if that finished the task for today. */
    fun check(onDayDone: () -> Unit) {
        viewModelScope.launch {
            repository.check(id)
            val after = repository.get(id) ?: return@launch
            if (after.isDone(LocalDate.now())) onDayDone()
        }
    }

    /** Takes back one tick. */
    fun uncheck() {
        viewModelScope.launch { repository.uncheck(id) }
    }

    fun reopen() {
        viewModelScope.launch { repository.reopen(id) }
    }
}
