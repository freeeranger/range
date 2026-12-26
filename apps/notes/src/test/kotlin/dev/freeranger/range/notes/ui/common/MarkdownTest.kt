package dev.freeranger.range.notes.ui.common

import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownTest {
    private val styles = Markdown.Styles(
        heading = SpanStyle(fontWeight = FontWeight.SemiBold),
        bold = SpanStyle(fontWeight = FontWeight.Bold),
        italic = SpanStyle(fontStyle = FontStyle.Italic),
        mark = SpanStyle(),
    )

    private fun value(text: String, start: Int, end: Int = start) = TextFieldValue(text, TextRange(start, end))

    @Test
    fun `bold wraps the selection, leaving out spaces, and unwraps it again`() {
        val wrapped = Markdown.toggleWrap(value("buy oat milk", 3, 8), Markdown.BOLD)
        assertEquals("buy **oat** milk", wrapped.text)
        assertEquals(TextRange(6, 9), wrapped.selection)

        val unwrapped = Markdown.toggleWrap(wrapped, Markdown.BOLD)
        assertEquals("buy oat milk", unwrapped.text)
        assertEquals(TextRange(4, 7), unwrapped.selection)
    }

    @Test
    fun `with no selection, bold starts empty marks to type into, or takes away the ones around the cursor`() {
        val started = Markdown.toggleWrap(value("a ", 2), Markdown.BOLD)
        assertEquals("a ****", started.text)
        assertEquals(TextRange(4), started.selection)

        val removed = Markdown.toggleWrap(value("a _word_ b", 5), Markdown.ITALIC)
        assertEquals("a word b", removed.text)
        assertEquals(TextRange(4), removed.selection)
    }

    @Test
    fun `heading and bullets go on every selected line, replace each other, and come off when all have them`() {
        val text = "milk\neggs\nbread"
        val bulleted = Markdown.togglePrefix(value(text, 0, text.length), Markdown.BULLET)
        assertEquals("- milk\n- eggs\n- bread", bulleted.text)
        assertEquals(TextRange(2, bulleted.text.length), bulleted.selection)

        assertEquals(text, Markdown.togglePrefix(bulleted, Markdown.BULLET).text)

        val heading = Markdown.togglePrefix(value("- milk\neggs", 3), Markdown.HEADING)
        assertEquals("# milk\neggs", heading.text)
        assertEquals(TextRange(3), heading.selection)
    }

    @Test
    fun `enter continues a bullet list, and ends it on an empty bullet`() {
        val old = value("- milk", 6)
        val continued = Markdown.typed(old, value("- milk\n", 7))
        assertEquals("- milk\n- ", continued.text)
        assertEquals(TextRange(9), continued.selection)

        val ended = Markdown.typed(continued, value("- milk\n- \n", 10))
        assertEquals("- milk\n", ended.text)
        assertEquals(TextRange(7), ended.selection)

        val plain = value("milk\n", 5)
        assertEquals(plain, Markdown.typed(value("milk", 4), plain))
    }

    @Test
    fun `enter continues checkboxes unticked, and backspace after one takes it whole`() {
        val continued = Markdown.typed(value("- [x] milk", 10), value("- [x] milk\n", 11))
        assertEquals("- [x] milk\n- [ ] ", continued.text)
        assertEquals(TextRange(17), continued.selection)

        val ended = Markdown.typed(continued, value("- [x] milk\n- [ ] \n", 18))
        assertEquals("- [x] milk\n", ended.text)

        val unboxed = Markdown.typed(value("a\n- [ ] milk", 8), value("a\n- [ ]milk", 7))
        assertEquals("a\nmilk", unboxed.text)
        assertEquals(TextRange(2), unboxed.selection)
    }

    @Test
    fun `the cursor never stays inside a checkbox's marks`() {
        val text = "a\n- [ ] milk"
        assertEquals(TextRange(8), Markdown.typed(value(text, 0), value(text, 4)).selection)
        // Going left from the words leaves for the line above.
        assertEquals(TextRange(1), Markdown.typed(value(text, 8), value(text, 7)).selection)
        assertEquals(TextRange(10), Markdown.typed(value(text, 0), value(text, 10)).selection)
    }

    @Test
    fun `checkboxes go on lines and come off, ticked or not, and tick in place`() {
        val boxed = Markdown.togglePrefix(value("milk\n- eggs", 0, 11), Markdown.BOX)
        assertEquals("- [ ] milk\n- [ ] eggs", boxed.text)
        val ticked = Markdown.toggleBox(boxed, 11)
        assertEquals("- [ ] milk\n- [x] eggs", ticked.text)
        assertEquals(boxed.selection, ticked.selection)
        assertEquals(boxed.text, Markdown.toggleBox(ticked, 11).text)
        assertEquals("milk\neggs", Markdown.togglePrefix(ticked, Markdown.BOX).text)
        assertEquals(boxed, Markdown.toggleBox(boxed, 3))
    }

    @Test
    fun `web addresses become links when read, without the punctuation after them`() {
        fun links(text: String) = Markdown.blocks(text, styles).single().shown.text.let { shown ->
            shown.getLinkAnnotations(0, shown.length).map { (it.item as LinkAnnotation.Url).url to shown.text.substring(it.start, it.end) }
        }
        assertEquals(
            listOf("https://example.com/a?b=1" to "https://example.com/a?b=1", "https://www.range.dev" to "www.range.dev"),
            links("See https://example.com/a?b=1, or www.range.dev."),
        )
        assertEquals(emptyList<Any>(), links("me@www.example.com"))
    }

    @Test
    fun `reading drops the marks but knows where every character was typed`() {
        val text = "# Trip\n\nBring **two** bags\n- _tickets_\n- [x] passport\nsnake_case stays\n\n"
        val blocks = Markdown.blocks(text, styles)
        assertEquals(listOf("Trip\n\nBring two bags", "tickets", "passport", "snake_case stays"), blocks.map { it.shown.text.text })
        for (block in blocks) {
            val shown = block.shown.text.text
            shown.forEachIndexed { i, char -> assertEquals(char, text[block.shown.typedOffset(i)]) }
            assertEquals(block.lines.last().end, block.shown.typedOffset(shown.length))
        }
    }

    @Test
    fun `the editor keeps every character but a tick's x, whose place is kept`() {
        val text = "# Trip\n- **passport**\n- [ ] a\n- [x] b\n* [X] c"
        val shown = Markdown.highlight(text, styles).text
        assertEquals(text.length, shown.length)
        assertEquals("# Trip\n- **passport**\n- [ ] a\n- [ ] b\n- [ ] c", shown)
    }

    @Test
    fun `cards draw bullets and checkboxes, and start at what a search found`() {
        val text = "# Trip\n\n- **passport**\n- [x] tickets\nBring the charger for the camera and the big lens, and two spare batteries"
        assertEquals("Trip • passport ☑tickets Bring the charger", Markdown.preview(text, styles).text.take(42))

        val found = Markdown.preview(text, styles.copy(found = SpanStyle(fontWeight = FontWeight.Black)), query = "PASS")
        assertEquals("• passport", found.text.take(10))
        assertEquals(listOf("pass"), found.spanStyles.filter { it.item.fontWeight == FontWeight.Black }.map { found.text.substring(it.start, it.end) })

        // Far into a long line, it starts a few words before.
        assertEquals("…and two spare batteries", Markdown.preview(text, styles, query = "batteries").text.let { "…" + it.substringAfter("lens, ") })
        assertEquals('…', Markdown.preview(text, styles, query = "batteries").text.first())
    }
}
