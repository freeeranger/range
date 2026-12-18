package dev.freeranger.range.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.freeranger.range.tasks.data.Completion
import dev.freeranger.range.tasks.data.HistoryView
import dev.freeranger.range.tasks.data.Repeat
import dev.freeranger.range.tasks.data.RepeatEnd
import dev.freeranger.range.tasks.data.RepeatUnit
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.data.check
import dev.freeranger.range.tasks.data.rescheduled
import dev.freeranger.range.tasks.data.withSchedule
import dev.freeranger.range.tasks.ui.detail.PastEndDialog
import dev.freeranger.range.tasks.ui.detail.TaskDetailActions
import dev.freeranger.range.tasks.ui.detail.TaskDetailScreen
import dev.freeranger.range.tasks.ui.detail.TaskHistoryScreen
import dev.freeranger.range.tasks.ui.list.TaskListActions
import dev.freeranger.range.tasks.ui.list.TaskListScreen
import dev.freeranger.range.tasks.ui.list.TaskListState
import dev.freeranger.range.tasks.ui.schedule.ScheduleSheet
import dev.freeranger.range.tasks.ui.settings.TasksSettingsScreen
import dev.freeranger.range.ui.components.RangeTimePickerDialog
import dev.freeranger.range.ui.settings.RangeAboutScreen
import dev.freeranger.range.ui.settings.RangeAppIcon
import dev.freeranger.range.ui.settings.RangeAppearance
import dev.freeranger.range.ui.settings.RangeBackup
import dev.freeranger.range.ui.settings.RangeLicense
import dev.freeranger.range.ui.settings.RangeLicenseScreen
import dev.freeranger.range.ui.settings.RangeSettingsScreen
import dev.freeranger.range.ui.update.RangeUpdatesUi
import dev.freeranger.range.ui.update.UpdateChannel
import dev.freeranger.range.ui.update.UpdateDialog
import dev.freeranger.range.ui.update.UpdateInstall
import dev.freeranger.range.ui.update.UpdateStatus
import dev.freeranger.range.ui.settings.ThemeMode
import dev.freeranger.range.ui.theme.RangeAccents
import dev.freeranger.range.ui.theme.RangeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Renders every screen on the JVM, sheets and dialogs included.
 * `./gradlew :apps:tasks:recordRoborazziDebug` updates apps/tasks/screenshots.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val friday = LocalDate.of(2026, 10, 23)
    private val now = friday.atTime(10, 0)
    private val nowInstant = now.atZone(ZoneId.systemDefault()).toInstant()
    private val morning = LocalTime.of(8, 0)
    private val evening = LocalTime.of(20, 0)

    private fun task(id: Long, title: String, details: String = "", schedule: Schedule? = null) =
        Task(id = id, title = title, details = details, createdAt = Instant.EPOCH).withSchedule(schedule, friday.atStartOfDay())

    private val vitamins = task(2, "Take vitamins", "With breakfast and dinner", Schedule(friday, listOf(morning, evening), Repeat(anchor = friday)))
        .check(friday.atTime(8, 5), nowInstant)

    // Ticked off for this week already: on Sunday's occurrence, which can't be ticked yet.
    private val plants = task(4, "Water the plants", schedule = Schedule(friday.plusDays(2), emptyList(), Repeat(unit = RepeatUnit.Week, anchor = friday.plusDays(2))))

    private val thursday = friday.minusDays(1)

    // Twice a day since April: a day missed or left one of two here and there, today's morning done.
    private val since = friday.minusDays(200)
    private val missedDays = setOf(4L, 20L, 47L, 63L, 90L, 111L, 140L, 166L, 181L).map(friday::minusDays).toSet()
    private val partDays = setOf(6L, 14L, 33L, 75L, 128L, 152L).map(friday::minusDays).toSet()
    private val vitaminsSince = Task(id = 9, title = "Take vitamins", details = "With breakfast and dinner", createdAt = since.atTime(7, 0).atZone(ZoneId.systemDefault()).toInstant())
        .withSchedule(Schedule(since, listOf(morning, evening), Repeat(anchor = since)), since.atTime(7, 0))
        .copy(dueDate = friday, occurrence = 201)
        .check(friday.atTime(8, 5), nowInstant)
    private val vitaminsHistory = generateSequence(since) { it.plusDays(1) }
        .takeWhile { it < friday }
        .filter { it !in missedDays }
        .map { day ->
            Completion(taskId = 9, day = day, at = day.atTime(20, 5).atZone(ZoneId.systemDefault()).toInstant(), steps = 2, ticks = if (day in partDays) 1 else 2)
        }
        .toList()

    private fun ticked(id: Long, at: LocalDateTime) = Completion(taskId = id, day = at.toLocalDate(), at = at.atZone(ZoneId.systemDefault()).toInstant())

    private val state = TaskListState(
        tasks = listOf(
            task(1, "Pay rent", schedule = Schedule(thursday)),
            vitamins,
            task(3, "Book a dentist appointment", details = "Ask about the Tuesday slots", schedule = Schedule(friday.plusDays(1), listOf(LocalTime.of(9, 30)))),
            plants,
            task(5, "Buy oat milk"),
            task(6, "Stretch", schedule = Schedule(friday, listOf(LocalTime.of(7, 0)), Repeat(anchor = friday))).check(friday.atTime(7, 5), nowInstant),
            task(7, "Renew bike insurance").copy(completedAt = nowInstant),
            task(8, "Return library books").copy(completedAt = thursday.atTime(17, 30).atZone(ZoneId.systemDefault()).toInstant()),
        ),
        completions = listOf(
            ticked(6, friday.atTime(7, 5)),
            ticked(7, now),
            ticked(2, thursday.atTime(20, 10)),
            ticked(6, thursday.atTime(7, 5)),
            ticked(8, thursday.atTime(17, 30)),
        ),
        loaded = true,
    )

    @Composable
    private fun List(
        initiallyAdding: Boolean = false,
        initiallyShowingCompleted: Boolean = false,
        listState: TaskListState = state,
        day: LocalDate? = null,
    ) =
        TaskListScreen(
            state = listState,
            now = now,
            actions = TaskListActions(),
            initiallySelected = day,
            initiallyAdding = initiallyAdding,
            initiallyShowingCompleted = initiallyShowingCompleted,
        )

    @Test
    fun list() = capture { List() }

    @Test
    fun listCompletedOpen() = capture { List(initiallyShowingCompleted = true) }

    @Test
    fun scheduleEndsAfter() {
        val start = friday.minusDays(17)
        compose.setContent {
            RangeTheme(accent = RangeAccents.Tasks, appearance = RangeAppearance(dynamicColor = false)) {
                ScheduleSheet(
                    initial = Schedule(start, emptyList(), Repeat(end = RepeatEnd.After(30), anchor = start)),
                    today = friday,
                    onDone = {},
                    onDismiss = {},
                )
            }
        }
        compose.onNodeWithText("Last day", substring = true).performScrollTo()
        compose.waitForIdle()
        captureScreenRoboImage()
    }

    private fun updates(status: UpdateStatus) = RangeUpdatesUi(
        version = "0.1.0-nightly.97",
        channel = UpdateChannel.Nightly,
        install = UpdateInstall.Ask,
        status = status,
        onChannelChange = {},
        onInstallChange = {},
        onCheck = {},
        onUpdate = {},
    )

    // The shared Updates section, scrolled to, with an update waiting.
    @Test
    fun settingsUpdates() {
        compose.setContent {
            RangeTheme(accent = RangeAccents.Tasks, appearance = RangeAppearance(dynamicColor = false)) {
                RangeSettingsScreen(
                    appearance = RangeAppearance(dynamicColor = false),
                    onAppearanceChange = {},
                    onBack = {},
                    onOpenAbout = {},
                    updates = updates(UpdateStatus.Available("0.1.0-nightly.99", listOf("Let tasks be added and ticked off for gone days"))),
                )
            }
        }
        compose.onNodeWithText("Version", substring = true).performScrollTo()
        compose.waitForIdle()
        captureScreenRoboImage()
    }

    @Test
    fun updateDownloading() = capture {
        List()
        UpdateDialog("Tasks", UpdateStatus.Downloading("0.1.0-nightly.99", 40), onClose = {})
    }

    @Test
    @Config(qualifiers = "sv-rSE-$PHONE")
    fun listSwedish() = capture { List(initiallyShowingCompleted = true) }

    @Test
    fun listMonday() = capture { List(day = friday.plusDays(3)) }

    @Test
    fun listYesterday() = capture { List(day = thursday) }

    /** A week across two months, a year ahead: the top bar names the selected day's month and year. */
    @Test
    fun listNextYear() = capture { List(day = LocalDate.of(2027, 11, 1)) }

    /** Halfway through swiping from today to tomorrow. */
    @Test
    fun listSwiping() {
        compose.setContent { RangeTheme(accent = RangeAccents.Tasks, appearance = RangeAppearance(dynamicColor = false)) { List() } }
        compose.onAllNodesWithText("Buy oat milk").onFirst().performTouchInput {
            down(center)
            moveBy(Offset(-width * 0.45f, 0f), delayMillis = 100)
        }
        compose.waitForIdle()
        captureScreenRoboImage()
    }

    @Test
    @Config(qualifiers = "sv-rSE-$PHONE")
    fun listYesterdaySwedish() = capture { List(day = thursday) }

    @Test
    @Config(qualifiers = "sv-rSE-$PHONE")
    fun listMondaySwedish() = capture { List(day = friday.plusDays(3)) }

    @Test
    fun listEmpty() = capture { List(listState = TaskListState(loaded = true)) }

    @Test
    fun listAllDone() = capture {
        List(listState = state.copy(tasks = state.tasks.filter { it.id in setOf(6L, 7L) }, completions = state.completions.filter { it.taskId in setOf(6L, 7L) }))
    }

    @Test
    fun listDeleted() = capture {
        val snackbar = remember { SnackbarHostState() }
        LaunchedEffect(Unit) { snackbar.showSnackbar("“Book a dentist appointment” deleted", actionLabel = "Undo", duration = SnackbarDuration.Indefinite) }
        TaskListScreen(state = state, now = now, actions = TaskListActions(), snackbar = snackbar)
    }

    @Test
    fun newTask() = capture { List(initiallyAdding = true) }

    @Test
    fun scheduleRepeatingWeekly() = capture {
        List()
        ScheduleSheet(
            initial = Schedule(
                date = friday,
                times = listOf(LocalTime.of(7, 30), LocalTime.of(18, 0)),
                repeat = Repeat(unit = RepeatUnit.Week, weekdays = setOf(1, 3, 5), end = RepeatEnd.After(10), anchor = friday),
            ),
            today = friday,
            onDone = {},
            onDismiss = {},
            onClear = {},
        )
    }

    @Test
    @Config(qualifiers = "+notnight")
    fun listLight() = capture(RangeAppearance(theme = ThemeMode.Light, dynamicColor = false)) { List(initiallyShowingCompleted = true) }

    @Test
    fun listPureBlack() = capture(RangeAppearance(dynamicColor = false, pureBlack = true)) { List() }

    @Test
    fun icon() = capture {
        Row(Modifier.padding(32.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            RangeAppIcon(R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground, size = 160.dp)
            RangeAppIcon(R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground, size = 64.dp)
        }
    }

    @Test
    fun timePicker() = capture {
        List()
        RangeTimePickerDialog(LocalTime.of(20, 0), "Select time", "OK", "Cancel", onConfirm = {}, onDismiss = {})
    }

    @Test
    fun detail() = capture { TaskDetailScreen(vitaminsSince, now, TaskDetailActions(), history = vitaminsHistory) }

    @Composable
    private fun History(view: HistoryView, initialDay: LocalDate = friday) {
        var shown by remember { mutableStateOf(view) }
        TaskHistoryScreen(vitaminsSince, vitaminsHistory, friday, shown, onPickView = { shown = it }, onBack = {}, onOpenDay = {}, initialDay = initialDay)
    }

    @Test
    fun historyWeek() = capture { History(HistoryView.Week) }

    @Test
    fun historyMonth() = capture { History(HistoryView.Month) }

    @Test
    fun historyLastMonth() = capture { History(HistoryView.Month, initialDay = friday.minusMonths(1)) }

    @Test
    fun historyYear() = capture { History(HistoryView.Year) }

    @Test
    @Config(qualifiers = "sv-rSE-$PHONE")
    fun historyMonthSwedish() = capture { History(HistoryView.Month) }

    @Test
    @Config(qualifiers = "sv-rSE-$PHONE")
    fun detailSwedish() = capture { TaskDetailScreen(vitaminsSince, now, TaskDetailActions(), history = vitaminsHistory) }

    // Stretching every day since 1 October; the edit ends it after 10 times on day 23.
    private val pastEnd = task(6, "Stretch", schedule = Schedule(friday.minusDays(22), emptyList(), Repeat(anchor = friday.minusDays(22))))
        .rescheduled(Schedule(friday.minusDays(22), emptyList(), Repeat(end = RepeatEnd.After(10), anchor = friday.minusDays(22))), now)

    @Composable
    private fun PastEnd() {
        TaskDetailScreen(pastEnd, now, TaskDetailActions())
        PastEndDialog(pastEnd, friday, onLastDay = {}, onEndNow = {}, onDismiss = {})
    }

    @Test
    fun detailPastEnd() = capture { PastEnd() }

    @Test
    @Config(qualifiers = "sv-rSE-$PHONE")
    fun detailPastEndSwedish() = capture { PastEnd() }

    @Test
    fun detailLocked() = capture { TaskDetailScreen(plants, now, TaskDetailActions()) }

    @Test
    fun detailAnytime() = capture { TaskDetailScreen(state.tasks.first { it.id == 5L }, now, TaskDetailActions()) }

    @Test
    fun settings() = capture { Settings() }

    @Test
    fun settingsPickingTime() = capture { Settings(initiallyPickingTime = true) }

    @Test
    @Config(qualifiers = "sv-rSE-$PHONE")
    fun settingsSwedish() = capture { Settings() }

    @Composable
    private fun Settings(initiallyPickingTime: Boolean = false) = TasksSettingsScreen(
        appearance = RangeAppearance(),
        onAppearanceChange = {},
        allDayReminder = LocalTime.of(8, 30),
        onAllDayReminderChange = {},
        onBack = {},
        onOpenAbout = {},
        backup = RangeBackup("Tasks", "tasks", CoroutineScope(Dispatchers.Unconfined), { "" }, { true }, { true }),
        initiallyPickingTime = initiallyPickingTime,
    )

    @Test
    fun about() = capture {
        RangeAboutScreen(
            appName = "Range Tasks",
            iconBackground = R.drawable.ic_launcher_background,
            iconForeground = R.drawable.ic_launcher_foreground,
            onBack = {},
            onOpenLicense = {},
            onOpenComponents = {},
        )
    }

    @Test
    fun license() = capture { RangeLicenseScreen(RangeLicense.Gpl3, onBack = {}) }

    /** Material You is off so screenshots don't depend on a wallpaper. */
    private fun capture(appearance: RangeAppearance = RangeAppearance(dynamicColor = false), content: @Composable () -> Unit) {
        compose.setContent { RangeTheme(accent = RangeAccents.Tasks, appearance = appearance, content = content) }
        compose.waitForIdle()
        captureScreenRoboImage()
    }
}

private const val PHONE = "w412dp-h915dp-night-xxhdpi"
