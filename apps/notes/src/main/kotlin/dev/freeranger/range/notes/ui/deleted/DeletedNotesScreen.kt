package dev.freeranger.range.notes.ui.deleted

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.freeranger.range.notes.LocalAppContainer
import dev.freeranger.range.notes.R
import dev.freeranger.range.notes.data.Note
import dev.freeranger.range.notes.ui.list.NoteCard
import dev.freeranger.range.notes.ui.list.SelectionAction
import dev.freeranger.range.notes.ui.list.SelectionBar
import dev.freeranger.range.notes.ui.list.animated
import dev.freeranger.range.notes.ui.list.rememberNoteCardStyles
import dev.freeranger.range.notes.ui.list.rememberNoteSelection
import dev.freeranger.range.notes.ui.note.NoteTopBar
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace
import kotlinx.coroutines.launch
import java.time.Instant

@Composable
fun DeletedNotesRoute(onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val container = LocalAppContainer.current
    val notes by produceState<List<Note>?>(null, container) { container.repository.deleted.collect { value = it } }
    DeletedNotesScreen(
        notes = notes,
        now = remember(notes) { Instant.now() },
        onBack = onBack,
        onOpen = onOpen,
        onRestore = { ids -> container.scope.launch { container.repository.restore(ids) } },
        onDeleteForever = { ids -> container.scope.launch { container.repository.deleteForever(ids) } },
    )
}

/**
 * Deleted notes and how long each is still kept, the latest first; null [notes] haven't loaded.
 * Tapping one opens it, and holding picks out several to put back or be rid of, as in the list.
 */
@Composable
fun DeletedNotesScreen(
    notes: List<Note>?,
    now: Instant,
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onRestore: (Set<Long>) -> Unit,
    onDeleteForever: (Set<Long>) -> Unit,
    modifier: Modifier = Modifier,
    initialSelection: Set<Long> = emptySet(),
) {
    val colors = MaterialTheme.colorScheme
    val styles = rememberNoteCardStyles()
    // Until they load, picked notes would seem to be gone.
    var selection by rememberNoteSelection(notes ?: return, initialSelection)
    var confirming by remember { mutableStateOf(false) }
    BackHandler(enabled = selection.isNotEmpty()) { selection = emptySet() }
    val select = { id: Long -> selection = if (id in selection) selection - id else selection + id }

    if (confirming) {
        DeleteForeverDialog(
            count = selection.size,
            onConfirm = {
                confirming = false
                onDeleteForever(selection)
            },
            onDismiss = { confirming = false },
        )
    }

    Scaffold(
        modifier = modifier,
        containerColor = colors.background,
        topBar = { NoteTopBar(onBack) },
        bottomBar = {
            AnimatedVisibility(
                selection.isNotEmpty(),
                enter = slideInVertically(RangeMotion.slide()) { it / 2 } + fadeIn(RangeMotion.fade()),
                exit = slideOutVertically(RangeMotion.slide()) { it / 2 } + fadeOut(RangeMotion.fade()),
            ) {
                SelectionBar(selection.size, onClose = { selection = emptySet() }, Modifier.navigationBarsPadding().padding(bottom = RangeSpace.s4)) {
                    SelectionAction(RangeIcons.RestoreFromTrash, stringResource(R.string.deleted_restore)) { onRestore(selection) }
                    SelectionAction(RangeIcons.Delete, stringResource(R.string.deleted_forever)) { confirming = true }
                }
            }
        },
    ) { padding ->
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = RangeCardMargin,
                end = RangeCardMargin,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + RangeSpace.s6,
            ),
            horizontalArrangement = Arrangement.spacedBy(RangeSpace.s2),
            verticalItemSpacing = RangeSpace.s2,
        ) {
            item(key = "title", span = StaggeredGridItemSpan.FullLine) {
                Column(Modifier.padding(horizontal = RangeSpace.s1 + 2.dp).padding(bottom = RangeSpace.s4)) {
                    Text(
                        stringResource(R.string.deleted_title),
                        modifier = Modifier.padding(top = RangeSpace.s1, bottom = RangeSpace.s2).semantics { heading() },
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        stringResource(if (notes.isEmpty()) R.string.deleted_empty else R.string.deleted_rule, Note.KEEP_DELETED.toDays().toInt()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            items(notes, key = { it.id }) { note ->
                val days = note.daysLeft(now)
                NoteCard(
                    note,
                    styles,
                    onClick = { if (selection.isEmpty()) onOpen(note.id) else select(note.id) },
                    modifier = animated(),
                    onLongClick = { select(note.id) },
                    selected = note.id in selection,
                    footer = pluralStringResource(R.plurals.deleted_days_left, days, days),
                )
            }
        }
    }
}

/** Asks before [count] notes are gone for good: the one kind of deleting here that can't be undone. */
@Composable
internal fun DeleteForeverDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pluralStringResource(R.plurals.deleted_forever_title, count, count)) },
        text = { Text(pluralStringResource(R.plurals.deleted_forever_text, count)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.note_delete)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}
