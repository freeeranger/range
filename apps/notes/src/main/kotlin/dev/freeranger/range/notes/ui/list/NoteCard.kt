package dev.freeranger.range.notes.ui.list

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.freeranger.range.notes.R
import dev.freeranger.range.notes.data.ChecklistItem
import dev.freeranger.range.notes.data.Note
import dev.freeranger.range.notes.ui.common.Markdown
import dev.freeranger.range.notes.ui.common.rememberMarkdownStyles
import dev.freeranger.range.notes.ui.note.NoteImage
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace
import dev.freeranger.range.ui.theme.rangePressScale

/** What every card's text shares, worked out once for the grid. */
class NoteCardStyles(val markdown: Markdown.Styles, val indents: Markdown.Indents, val boxes: Map<String, InlineTextContent>)

@Composable
fun rememberNoteCardStyles(): NoteCardStyles {
    val noteStyles = rememberMarkdownStyles()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val text = MaterialTheme.typography.bodyMedium
    return remember(noteStyles, measurer, density, text) {
        with(density) {
            fun width(of: String) = measurer.measure(of, text).size.width
            val box = (BOX_SIZE + RangeSpace.s2).toSp()
            fun drawn(ticked: Boolean) = InlineTextContent(Placeholder(box, BOX_SIZE.toSp(), PlaceholderVerticalAlign.TextCenter)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) { SmallBox(ticked) }
            }
            NoteCardStyles(
                // Cards stay calm: a heading is only bold, at the card's own size.
                markdown = noteStyles.copy(heading = SpanStyle(fontWeight = FontWeight.SemiBold)),
                indents = Markdown.Indents(bullet = (width("• x") - width("x")).toSp(), box = box),
                boxes = mapOf(Markdown.BOX_CONTENT to drawn(false), Markdown.TICKED_BOX_CONTENT to drawn(true)),
            )
        }
    }
}

private val BOX_SIZE = 14.dp

/** The app's checkbox, small and only to look at. */
@Composable
private fun SmallBox(ticked: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier.size(BOX_SIZE).then(if (ticked) Modifier.background(colors.onSurfaceVariant, shape) else Modifier.border(1.5.dp, colors.onSurfaceVariant, shape)),
        contentAlignment = Alignment.Center,
    ) {
        if (ticked) Icon(RangeIcons.Check, contentDescription = null, tint = colors.surfaceContainer, modifier = Modifier.size(10.dp))
    }
}

/**
 * A note's title and the start of its text or unticked items, on a grey card that gives a little
 * when pressed, outlined in the accent while it's [selected]. With a [query] it shows and marks
 * what was found, wherever in the note that is. [footer] is a last line about the note itself.
 */
@Composable
fun NoteCard(
    note: Note,
    styles: NoteCardStyles,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    query: String = "",
    footer: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val shape = MaterialTheme.shapes.large
    val outline by animateColorAsState(if (selected) colors.primary else colors.primary.copy(alpha = 0f), RangeMotion.fade(), label = "cardOutline")
    val background by animateColorAsState(if (selected) colors.surfaceContainerHigh else colors.surfaceContainer, RangeMotion.fade(), label = "card")
    Surface(
        modifier = modifier
            .rangePressScale(interactions)
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                interactionSource = interactions,
                indication = ripple(),
                onLongClickLabel = stringResource(R.string.notes_select),
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .semantics { this.selected = selected }
            .border(2.dp, outline, shape),
        shape = shape,
        color = background,
        // Else the raised grey of a selected card would dim its title.
        contentColor = colors.onSurface,
    ) {
        Column {
            // The first picture across the top, as Keep shows them; a locked note's stays hidden.
            val picture = note.images.firstOrNull()?.takeUnless { note.locked }
            if (picture != null) {
                val width = with(LocalDensity.current) { (LocalConfiguration.current.screenWidthDp.dp / 2).roundToPx() }
                NoteImage(picture, width, Modifier.fillMaxWidth().heightIn(max = 160.dp), contentScale = ContentScale.Crop)
            }
            val hasText = note.locked || footer != null || note.title.isNotBlank() || note.body.isNotBlank() || note.items.orEmpty().any { it.text.isNotBlank() }
            if (hasText) {
                Column(Modifier.padding(RangeSpace.s4), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (note.locked || note.title.isNotBlank()) CardTitle(note, styles, query)
                    if (!note.locked) {
                        val items = note.items
                        if (items != null) {
                            CardItems(items, styles, query)
                        } else if (note.body.isNotBlank()) {
                            Text(
                                remember(note.body, styles, query) { Markdown.preview(note.body, styles.markdown, styles.indents, query) },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                maxLines = MAX_LINES,
                                overflow = TextOverflow.Ellipsis,
                                inlineContent = styles.boxes,
                            )
                        }
                    }
                    if (footer != null) Text(footer, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun CardTitle(note: Note, styles: NoteCardStyles, query: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RangeSpace.s2)) {
        Text(
            Markdown.found(note.title.trim().ifEmpty { stringResource(R.string.note_locked_untitled) }, query, styles.markdown, lead = 24),
            modifier = Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (note.locked) {
            Icon(
                RangeIcons.Lock,
                contentDescription = stringResource(R.string.note_locked),
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A checklist's first unticked items and how many are ticked. Items a search found come first, ticked ones too. */
@Composable
private fun CardItems(items: List<ChecklistItem>, styles: NoteCardStyles, query: String) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val style = MaterialTheme.typography.bodyMedium
    val written = items.filter { it.text.isNotBlank() }
    val q = query.trim()
    val (found, rest) = written.partition { q.isNotEmpty() && it.text.contains(q, ignoreCase = true) }
    val listed = found.sortedBy { it.checked } + rest.filter { !it.checked }
    val ticked = rest.count { it.checked }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listed.take(MAX_ITEMS).forEach { item ->
            Row(horizontalArrangement = Arrangement.spacedBy(RangeSpace.s2)) {
                SmallBox(item.checked, Modifier.padding(top = 3.dp))
                Text(
                    Markdown.found(item.text, query, styles.markdown, lead = 10),
                    style = style,
                    color = color,
                    textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (listed.size > MAX_ITEMS) Text("…", style = style, color = color)
        if (ticked > 0) Text(pluralStringResource(R.plurals.checklist_more_ticked, ticked, ticked), style = style, color = color)
    }
}

/** Items a card shows before cutting the list short, and lines of text: so cards stay even. */
private const val MAX_ITEMS = 6
private const val MAX_LINES = 6
