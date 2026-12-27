package dev.freeranger.range.tasks.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Something just done to a task that can still be taken back. */
sealed interface Undoable {
    /** A tick, with the task as it was [before], or the gone day it was logged for after the fact. */
    data class Tick(val before: Task, val after: Task, val backfilled: Backfilled? = null) : Undoable

    /** A skipped day, with the task as it was [before]. */
    data class Skip(val before: Task) : Undoable

    data class Delete(val deleted: Deleted) : Undoable
}

/**
 * What can still be taken back, from the list or a task's page. The list offers the latest in its
 * snackbar, and undoing that one offers the one before, so quick ticks in a row can all be undone.
 */
class UndoStack(private val repository: TaskRepository) {
    private val steps = MutableStateFlow(emptyList<Undoable>())

    val latest: Flow<Undoable?> = steps.map { it.lastOrNull() }.distinctUntilChanged()

    fun push(step: Undoable) = steps.update { it + step }

    /** Takes [step] back and leaves the ones before it. */
    suspend fun undo(step: Undoable) {
        when (step) {
            is Undoable.Tick -> step.backfilled?.let { repository.unbackfill(it) } ?: repository.restore(step.before)
            is Undoable.Skip -> repository.restore(step.before)
            is Undoable.Delete -> repository.restore(step.deleted)
        }
        steps.update { all -> all.toMutableList().apply { removeAt(lastIndexOf(step).takeIf { it >= 0 } ?: return@update all) } }
    }

    /** The offer has gone by, so nothing more can be undone. */
    fun clear() = steps.update { emptyList() }
}
