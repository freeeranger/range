package dev.freeranger.range.notes.ui.note

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.freeranger.range.notes.data.NoteSyntax
import dev.freeranger.range.notes.ui.common.Markdown
import dev.freeranger.range.ui.components.RangeCheckbox
import dev.freeranger.range.ui.theme.RangeSpace
import kotlin.math.roundToInt

/** Where a page's text starts and ends: a little in from the cards' edges, as on Tasks' pages. */
internal val TEXT_INSET = RangeSpace.s4 + 2.dp

/** A checkbox in the text can be tapped this big, its square lining up with the text's edge. */
private val BOX_TARGET = 44.dp
private val BOX_INSET = TEXT_INSET - (BOX_TARGET - 22.dp) / 2

/**
 * A note's text for reading: formatting shown and marks gone, long list lines in line with their
 * own words rather than under the dot, and checkboxes to tick off right there. Tapping the words
 * asks to write at that spot.
 */
@Composable
internal fun NoteText(
    text: String,
    styles: Markdown.Styles,
    modifier: Modifier = Modifier,
    /** Ticks or unticks the checkbox on the line starting at this offset; null for a note that can't be changed. */
    onToggleBox: ((lineStart: Int) -> Unit)? = null,
    /** Starts writing at this offset. */
    onWrite: ((offset: Int) -> Unit)? = null,
    /** Whether some text is selected, which a tap lets go of instead. */
    selecting: () -> Boolean = { false },
) {
    val blocks = remember(text, styles) { Markdown.blocks(text, styles) }
    Column(modifier) {
        for (block in blocks) {
            val line = block.lines.first()
            when (block.kind) {
                NoteSyntax.Kind.Bullet -> Row(Modifier.fillMaxWidth().onQuietTap(selecting) { onWrite?.invoke(line.contentStart) }.padding(start = TEXT_INSET)) {
                    DisableSelection { Text("•", Modifier.padding(end = RangeSpace.s2), style = MaterialTheme.typography.bodyLarge) }
                    Words(block.shown, onWrite, selecting, Modifier.weight(1f), end = TEXT_INSET)
                }
                NoteSyntax.Kind.Unticked, NoteSyntax.Kind.Ticked -> Row(
                    Modifier.fillMaxWidth().heightIn(min = BOX_TARGET).padding(start = BOX_INSET),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(BOX_TARGET)) {
                        RangeCheckbox(
                            checked = block.kind == NoteSyntax.Kind.Ticked,
                            onCheckedChange = { onToggleBox?.invoke(line.start) },
                            contentDescription = line.plain,
                            enabled = onToggleBox != null,
                        )
                    }
                    Words(block.shown, onWrite, selecting, Modifier.weight(1f), end = TEXT_INSET, vertical = 10.dp)
                }
                else -> Words(block.shown, onWrite, selecting, Modifier.fillMaxWidth(), start = TEXT_INSET, end = TEXT_INSET)
            }
        }
    }
}

/** Text whose every character knows where it was typed, so a tap can start writing there. Its margins count as its nearest words. */
@Composable
private fun Words(
    shown: Markdown.Shown,
    onWrite: ((offset: Int) -> Unit)?,
    selecting: () -> Boolean,
    modifier: Modifier = Modifier,
    start: Dp = 0.dp,
    end: Dp = 0.dp,
    vertical: Dp = 0.dp,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val density = LocalDensity.current
    Text(
        shown.text,
        modifier = modifier
            .onQuietTap(selecting) { at ->
                val inset = with(density) { Offset(start.toPx(), vertical.toPx()) }
                layout?.let { onWrite?.invoke(shown.typedOffset(it.getOffsetForPosition(at - inset))) }
            }
            .padding(start = start, end = end, top = vertical, bottom = vertical),
        style = MaterialTheme.typography.bodyLarge,
        onTextLayout = { layout = it },
    )
}

/**
 * Hears a plain tap and nothing else: not one a link or checkbox took, not a hold (which selects
 * text), and not one that lets go of a selection.
 */
@Composable
internal fun Modifier.onQuietTap(selecting: () -> Boolean, onTap: (Offset) -> Unit): Modifier {
    val isSelecting by rememberUpdatedState(selecting)
    val tapped by rememberUpdatedState(onTap)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            // Read now: letting go of the selection happens before the finger's lift gets here.
            if (isSelecting()) return@awaitEachGesture
            val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() } ?: return@awaitEachGesture
            if ((up.position - down.position).getDistance() > viewConfiguration.touchSlop) return@awaitEachGesture
            up.consume()
            tapped(up.position)
        }
    }
}

/**
 * The checkboxes of a note being written, drawn over the unseen marks they're typed as and ticked
 * by tapping. [layout] is the text field's, which this lies exactly over; [text] is what's typed.
 */
@Composable
internal fun WrittenBoxes(text: String, layout: TextLayoutResult?, onToggle: (lineStart: Int) -> Unit) {
    // The layout is a moment behind the text while typing; the next one has these right.
    if (layout == null || layout.layoutInput.text.length != text.length) return
    val density = LocalDensity.current
    for (line in remember(text) { NoteSyntax.lines(text).filter { it.isBox } }) {
        val row = layout.getLineForOffset(line.start)
        val left = layout.getHorizontalPosition(line.start, usePrimaryDirection = true)
        val right = layout.getHorizontalPosition(line.contentStart - 1, usePrimaryDirection = true)
        val top = layout.getLineTop(row)
        with(density) {
            Box(
                Modifier
                    .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
                    .size(maxOf(right - left, 0f).toDp().coerceAtLeast(22.dp), (layout.getLineBottom(row) - top).toDp()),
                contentAlignment = Alignment.CenterStart,
            ) {
                RangeCheckbox(checked = line.kind == NoteSyntax.Kind.Ticked, onCheckedChange = { onToggle(line.start) }, contentDescription = line.plain)
            }
        }
    }
}
