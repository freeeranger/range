package dev.freeranger.range.notes.ui

import android.os.Looper
import android.view.inputmethod.EditorInfo
import android.widget.Magnifier
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.viewModelScope
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import dev.freeranger.range.notes.data.ChecklistItem
import dev.freeranger.range.notes.data.Note
import dev.freeranger.range.notes.data.NoteCipher
import dev.freeranger.range.notes.data.NoteImages
import dev.freeranger.range.notes.data.NoteLock
import dev.freeranger.range.notes.data.NoteRepository
import dev.freeranger.range.notes.data.NotesDatabase
import dev.freeranger.range.notes.ui.list.NoteListScreen
import dev.freeranger.range.notes.ui.list.NoteListState
import dev.freeranger.range.notes.ui.note.NoteActions
import dev.freeranger.range.notes.ui.note.NoteScreen
import dev.freeranger.range.notes.ui.note.NoteViewModel
import dev.freeranger.range.ui.settings.RangeAppearance
import dev.freeranger.range.ui.theme.RangeAccents
import dev.freeranger.range.ui.theme.RangeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.time.Instant
import java.time.LocalDate
import kotlin.io.path.createTempDirectory

/** Taps, holds and types on the note page and the list, over the real view model and database. */
@OptIn(ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h915dp-night-xxhdpi")
class NoteScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), NotesDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .build()
    private val cipher = object : NoteCipher {
        override val isUnlocked = true
        override fun encrypt(plain: ByteArray) = plain
        override fun decrypt(sealed: ByteArray) = sealed
    }
    private val images = NoteImages(createTempDirectory("images").toFile(), cipher)
    private val repository = NoteRepository(database.notes(), cipher, images)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var viewModel: NoteViewModel
    private val opened = mutableListOf<String>()
    private var input: PlatformTextInputMethodRequest? = null

    private val note get() = viewModel.note!!

    /** Stops the delayed save and the page's reading first: either would fail the test if the database closed under it. */
    @After
    fun close() {
        runBlocking { scope.coroutineContext.job.cancelAndJoin() }
        if (::viewModel.isInitialized) {
            val page = viewModel.viewModelScope.coroutineContext.job
            page.cancel()
            // Its work ends on this thread, so waiting has to let that run.
            while (!page.isCompleted) {
                shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(5)
            }
        }
        database.close()
    }

    private fun open(body: String = "", items: List<ChecklistItem>? = null, title: String = "Trip", editing: Boolean = false) {
        val id = runBlocking {
            repository.create(checklist = false).also { repository.save(repository.get(it)!!.copy(title = title, body = body, items = items)) }
        }
        viewModel = NoteViewModel(id, repository, NoteLock(ApplicationProvider.getApplicationContext(), scope), images, scope)
        compose.setContent {
            val links = object : UriHandler {
                override fun openUri(uri: String) {
                    opened += uri
                }
            }
            CompositionLocalProvider(LocalUriHandler provides links) {
                RangeTheme(accent = RangeAccents.Notes, appearance = RangeAppearance(dynamicColor = false)) {
                    // Keeps what the focused field gives a keyboard, to type on it as one would.
                    InterceptPlatformTextInput(interceptor = { request, _ ->
                        input = request
                        awaitCancellation()
                    }) {
                        NoteScreen(
                            note = viewModel.note ?: return@InterceptPlatformTextInput,
                            today = LocalDate.now(),
                            actions = NoteActions(
                                setTitle = viewModel::setTitle,
                                setBody = viewModel::setBody,
                                setItemText = viewModel::setItemText,
                                setChecked = viewModel::setChecked,
                                removeItem = viewModel::removeItem,
                                restoreItem = viewModel::restoreItem,
                                addItem = viewModel::addItem,
                                reorder = viewModel::reorder,
                            ),
                            initiallyEditing = editing,
                        )
                    }
                }
            }
        }
        compose.waitUntil(10_000) { viewModel.note != null }
        compose.waitForIdle()
    }

    private fun items(vararg texts: String) = texts.mapIndexed { i, text -> ChecklistItem(i + 1L, text) }

    private fun texts() = note.items!!.map { it.text }

    /** Taps the middle of [word] in the text that has it. */
    private fun tapWord(text: String, word: String) = compose.onNodeWithText(text).performTouchInput { click(centerOf(text, word)) }

    private fun centerOf(text: String, word: String): Offset {
        val node = compose.onNodeWithText(text).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
        val layout = layouts.single()
        val at = layout.layoutInput.text.text.indexOf(word) + word.length / 2
        val inset = node.size.width - layout.size.width
        // The text sits inside the node's margins, the same on both sides for prose.
        return layout.getBoundingBox(at).centerLeft + Offset(inset / 2f + 1f, (node.size.height - layout.size.height) / 2f)
    }

    private fun cursor(): TextRange = compose.onNode(isFocused()).fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]

    private fun isWriting() = compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `tapping a word starts writing in it, past marks that don't show`() {
        open(body = "Bring **two** big bags")
        tapWord("Bring two big bags", "bags")
        compose.waitForIdle()
        assertEquals(TextRange("Bring **two** big ba".length), cursor())
    }

    @Test
    fun `tapping the title writes in the title, and under the words after them`() {
        open(body = "Ferry at 7:30")
        tapWord("Trip", "Trip")
        compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasText("Trip")).assertIsFocused()
        assertEquals(TextRange(2), cursor())
    }

    @Test
    fun `tapping under the words goes on after them`() {
        open(body = "Ferry at 7:30")
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).performTouchInput { click(Offset(center.x, height - 50f)) }
        compose.waitForIdle()
        assertEquals(TextRange("Ferry at 7:30".length), cursor())
    }

    @Test
    fun `a link opens instead`() {
        open(body = "See https://www.gotland.example now")
        tapWord("See https://www.gotland.example now", "gotland")
        compose.waitForIdle()
        assertEquals(listOf("https://www.gotland.example"), opened)
        assertFalse(isWriting())
    }

    @Test
    @Config(shadows = [NoMagnifier::class])
    fun `holding selects text instead, and the next tap only lets go of it`() {
        open(body = "Bring two big bags")
        compose.onNodeWithText("Bring two big bags").performTouchInput { longClick(centerOf("Bring two big bags", "two")) }
        compose.waitForIdle()
        assertFalse(isWriting())
        tapWord("Bring two big bags", "bags")
        compose.waitForIdle()
        assertFalse(isWriting())
        // Any sooner and the two would be a double tap, which selects a word.
        compose.mainClock.advanceTimeBy(1_000)
        tapWord("Bring two big bags", "bags")
        compose.waitForIdle()
        assertTrue(isWriting())
    }

    @Test
    fun `a checkbox in the text ticks where it is, reading or writing`() {
        open(body = "Before we go:\n- [ ] Water the plants\nThen lock up.")
        compose.onNode(isToggleable()).performClick()
        compose.waitForIdle()
        assertEquals("Before we go:\n- [x] Water the plants\nThen lock up.", note.body)
        assertFalse(isWriting())

        compose.onNodeWithText("Then lock up.").performTouchInput { click(centerLeft + Offset(60f, 0f)) }
        compose.waitForIdle()
        assertTrue(isWriting())
        compose.onNode(isToggleable()).performClick()
        compose.waitForIdle()
        assertEquals("Before we go:\n- [ ] Water the plants\nThen lock up.", note.body)
    }

    @Test
    fun `items are added while reading, one after another`() {
        open(items = items("Milk"))
        val field = compose.onNode(hasSetTextAction())
        field.performClick()
        field.performTextInput("Eg")
        field.performTextInput("gs")
        assertEquals(listOf("Milk", "Eggs"), texts())
        field.performTextInput("\n")
        field.performTextInput("Bread\nJam\n")
        compose.waitForIdle()
        assertEquals(listOf("Milk", "Eggs", "Bread", "Jam"), texts())
        compose.onAllNodes(isToggleable()).assertCountEquals(4)
        // Enter with nothing typed is done.
        field.performTextInput("\n")
        compose.waitForIdle()
        assertEquals(listOf("Milk", "Eggs", "Bread", "Jam"), texts())
        compose.onAllNodes(isFocused() and hasSetTextAction()).assertCountEquals(0)
    }

    @Test
    fun `backspace in an empty item takes it away and goes on in the one before`() {
        open(items = items("Milk", "", "Bread"), editing = true)
        compose.onNode(hasSetTextAction() and hasText("")).performClick()
        compose.onNode(isFocused()).performKeyInput { pressKey(Key.Backspace) }
        compose.waitForIdle()
        assertEquals(listOf("Milk", "Bread"), texts())
        compose.onNode(hasSetTextAction() and hasText("Milk")).assertIsFocused()
        assertEquals(TextRange(4), cursor())
    }

    @Test
    fun `a keyboard that deletes nothing instead of sending backspace does the same`() {
        open(items = items("", "Bread"), editing = true)
        compose.onNode(hasSetTextAction() and hasText("")).performClick()
        compose.waitForIdle()
        compose.runOnUiThread { input!!.createInputConnection(EditorInfo()).deleteSurroundingText(1, 0) }
        compose.waitForIdle()
        assertEquals(listOf("Bread"), texts())
        // The first item has none before it, so the one after takes over, from its start.
        compose.onNode(hasSetTextAction() and hasText("Bread")).assertIsFocused()
        assertEquals(TextRange(0), cursor())
        // Backspace where there's text only deletes text.
        compose.runOnUiThread { input!!.createInputConnection(EditorInfo()).deleteSurroundingText(1, 0) }
        compose.waitForIdle()
        assertEquals(listOf("Bread"), texts())
    }

    @Test
    fun `removing an item offers undo, which puts it back where it was`() {
        open(items = items("Milk", "Eggs", "Bread"), editing = true)
        compose.onNode(hasSetTextAction() and hasText("Eggs")).performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Remove item").performClick()
        compose.waitForIdle()
        assertEquals(listOf("Milk", "Bread"), texts())
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertEquals(listOf("Milk", "Eggs", "Bread"), texts())
    }

    @Test
    fun `holding a card picks it out, and then taps pick others until it's done`() {
        val now = Instant.now()
        fun note(id: Long, title: String, pinned: Boolean = false) = Note(id, title, pinned = pinned, createdAt = now, editedAt = now)
        val opened = mutableListOf<Long>()
        val pins = mutableListOf<Pair<Set<Long>, Boolean>>()
        val deletions = mutableListOf<Set<Long>>()
        compose.setContent {
            RangeTheme(accent = RangeAccents.Notes, appearance = RangeAppearance(dynamicColor = false)) {
                NoteListScreen(
                    NoteListState(listOf(note(1, "One", pinned = true), note(2, "Two"), note(3, "Three")), loaded = true),
                    onOpen = { opened += it },
                    onCreate = {},
                    onOpenSettings = {},
                    onPin = { ids, pinned -> pins += ids to pinned },
                    onDelete = { deletions += it },
                )
            }
        }
        compose.onNodeWithText("Two").performTouchInput { longClick() }
        compose.onNodeWithText("One").performClick()
        compose.onNodeWithText("Three").performClick()
        compose.onNodeWithText("Three").performClick()
        compose.onNodeWithText("2 selected").assertExists()
        compose.onNodeWithContentDescription("Delete").performClick()
        assertEquals(listOf(setOf(1L, 2L)), deletions)
        // One of them isn't pinned yet, so this pins.
        compose.onNodeWithContentDescription("Pin").performClick()
        assertEquals(listOf(setOf(1L, 2L) to true), pins)
        compose.waitForIdle()
        compose.onNodeWithText("Three").performClick()
        assertEquals(listOf(3L), opened)
    }
}

/** Robolectric has no surface to draw the magnifier on that shows while text is being selected. */
@Implements(Magnifier::class)
class NoMagnifier {
    @Implementation
    fun show(x: Float, y: Float) = Unit

    @Implementation
    fun show(x: Float, y: Float, magnifierX: Float, magnifierY: Float) = Unit

    @Implementation
    fun update() = Unit

    @Implementation
    fun dismiss() = Unit
}
