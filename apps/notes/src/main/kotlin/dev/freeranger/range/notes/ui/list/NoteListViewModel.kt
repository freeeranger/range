package dev.freeranger.range.notes.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.freeranger.range.notes.data.Note
import dev.freeranger.range.notes.data.NoteRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NoteListState(
    /** Pinned first, then the most recently edited. */
    val notes: List<Note> = emptyList(),
    /** False until the database has answered, so the empty state doesn't flash on launch. */
    val loaded: Boolean = false,
    /** Whether there are deleted notes that can still be put back. */
    val hasDeleted: Boolean = false,
)

class NoteListViewModel(private val repository: NoteRepository) : ViewModel() {
    // A note just started has nothing in it yet; it shows once something is written.
    val state: StateFlow<NoteListState> = combine(repository.notes, repository.deleted) { notes, deleted ->
        NoteListState(notes.filterNot { it.isBlank }, loaded = true, hasDeleted = deleted.isNotEmpty())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NoteListState())

    private val deletions = Channel<List<Long>>(Channel.CONFLATED)

    /** The ids of notes just deleted together, for the Undo snackbar. */
    val deleted: Flow<List<Long>> = deletions.receiveAsFlow()

    /** Starts a note and hands its id to [open]. */
    fun create(open: (Long) -> Unit) {
        viewModelScope.launch { open(repository.create(checklist = false)) }
    }

    fun setPinned(ids: Set<Long>, pinned: Boolean) {
        viewModelScope.launch { repository.setPinned(ids, pinned) }
    }

    fun delete(ids: Set<Long>) {
        viewModelScope.launch {
            // A note deleted before anything was written in it is just gone: nothing to undo.
            repository.delete(ids).takeIf { it.isNotEmpty() }?.let { deletions.send(it) }
        }
    }

    fun undoDelete(ids: List<Long>) {
        viewModelScope.launch { repository.restore(ids) }
    }
}
