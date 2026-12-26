package dev.freeranger.range.notes.data

/**
 * The light Markdown notes are written in, read line by line: "# " headings, "- " bullets,
 * "- [ ] " and "- [x] " checkboxes, **bold** and _italic_. Notes keep the characters as typed.
 */
object NoteSyntax {
    const val HEADING = "# "
    const val BULLET = "- "
    const val UNTICKED = "- [ ] "
    const val TICKED = "- [x] "
    const val BOLD = "**"
    const val ITALIC = "_"

    enum class Kind { Plain, Heading, Bullet, Unticked, Ticked }

    /** What a line can start with. "* " is a bullet too, as Markdown allows. Checkboxes go first, as they start like bullets. */
    private val prefixes = listOf(
        UNTICKED to Kind.Unticked,
        TICKED to Kind.Ticked,
        "- [X] " to Kind.Ticked,
        "* [ ] " to Kind.Unticked,
        "* [x] " to Kind.Ticked,
        "* [X] " to Kind.Ticked,
        HEADING to Kind.Heading,
        BULLET to Kind.Bullet,
        "* " to Kind.Bullet,
    )

    private val bold = Regex("""\*\*(?=\S)(.+?)(?<=\S)\*\*""")
    private val italic = Regex("""(?<![\p{L}\p{N}_])_(?=\S)(.+?)(?<=\S)_(?![\p{L}\p{N}_])""")

    /** One line of a note, [start] being where it begins in the text. */
    class Line(val start: Int, val kind: Kind, val prefix: String, val content: String) {
        /** Where the line's words begin in the text, after its [prefix]. */
        val contentStart: Int get() = start + prefix.length
        val end: Int get() = contentStart + content.length
        val isBox: Boolean get() = kind == Kind.Unticked || kind == Kind.Ticked

        /** The words as they're read, without bold and italic marks. */
        val plain: String by lazy {
            buildString {
                var at = 0
                for (span in spans(content)) {
                    append(content, at, span.start).append(content, span.contentStart, span.contentEnd)
                    at = span.end
                }
                append(content, at, content.length)
            }
        }
    }

    /** A bold or italic stretch of a line, marks and all. */
    class Span(val start: Int, val end: Int, val mark: String) {
        val contentStart get() = start + mark.length
        val contentEnd get() = end - mark.length
    }

    fun line(text: String, start: Int = 0): Line {
        val (prefix, kind) = prefixes.firstOrNull { text.startsWith(it.first) } ?: ("" to Kind.Plain)
        return Line(start, kind, prefix, text.substring(prefix.length))
    }

    fun lines(text: String): List<Line> {
        var start = 0
        return text.split('\n').map { raw -> line(raw, start).also { start += raw.length + 1 } }
    }

    /** Bold and italic spans in one line, in order, never overlapping. */
    fun spans(line: String): List<Span> {
        val found = bold.findAll(line).map { Span(it.range.first, it.range.last + 1, BOLD) } +
            italic.findAll(line).map { Span(it.range.first, it.range.last + 1, ITALIC) }
        val spans = mutableListOf<Span>()
        for (span in found.sortedBy { it.start }) {
            if (spans.none { span.start < it.end && it.start < span.end }) spans += span
        }
        return spans
    }
}
