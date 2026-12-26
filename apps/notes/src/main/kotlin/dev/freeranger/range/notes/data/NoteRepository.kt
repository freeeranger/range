package dev.freeranger.range.notes.data

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Clock

/**
 * The only way the app changes notes. Locked notes' text and items only ever reach the database
 * encrypted through [cipher]; [reveal] decrypts them for showing while notes are unlocked.
 */
class NoteRepository(
    private val dao: NoteDao,
    private val cipher: NoteCipher,
    private val images: NoteImages,
    private val clock: () -> Clock = { Clock.systemDefaultZone() },
) {
    /** Every note that isn't deleted. Locked notes come with their title only. */
    val notes: Flow<List<Note>> = dao.observeKept()

    /** Deleted notes that can still be put back, the latest first. */
    val deleted: Flow<List<Note>> = dao.observeDeleted()

    fun note(id: Long): Flow<Note?> = dao.observe(id)

    /** The note as stored: a locked one without its text and items. */
    suspend fun get(id: Long): Note? = dao.get(id)

    /** A locked note with its text and items decrypted, for while notes are unlocked; other notes as they are. */
    fun reveal(note: Note): Note {
        val secret = note.secret ?: return note
        val content = json.decodeFromString(Content.serializer(), cipher.decrypt(secret))
        return note.copy(body = content.body, items = content.items)
    }

    suspend fun anyLocked(): Boolean = dao.anyLocked()

    /** A note from something shared from another app: a page's title, some text or a link, pictures already added to [images]. */
    suspend fun createShared(title: String, body: String, pictures: List<String>): Long {
        val now = clock().instant()
        return dao.insert(Note(title = title.trim(), body = body.trim(), images = pictures, createdAt = now, editedAt = now))
    }

    /** Starts an empty note, a checklist with one empty item if [checklist]. Left blank, [discardIfBlank] removes it. */
    suspend fun create(checklist: Boolean): Long {
        val now = clock().instant()
        return dao.insert(Note(items = if (checklist) listOf(ChecklistItem(1, "")) else null, createdAt = now, editedAt = now))
    }

    /** Saves the note's title, text and items, encrypted if it's locked. Nothing changes, not even the edit time, if they're the same. */
    suspend fun save(note: Note) {
        val stored = dao.get(note.id) ?: return
        if (stored.locked) {
            val before = reveal(stored)
            if (before.title == note.title && before.body == note.body && before.items == note.items && before.images == note.images) return
            dao.update(stored.copy(title = note.title, secret = seal(note), images = note.images, editedAt = clock().instant()))
            return
        }
        val edited = stored.copy(title = note.title, body = note.body, items = note.items, images = note.images)
        if (edited != stored) dao.update(edited.copy(editedAt = clock().instant()))
    }

    suspend fun setPinned(ids: Collection<Long>, pinned: Boolean) = dao.setPinned(ids, pinned)

    /** Locks the note, encrypting its text, items and pictures, or takes the lock off. Notes must be unlocked. */
    suspend fun setLocked(id: Long, locked: Boolean) {
        val note = dao.get(id) ?: return
        if (note.locked == locked) return
        val pictures = note.images.map { images.reseal(it, sealed = locked) }
        dao.update(if (locked) note.copy(images = pictures).locked() else reveal(note).copy(locked = false, secret = null, images = pictures))
    }

    /** Removes a note that was left with nothing written in it. */
    suspend fun discardIfBlank(id: Long) {
        if (dao.get(id)?.isBlank == true) dao.remove(listOf(id))
    }

    /**
     * Deletes notes, keeping them for [Note.KEEP_DELETED] so [restore] can put them back, and returns
     * the ones kept. A note with nothing written in it is just gone.
     */
    suspend fun delete(ids: Collection<Long>): List<Long> {
        val (blank, written) = dao.get(ids).partition { it.isBlank }
        dao.remove(blank.map { it.id })
        return written.map { it.id }.also { dao.setDeleted(it, clock().instant()) }
    }

    /** Undoes [delete]: the notes come back as they were, in their old places. */
    suspend fun restore(ids: Collection<Long>) = dao.setDeleted(ids, null)

    /** Takes deleted notes and their pictures out for good. Notes that aren't deleted stay. */
    suspend fun deleteForever(ids: Collection<Long>) {
        val gone = dao.get(ids).filter { it.deletedAt != null }
        dao.remove(gone.map { it.id })
        images.delete(gone.flatMap { it.images })
    }

    /** Takes out notes deleted longer ago than they're kept. */
    suspend fun dropOldDeleted() {
        val before = clock().instant() - Note.KEEP_DELETED
        deleteForever(dao.all().filter { it.deletedAt?.isAfter(before) == false }.map { it.id })
    }

    /** Everything, as a backup file's text, locked notes decrypted and marked locked. Notes must be unlocked if any are locked. */
    suspend fun exportBackup(): String {
        val notes = dao.all().map(::reveal)
        val pictures = notes.flatMap { it.images }.mapNotNull { name -> images.read(name)?.let { images.id(name) to it } }.toMap()
        return Backup(notes.map { it.copy(images = it.images.map(images::id)) }, pictures).encode()
    }

    /** Deletes pictures no note has any more. */
    suspend fun tidyImages() = images.keepOnly(dao.all().flatMap { it.images }.toSet())

    /**
     * Replaces everything with a backup file's contents. Locked notes are locked again, if notes are
     * unlocked, or else (on a phone with no screen lock to lock them with) come back unlocked.
     * False, and nothing changed, if it isn't a Notes backup.
     */
    suspend fun importBackup(text: String): Boolean {
        val backup = Backup.decode(text) ?: return false
        val notes = backup.notes.map { note ->
            val lock = note.locked && cipher.isUnlocked
            val pictures = note.images.mapNotNull { id -> backup.images[id]?.let { images.write(id, it, sealed = lock) } }
            if (lock) note.copy(locked = false, images = pictures).locked() else note.copy(locked = false, images = pictures)
        }
        if (runCatching { dao.replaceAll(notes) }.isFailure) return false
        tidyImages()
        return true
    }

    private fun Note.locked(): Note = copy(locked = true, secret = seal(this), body = "", items = null)

    private fun seal(note: Note): String = cipher.encrypt(json.encodeToString(Content.serializer(), Content(note.body, note.items)))

    /** What a locked note keeps encrypted. */
    @Serializable
    private data class Content(val body: String = "", val items: List<ChecklistItem>? = null)

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
