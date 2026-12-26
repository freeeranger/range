package dev.freeranger.range.notes.ui.common

import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.freeranger.range.notes.data.NoteSyntax

/**
 * Shows and edits the light Markdown notes are written in ([NoteSyntax]). The editor shows the
 * characters as typed, styled with the marks dimmed; the page for reading and the list's cards
 * show them with the marks gone.
 */
object Markdown {
    const val HEADING = NoteSyntax.HEADING
    const val BULLET = NoteSyntax.BULLET
    const val BOX = NoteSyntax.UNTICKED
    const val BOLD = NoteSyntax.BOLD
    const val ITALIC = NoteSyntax.ITALIC

    /** Names a card's inline checkboxes, for the text's inline content. */
    const val BOX_CONTENT = "box"
    const val TICKED_BOX_CONTENT = "tickedBox"

    /** How the parts look: set from the theme by the screen. */
    data class Styles(
        val heading: SpanStyle,
        val bold: SpanStyle,
        val italic: SpanStyle,
        val mark: SpanStyle,
        val link: SpanStyle = SpanStyle(),
        /** The words of a ticked checkbox. */
        val ticked: SpanStyle = SpanStyle(),
        /** What a search found. */
        val found: SpanStyle = SpanStyle(),
    )

    /** How far a list line's text sits in from its dot or checkbox, for lines after its first to line up with it. */
    data class Indents(val bullet: TextUnit = 0.sp, val box: TextUnit = 0.sp)

    private val url = Regex("""(?i)(?<![\w@])(?:https?://|www\.)[^\s<>"]*[^\s<>".,;:!?)\]'"]""")

    /**
     * The text as typed, styled, with its marks dimmed: for the editor, so every character stays where
     * it is. A checkbox's marks are there but unseen, as the editor draws the checkbox over them, and
     * its x takes a space's room so ticking doesn't move the words.
     */
    fun highlight(text: String, styles: Styles): AnnotatedString {
        val lines = NoteSyntax.lines(text)
        return buildAnnotatedString {
            append(
                if (lines.none { it.kind == NoteSyntax.Kind.Ticked }) {
                    text
                } else {
                    lines.joinToString("\n") { (if (it.isBox) BOX else it.prefix) + it.content }
                },
            )
            for (line in lines) {
                when {
                    line.isBox -> addStyle(SpanStyle(color = Color.Transparent), line.start, line.contentStart)
                    line.prefix.isNotEmpty() -> addStyle(styles.mark, line.start, line.contentStart)
                }
                lineStyle(line, styles)?.let { addStyle(it, line.contentStart, line.end) }
                for (span in NoteSyntax.spans(line.content)) {
                    val at = line.contentStart
                    addStyle(styles.mark, at + span.start, at + span.contentStart)
                    addStyle(span.style(styles), at + span.contentStart, at + span.contentEnd)
                    addStyle(styles.mark, at + span.contentEnd, at + span.end)
                }
            }
        }
    }

    /** Text as it's read, marks gone, which still knows where each of its characters was typed. */
    class Shown(val text: AnnotatedString, private val typed: IntArray) {
        /** The offset in the note's text of the character at [offset] here. */
        fun typedOffset(offset: Int): Int = typed[offset.coerceIn(0, typed.lastIndex)]
    }

    /** A stretch of a note for reading: lines of prose that belong together, or one line of a list, which has a dot or checkbox before it. */
    class Block(val lines: List<NoteSyntax.Line>, styles: Styles) {
        val kind: NoteSyntax.Kind = lines.first().kind
        val shown: Shown = shown(lines, styles)
    }

    /** The note cut into blocks for reading, without the blank lines at its end. */
    fun blocks(text: String, styles: Styles): List<Block> {
        val lines = NoteSyntax.lines(text).dropLastWhile { it.prefix.isEmpty() && it.content.isBlank() }
        val blocks = mutableListOf<Block>()
        val prose = mutableListOf<NoteSyntax.Line>()
        fun endProse() {
            if (prose.isNotEmpty()) blocks += Block(prose.toList(), styles)
            prose.clear()
        }
        for (line in lines) {
            if (line.isListed) {
                endProse()
                blocks += Block(listOf(line), styles)
            } else {
                prose += line
            }
        }
        endProse()
        return blocks
    }

    private val NoteSyntax.Line.isListed get() = isBox || kind == NoteSyntax.Kind.Bullet

    /** [lines] styled with their marks gone and web addresses to tap. */
    private fun shown(lines: List<NoteSyntax.Line>, styles: Styles): Shown {
        val typed = mutableListOf<Int>()
        val text = buildAnnotatedString {
            lines.forEachIndexed { index, line ->
                if (index > 0) {
                    append('\n')
                    typed += line.start - 1
                }
                appendWords(line, styles) { typed += line.contentStart + it }
            }
            addLinks(toAnnotatedString().text, styles)
        }
        typed += lines.last().end
        return Shown(text, typed.toIntArray())
    }

    /** A line's words, marks gone; [at] hears where in them each character was. */
    private fun AnnotatedString.Builder.appendWords(line: NoteSyntax.Line, styles: Styles, at: (Int) -> Unit = {}) {
        fun add(from: Int, to: Int) {
            append(line.content, from, to)
            for (i in from until to) at(i)
        }
        val from = length
        var next = 0
        for (span in NoteSyntax.spans(line.content)) {
            add(next, span.start)
            withStyle(span.style(styles)) { add(span.contentStart, span.contentEnd) }
            next = span.end
        }
        add(next, line.content.length)
        lineStyle(line, styles)?.let { addStyle(it, from, length) }
    }

    /**
     * The start of a note's text on a card: marks gone, dots and small checkboxes ([BOX_CONTENT])
     * before list lines, and lines after a list line's first in line with its words. With a [query]
     * that's in the text, it starts at the line that has it, so it's always there to see, and marks it.
     */
    fun preview(text: String, styles: Styles, indents: Indents = Indents(), query: String = ""): AnnotatedString {
        val q = query.trim()
        // Blank lines between paragraphs would only spend the card's few lines.
        val lines = NoteSyntax.lines(text).filter { it.content.isNotBlank() }
        val hit = if (q.isEmpty()) -1 else lines.indexOfFirst { it.plain.contains(q, ignoreCase = true) }
        val shown = lines.drop(hit.coerceAtLeast(0))
        return buildAnnotatedString {
            shown.forEachIndexed { index, line ->
                val words = buildAnnotatedString { appendWords(line, styles) }
                    .let { if (index == 0) startNear(it, q, LONG_LEAD) else it }
                    .let { found(it, q, styles) }
                val next = shown.getOrNull(index + 1)
                // List lines are paragraphs of their own, which end the line before; the space keeps words apart when read aloud.
                val end = if (next == null) "" else if (line.isListed || next.isListed) " " else "\n"
                if (!line.isListed) {
                    append(words)
                    append(end)
                    return@forEachIndexed
                }
                withStyle(ParagraphStyle(textIndent = TextIndent(restLine = if (line.isBox) indents.box else indents.bullet))) {
                    when (line.kind) {
                        NoteSyntax.Kind.Unticked -> appendInlineContent(BOX_CONTENT, "☐")
                        NoteSyntax.Kind.Ticked -> appendInlineContent(TICKED_BOX_CONTENT, "☑")
                        else -> append("• ")
                    }
                    append(words)
                    append(end)
                }
            }
        }
    }

    /** One line, as a title or a checklist's item, with what [query] finds marked and close to its start. */
    fun found(text: String, query: String, styles: Styles, lead: Int): AnnotatedString =
        found(startNear(AnnotatedString(text), query.trim(), lead), query.trim(), styles)

    private fun found(text: AnnotatedString, query: String, styles: Styles): AnnotatedString {
        if (query.isEmpty()) return text
        return buildAnnotatedString {
            append(text)
            var at = text.text.indexOf(query, ignoreCase = true)
            while (at >= 0) {
                addStyle(styles.found, at, at + query.length)
                at = text.text.indexOf(query, at + query.length, ignoreCase = true)
            }
        }
    }

    /** [text] from a word or two before [query] when it's further in than [lead] characters, so it isn't cut off a card. */
    private fun startNear(text: AnnotatedString, query: String, lead: Int): AnnotatedString {
        val at = if (query.isEmpty()) -1 else text.text.indexOf(query, ignoreCase = true)
        if (at <= lead) return text
        val word = text.text.indexOf(' ', at - lead / 2 - 1).takeIf { it in 0 until at }?.plus(1) ?: at
        return AnnotatedString("…") + text.subSequence(word, text.length)
    }

    /** Characters of a card's text that may come before what a search found: about two of its lines. */
    private const val LONG_LEAD = 40

    /** Plain text with its web addresses tappable. */
    fun linked(text: String, styles: Styles): AnnotatedString = buildAnnotatedString {
        append(text)
        addLinks(text, styles)
    }

    private fun AnnotatedString.Builder.addLinks(text: String, styles: Styles) {
        for (match in url.findAll(text)) {
            val address = match.value.let { if (it.startsWith("www.", ignoreCase = true)) "https://$it" else it }
            addLink(LinkAnnotation.Url(address, TextLinkStyles(styles.link)), match.range.first, match.range.last + 1)
        }
    }

    private fun lineStyle(line: NoteSyntax.Line, styles: Styles): SpanStyle? = when (line.kind) {
        NoteSyntax.Kind.Heading -> styles.heading
        NoteSyntax.Kind.Ticked -> styles.ticked
        else -> null
    }

    private fun NoteSyntax.Span.style(styles: Styles) = if (mark == BOLD) styles.bold else styles.italic

    /** Ticks or unticks the checkbox on the line starting at [lineStart]. */
    fun toggleBox(value: TextFieldValue, lineStart: Int): TextFieldValue {
        val line = NoteSyntax.lines(value.text).firstOrNull { it.start == lineStart && it.isBox } ?: return value
        val box = if (line.kind == NoteSyntax.Kind.Ticked) NoteSyntax.UNTICKED else NoteSyntax.TICKED
        // Every checkbox is as long as every other, so the cursor stays put.
        return value.copy(text = value.text.replaceRange(line.start, line.contentStart, box), composition = null)
    }

    /** Wraps the selection in [mark], or takes it away if the selection or the word at the cursor already has it. */
    fun toggleWrap(value: TextFieldValue, mark: String): TextFieldValue {
        val text = value.text
        var start = value.selection.min
        var end = value.selection.max
        // A span the cursor or selection is inside, marks and all.
        val lineStart = text.lastIndexOf('\n', start - 1) + 1
        val line = text.substring(lineStart, text.indexOf('\n', start).let { if (it < 0) text.length else it })
        NoteSyntax.spans(line).firstOrNull { it.mark == mark && lineStart + it.start <= start && end <= lineStart + it.end }?.let { span ->
            val open = lineStart + span.start
            val close = lineStart + span.contentEnd
            val unwrapped = text.removeRange(close, close + mark.length).removeRange(open, open + mark.length)
            // Where a cursor position ends up once both marks are gone.
            fun shift(i: Int) = when {
                i <= open -> i
                i <= open + mark.length -> open
                i <= close -> i - mark.length
                i <= close + mark.length -> close - mark.length
                else -> i - 2 * mark.length
            }
            return value.copy(text = unwrapped, selection = TextRange(shift(value.selection.start), shift(value.selection.end)), composition = null)
        }
        if (start == end) {
            val inserted = text.substring(0, start) + mark + mark + text.substring(start)
            return value.copy(text = inserted, selection = TextRange(start + mark.length), composition = null)
        }
        // Marks have to touch the words, so leave out spaces at either end.
        while (start < end && text[start].isWhitespace()) start++
        while (end > start && text[end - 1].isWhitespace()) end--
        if (start == end) return value
        val wrapped = text.substring(0, start) + mark + text.substring(start, end) + mark + text.substring(end)
        return value.copy(text = wrapped, selection = TextRange(start + mark.length, end + mark.length), composition = null)
    }

    /**
     * Gives every line the selection touches [prefix] ([HEADING], [BULLET] or [BOX]), replacing any
     * other, or takes it off them all if they all have it already.
     */
    fun togglePrefix(value: TextFieldValue, prefix: String): TextFieldValue {
        val text = value.text
        val from = text.lastIndexOf('\n', value.selection.min - 1) + 1
        val to = text.indexOf('\n', value.selection.max).let { if (it < 0) text.length else it }
        val lines = text.substring(from, to).split('\n')
        val removing = lines.filter { it.isNotBlank() }.ifEmpty { lines }.all { hasPrefix(NoteSyntax.line(it), prefix) }
        // Each line's start and prefix length, before and after, to carry the selection over.
        class Line(val oldStart: Int, val oldPrefix: Int, val newStart: Int, val newPrefix: Int)
        val mapped = mutableListOf<Line>()
        var oldAt = from
        var newAt = from
        val replaced = lines.joinToString("\n") { line ->
            val oldPrefix = NoteSyntax.line(line).prefix.length
            val bare = line.substring(oldPrefix)
            // Blank lines between others are left bare, so a list doesn't get empty bullets.
            val newPrefix = if (removing || (line.isBlank() && lines.size > 1)) "" else prefix
            mapped += Line(oldAt, oldPrefix, newAt, newPrefix.length)
            oldAt += line.length + 1
            newAt += newPrefix.length + bare.length + 1
            newPrefix + bare
        }
        val delta = replaced.length - (to - from)
        fun map(i: Int): Int {
            if (i < from) return i
            if (i > to) return i + delta
            val line = mapped.last { it.oldStart <= i }
            return line.newStart + line.newPrefix + maxOf(0, i - line.oldStart - line.oldPrefix)
        }
        val newText = text.substring(0, from) + replaced + text.substring(to)
        return value.copy(text = newText, selection = TextRange(map(value.selection.start), map(value.selection.end)), composition = null)
    }

    private fun hasPrefix(line: NoteSyntax.Line, prefix: String): Boolean {
        val wanted = NoteSyntax.line(prefix)
        return if (wanted.isBox) line.isBox else line.kind == wanted.kind
    }

    /**
     * What an edit from [old] to [new] comes to in a list. Enter on a list line starts the next one,
     * and on an empty one ends the list. Backspace right after a checkbox takes the whole checkbox,
     * and the cursor never lands inside one. Any other edit comes back as it was.
     */
    fun typed(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
        if (!old.selection.collapsed || !new.selection.collapsed) return new
        val cursor = old.selection.start
        val lineStart = if (cursor == 0) 0 else old.text.lastIndexOf('\n', cursor - 1) + 1
        val lineEnd = old.text.indexOf('\n', cursor).let { if (it < 0) old.text.length else it }
        val line = NoteSyntax.line(old.text.substring(lineStart, lineEnd), lineStart)
        return when {
            old.text == new.text -> keepOutOfBoxes(old, new)
            isEnter(old, new) && line.kind != NoteSyntax.Kind.Heading && line.prefix.isNotEmpty() && cursor >= line.contentStart ->
                if (line.content.isEmpty()) {
                    // An empty line of a list: Enter takes its mark away instead of adding another.
                    TextFieldValue(old.text.removeRange(line.start, line.contentStart), TextRange(line.start))
                } else {
                    val prefix = if (line.isBox) BOX else line.prefix
                    TextFieldValue(new.text.substring(0, cursor + 1) + prefix + new.text.substring(cursor + 1), TextRange(cursor + 1 + prefix.length))
                }
            line.isBox && cursor == line.contentStart && new.text == old.text.removeRange(cursor - 1, cursor) ->
                TextFieldValue(old.text.removeRange(line.start, line.contentStart), TextRange(line.start))
            else -> new
        }
    }

    private fun isEnter(old: TextFieldValue, new: TextFieldValue): Boolean {
        val cursor = old.selection.start
        return new.text.length == old.text.length + 1 && new.text[cursor] == '\n' && new.text.removeRange(cursor, cursor + 1) == old.text
    }

    /** Moves a cursor put among a checkbox's unseen marks to the words after it, or, going left from those, to the line above. */
    private fun keepOutOfBoxes(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
        val at = new.selection.start
        val line = NoteSyntax.lines(new.text).lastOrNull { it.start <= at }?.takeIf { it.isBox && at < it.contentStart } ?: return new
        val leaving = old.selection.start == line.contentStart && at == line.contentStart - 1 && line.start > 0
        return new.copy(selection = TextRange(if (leaving) line.start - 1 else line.contentStart))
    }
}
