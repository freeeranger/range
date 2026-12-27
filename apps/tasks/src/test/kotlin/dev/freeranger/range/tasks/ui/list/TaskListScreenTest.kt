package dev.freeranger.range.tasks.ui.list

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import dev.freeranger.range.tasks.data.Completion
import dev.freeranger.range.tasks.data.Repeat
import dev.freeranger.range.tasks.data.RepeatUnit
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.data.withSchedule
import dev.freeranger.range.ui.theme.RangeAccents
import dev.freeranger.range.ui.theme.RangeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** What can be ticked on which day, and that a task half written isn't lost. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp")
class TaskListScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val friday = LocalDate.of(2026, 10, 23)
    private val sunday = friday.plusDays(2)
    private val thursday = friday.minusDays(1)

    private fun task(id: Long, title: String, schedule: Schedule) = Task(id = id, title = title, createdAt = Instant.EPOCH).withSchedule(schedule, friday.atStartOfDay())

    private val stretch = task(1, "Stretch", Schedule(friday, listOf(LocalTime.of(8, 0)), Repeat(anchor = friday)))
    private val plants = task(2, "Water the plants", Schedule(sunday, emptyList(), Repeat(unit = RepeatUnit.Week, anchor = sunday)))
    private val state = TaskListState(
        tasks = listOf(stretch, plants),
        completions = listOf(Completion(taskId = 1, day = thursday, at = thursday.atTime(8, 5).atZone(ZoneId.systemDefault()).toInstant())),
        loaded = true,
    )

    private val asked = mutableListOf<Any>()

    @Composable
    private fun Screen(day: LocalDate? = null, state: TaskListState = this.state, now: LocalDateTime = friday.atTime(10, 0)) = RangeTheme(accent = RangeAccents.Tasks) {
        TaskListScreen(
            state = state,
            now = now,
            actions = TaskListActions(
                add = { title, details, schedule -> asked += Triple(title, details, schedule) },
                check = { id, day, _ -> asked += "check" to (id to day) },
                untick = { id, day -> asked += "untick" to (id to day) },
                skip = { id, day -> asked += "skip" to (id to day) },
                unskip = { id, day -> asked += "unskip" to (id to day) },
                openUpcoming = { asked += "upcoming" to it },
            ),
            initiallySelected = day,
        )
    }

    @Test
    fun `a wrong tick can be taken back on a gone day's page`() {
        compose.setContent { Screen(thursday) }
        compose.onNodeWithContentDescription("Mark “Stretch” not done").performClick()
        assertEquals(listOf<Any>("untick" to (1L to thursday)), asked)
    }

    @Test
    fun `a repeat's next day can be ticked off early from its page, its later days can't`() {
        compose.setContent { Screen(sunday) }
        compose.onNodeWithContentDescription("Mark “Stretch” done").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Mark “Water the plants” done").assertIsEnabled().performClick()
        assertEquals(listOf<Any>("check" to (2L to null)), asked)
    }

    @Test
    fun `a repeat's missed day can be skipped, and a skipped one put back`() {
        val saturday = friday.plusDays(1)
        val missed = stretch.copy(dueDate = saturday, occurrence = 2)
        val tasks = mutableStateOf(state.copy(tasks = listOf(missed, plants)))
        compose.setContent { Screen(friday, tasks.value, now = saturday.atTime(10, 0)) }
        compose.onNodeWithText("Skip").performClick()
        assertEquals(listOf<Any>("skip" to (1L to friday)), asked)

        tasks.value = state.copy(tasks = listOf(missed.copy(repeat = missed.repeat!!.copy(skipped = setOf(friday))), plants))
        compose.waitForIdle()
        compose.onNodeWithText("Skip").assertDoesNotExist()
        compose.onNodeWithText("Skipped").assertExists()
        compose.onNodeWithText("Undo").performClick()
        assertEquals("unskip" to (1L to friday), asked.last())
    }

    @Test
    fun `the calendar icon opens what's coming, on the day on show`() {
        compose.setContent { Screen(sunday) }
        compose.onNodeWithContentDescription("Upcoming").performClick()
        assertEquals(listOf<Any>("upcoming" to sunday), asked)
    }

    private fun title() = compose.onAllNodes(hasSetTextAction()).onFirst()

    @Test
    fun `a new task is for the day on show`() {
        compose.setContent { Screen(sunday) }
        compose.onNodeWithContentDescription("New task").performClick()
        title().performTextInput("Bake")
        compose.onNodeWithText("Add task").performClick()
        compose.waitForIdle()
        assertEquals(listOf<Any>(Triple("Bake", "", Schedule(sunday))), asked)

        // Added, so the next one starts empty.
        compose.onNodeWithContentDescription("New task").performClick()
        compose.onNodeWithText("Bake").assertDoesNotExist()
    }

    @Test
    fun `a task half written survives the sheet closing and the phone turning`() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { Screen() }
        compose.onNodeWithContentDescription("New task").performClick()
        title().performTextInput("Call the bank")
        compose.onNodeWithText("Tomorrow").performClick()
        compose.waitForIdle()

        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Call the bank").assertExists()

        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)).onFirst().performSemanticsAction(SemanticsActions.Dismiss)
        compose.waitForIdle()
        compose.onNodeWithText("Call the bank").assertDoesNotExist()

        compose.onNodeWithContentDescription("New task").performClick()
        compose.onAllNodesWithText("Call the bank").onFirst().assertExists()
        compose.onNodeWithText("Add task").performClick()
        compose.waitForIdle()
        assertEquals(listOf<Any>(Triple("Call the bank", "", Schedule(friday.plusDays(1)))), asked)
    }
}
