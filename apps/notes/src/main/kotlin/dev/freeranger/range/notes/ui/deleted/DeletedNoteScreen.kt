package dev.freeranger.range.notes.ui.deleted

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.freeranger.range.notes.LocalAppContainer
import dev.freeranger.range.notes.R
import dev.freeranger.range.notes.data.Note
import dev.freeranger.range.notes.ui.common.rememberMarkdownStyles
import dev.freeranger.range.notes.ui.note.NoteImagesBlock
import dev.freeranger.range.notes.ui.note.NoteText
import dev.freeranger.range.notes.ui.note.NoteTopBar
import dev.freeranger.range.notes.ui.note.ReadItemRow
import dev.freeranger.range.notes.ui.note.ReadTitle
import dev.freeranger.range.notes.ui.note.checklistRow
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeMainButton
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeSpace
import kotlinx.coroutines.launch

@Composable
fun DeletedNoteRoute(id: Long, onBack: () -> Unit, onOpenImage: (String) -> Unit) {
    val container = LocalAppContainer.current
    // As it was when opened: putting it back or deleting it leaves the page, which shouldn't empty on its way out.
    val note by produceState<Note?>(null, id) { value = container.repository.get(id) }
    DeletedNoteScreen(
        note = note ?: return,
        onBack = onBack,
        onRestore = {
            container.scope.launch { container.repository.restore(listOf(id)) }
            onBack()
        },
        onDeleteForever = {
            container.scope.launch { container.repository.deleteForever(listOf(id)) }
            onBack()
        },
        onOpenImage = onOpenImage,
    )
}

/** A deleted note, to read before putting it back. A locked one stays locked: only its title shows. */
@Composable
fun DeletedNoteScreen(
    note: Note,
    onBack: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenImage: (String) -> Unit = {},
    initiallyConfirming: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val styles = rememberMarkdownStyles()
    var confirming by remember { mutableStateOf(initiallyConfirming) }
    if (confirming) {
        DeleteForeverDialog(
            count = 1,
            onConfirm = {
                confirming = false
                onDeleteForever()
            },
            onDismiss = { confirming = false },
        )
    }
    Scaffold(
        modifier = modifier,
        containerColor = colors.background,
        topBar = {
            NoteTopBar(onBack) {
                IconButton(onClick = { confirming = true }) { Icon(RangeIcons.Delete, contentDescription = stringResource(R.string.deleted_forever)) }
            }
        },
        bottomBar = {
            RangeMainButton(
                stringResource(R.string.deleted_restore),
                onClick = onRestore,
                icon = RangeIcons.RestoreFromTrash,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = RangeCardMargin, vertical = RangeSpace.s4),
            )
        },
    ) { padding ->
        SelectionContainer(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(bottom = RangeSpace.s6)) {
                if (!note.locked) NoteImagesBlock(note.images, editing = false, onOpen = onOpenImage)
                if (note.title.isNotBlank()) ReadTitle(note.title, bottom = if (note.isChecklist) RangeSpace.s4 else 0.dp)
                val items = note.items?.sortedBy { it.checked }
                when {
                    note.locked -> Box(Modifier.padding(horizontal = RangeSpace.s4 + 2.dp, vertical = RangeSpace.s4), contentAlignment = Alignment.CenterStart) {
                        Icon(RangeIcons.Lock, contentDescription = stringResource(R.string.note_locked), modifier = Modifier.size(24.dp), tint = colors.onSurfaceVariant)
                    }
                    items != null -> items.forEachIndexed { index, item -> ReadItemRow(item, null, styles, Modifier.checklistRow(index, items.size)) }
                    else -> NoteText(note.body, styles, Modifier.padding(top = RangeSpace.s3))
                }
            }
        }
    }
}
