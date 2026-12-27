package dev.freeranger.range.tasks

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import dev.freeranger.range.tasks.data.Repeat
import dev.freeranger.range.tasks.data.RepeatUnit
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.ui.common.TaskFormat
import dev.freeranger.range.ui.theme.RangeAccents
import dev.freeranger.range.ui.theme.RangeTheme
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.LocalDate

/** The whole app, on its real database: whatever was ticked off or deleted, the list offers it back. */
@RunWith(RobolectricTestRunner::class)
@Config(application = TasksApplication::class, qualifiers = "w412dp-h915dp")
class UndoTest {
    @get:Rule
    val compose = createComposeRule()

    private val container = (ApplicationProvider.getApplicationContext<Application>() as TasksApplication).container
    private val repository = container.repository

    private fun open() = runBlocking { repository.tasks.first().filter { it.completedAt == null }.map { it.title }.sorted() }

    /** Lets the database, the pause before a row leaves and the page transitions all finish. */
    private fun settle() = repeat(12) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        Thread.sleep(25)
        compose.waitForIdle()
    }

    @Before
    fun start() {
        runBlocking { listOf("Pay rent", "Call the bank", "Buy oat milk").forEach { repository.add(it, schedule = Schedule(LocalDate.now())) } }
        compose.setContent {
            RangeTheme(accent = RangeAccents.Tasks) {
                CompositionLocalProvider(LocalAppContainer provides container) { TasksApp(taskToOpen = null, onTaskOpened = {}) }
            }
        }
        settle()
    }

    /** What the app still has running would otherwise fail the next test. */
    @After
    fun stop() = runBlocking { container.scope.coroutineContext.job.cancelAndJoin() }

    @Test
    fun `three ticks in a row can all be undone`() {
        listOf("Pay rent", "Call the bank", "Buy oat milk").forEach {
            compose.onNodeWithContentDescription("Mark “$it” done").performClick()
            settle()
        }
        assertEquals(emptyList<String>(), open())

        listOf("Buy oat milk", "Call the bank", "Pay rent").forEach {
            compose.onNodeWithText("“$it” done").assertExists()
            compose.onNodeWithText("Undo").performClick()
            settle()
        }
        assertEquals(listOf("Buy oat milk", "Call the bank", "Pay rent"), open())
        compose.onNodeWithText("Undo").assertDoesNotExist()
    }

    @Test
    fun `skipping from a task's page can be undone from the list or from Upcoming, wherever it was opened`() {
        val today = LocalDate.now()
        val nextWeek = today.plusWeeks(1)
        val id = runBlocking { repository.add("Water the plants", schedule = Schedule(today, repeat = Repeat(unit = RepeatUnit.Week, anchor = today))) }
        val day = { runBlocking { repository.get(id)!!.dueDate } }
        val skip = {
            compose.onAllNodesWithText("Water the plants").onFirst().performClick()
            settle()
            compose.onNodeWithContentDescription("More").performClick()
            compose.onNodeWithText("Skip ", substring = true).performClick()
            settle()
        }
        settle()
        skip()
        assertEquals(nextWeek, day())
        compose.onNodeWithText("“Water the plants” skipped").assertExists()
        // The snackbar's, over the one on the skipped row.
        compose.onAllNodesWithText("Undo").onLast().performClick()
        settle()
        assertEquals(today, day())

        runBlocking { repository.check(id) }
        compose.onNodeWithContentDescription("Upcoming").performClick()
        settle()
        skip()
        assertEquals(nextWeek.plusWeeks(1), day())
        compose.onNodeWithText("Undo").performClick()
        settle()
        assertEquals(nextWeek, day())

        // A day's heading opens it in the list.
        compose.onNodeWithText(TaskFormat(ApplicationProvider.getApplicationContext()).day(nextWeek, today)).performClick()
        settle()
        compose.onNodeWithContentDescription("New task").assertExists()
        compose.onNodeWithContentDescription("Mark “Water the plants” done").assertExists()
    }

    @Test
    fun `finishing or deleting from a task's page can be undone from the list`() {
        compose.onNodeWithText("Pay rent").performClick()
        settle()
        compose.onNodeWithText("Mark done").performClick()
        settle()
        assertEquals(listOf("Buy oat milk", "Call the bank"), open())
        compose.onNodeWithText("“Pay rent” done").assertExists()
        compose.onNodeWithText("Undo").performClick()
        settle()

        compose.onNodeWithText("Pay rent").performClick()
        settle()
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Delete task").performClick()
        settle()
        assertEquals(listOf("Buy oat milk", "Call the bank"), open())
        compose.onNodeWithText("Undo").performClick()
        settle()
        assertEquals(listOf("Buy oat milk", "Call the bank", "Pay rent"), open())
    }
}
