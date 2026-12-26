package dev.freeranger.range.notes.data

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.Instant

/**
 * A note: a title with either text or a checklist. Text is written with light Markdown ("# "
 * headings, **bold**, _italic_, "- " bullets, "- [ ] " checkboxes), stored as typed and only styled
 * when shown: [NoteSyntax] reads it.
 *
 * A [locked] note keeps only its title in the clear: [NoteRepository] stores its text and items
 * encrypted in [secret], and hands them back in [body] and [items] only while notes are unlocked.
 */
@Entity(tableName = "notes")
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    /** The text of a text note; empty for a checklist. */
    val body: String = "",
    /** A checklist's items in order, or null for a text note. */
    val items: List<ChecklistItem>? = null,
    val pinned: Boolean = false,
    val createdAt: Instant,
    /** When the title, text or items last changed. Pinning and locking don't count. */
    val editedAt: Instant,
    @ColumnInfo(defaultValue = "0") val locked: Boolean = false,
    /** A locked note's text and items, encrypted. Null for other notes. */
    val secret: String? = null,
    /** Pictures shown above the note, in order: file names in [NoteImages], encrypted ones for a locked note. */
    @ColumnInfo(defaultValue = "[]") val images: List<String> = emptyList(),
    /** When the note was deleted, or null for one that isn't. Deleted notes are kept [KEEP_DELETED] so they can be put back. */
    val deletedAt: Instant? = null,
) {
    val isChecklist: Boolean get() = items != null

    /** Nothing written yet: left like this, a note is discarded rather than kept. A locked note never is. */
    val isBlank: Boolean get() = !locked && images.isEmpty() && title.isBlank() &&
        NoteSyntax.lines(body).all { it.content.isBlank() } && items.orEmpty().all { it.text.isBlank() }

    /** Whole days until a deleted note is gone for good, counting the one that has begun. */
    fun daysLeft(now: Instant): Int {
        val left = Duration.between(now, (deletedAt ?: now) + KEEP_DELETED)
        return ((left.seconds + SECONDS_A_DAY - 1) / SECONDS_A_DAY).toInt().coerceAtLeast(1)
    }

    /** Whether [query] appears in the title, the text as it's read or any item, ignoring case. Only the title, for a locked note. */
    fun matches(query: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        if (locked) return title.contains(q, ignoreCase = true)
        return title.contains(q, ignoreCase = true) ||
            NoteSyntax.lines(body).any { it.plain.contains(q, ignoreCase = true) } ||
            items.orEmpty().any { it.text.contains(q, ignoreCase = true) }
    }

    /** As a checklist, one item per line of text: bullets dropped, checkboxes keeping their ticks. */
    fun toChecklist(nextId: () -> Long): Note {
        if (isChecklist) return this
        val items = body.lines().mapNotNull { raw ->
            val line = NoteSyntax.line(raw.trimStart())
            val text = (if (line.kind == NoteSyntax.Kind.Heading) raw else line.content).trim()
            if (text.isEmpty()) null else ChecklistItem(nextId(), text, checked = line.kind == NoteSyntax.Kind.Ticked)
        }
        return copy(body = "", items = items.ifEmpty { listOf(ChecklistItem(nextId(), "")) })
    }

    /** As text, a checkbox line per item with its tick, ticked items last as in the checklist. */
    fun toText(): Note {
        val items = items ?: return this
        val ordered = (items.filterNot { it.checked } + items.filter { it.checked }).filter { it.text.isNotBlank() }
        return copy(body = ordered.joinToString("\n") { (if (it.checked) NoteSyntax.TICKED else NoteSyntax.UNTICKED) + it.text.trim() }, items = null)
    }

    /** The note as plain text for sharing: the title, then the text with checkboxes as "☐ ", or one such line per item. */
    fun shareText(): String {
        val content = items?.joinToString("\n") { (if (it.checked) "☑ " else "☐ ") + it.text }
            ?: NoteSyntax.lines(body).joinToString("\n") {
                when (it.kind) {
                    NoteSyntax.Kind.Ticked -> "☑ " + it.content
                    NoteSyntax.Kind.Unticked -> "☐ " + it.content
                    else -> it.prefix + it.content
                }
            }
        return listOf(title.trim(), content.trim()).filter { it.isNotEmpty() }.joinToString("\n\n")
    }

    companion object {
        /** How long a deleted note can still be put back. */
        val KEEP_DELETED: Duration = Duration.ofDays(30)
        private const val SECONDS_A_DAY = 24 * 60 * 60L
    }
}

/** One line of a checklist. [id] keeps it the same item while the list is edited and reordered. */
@Serializable
data class ChecklistItem(val id: Long, val text: String, val checked: Boolean = false)
