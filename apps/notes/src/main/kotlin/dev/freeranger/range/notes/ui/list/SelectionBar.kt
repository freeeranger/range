package dev.freeranger.range.notes.ui.list

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.freeranger.range.notes.R
import dev.freeranger.range.notes.data.Note
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeMotion.rollBy
import dev.freeranger.range.ui.theme.RangeSpace

/** The ids of the notes picked out by holding them. Ones no longer among [notes] fall out. */
@Composable
fun rememberNoteSelection(notes: List<Note>, initial: Set<Long> = emptySet()): MutableState<Set<Long>> {
    val selection = rememberSaveable(stateSaver = listSaver<Set<Long>, Long>({ it.toList() }, { it.toSet() })) { mutableStateOf(initial) }
    LaunchedEffect(notes) {
        val here = selection.value.filterTo(mutableSetOf()) { id -> notes.any { it.id == id } }
        if (here != selection.value) selection.value = here
    }
    return selection
}

/** What can be done with the notes picked out: a floating card within thumb reach, in place of the page's button. */
@Composable
fun SelectionBar(count: Int, onClose: () -> Unit, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit) {
    Surface(
        modifier = modifier.padding(horizontal = RangeCardMargin).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 10.dp,
    ) {
        Row(Modifier.height(56.dp).padding(horizontal = RangeSpace.s1), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(RangeIcons.Close, contentDescription = stringResource(R.string.notes_select_none)) }
            AnimatedContent(count, Modifier.weight(1f), transitionSpec = { rollBy() using SizeTransform(clip = false) }, label = "selected") {
                Text(
                    pluralStringResource(R.plurals.notes_selected, it, it),
                    modifier = Modifier.padding(start = RangeSpace.s1),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            actions()
        }
    }
}

/** One thing to do with them; [on] when they all have it already and it's taken off. */
@Composable
fun SelectionAction(icon: ImageVector, label: String, on: Boolean = false, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, contentDescription = label, tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}
