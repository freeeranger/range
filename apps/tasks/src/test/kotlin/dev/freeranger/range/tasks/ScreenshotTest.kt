package dev.freeranger.range.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.freeranger.range.tasks.data.Completion
import dev.freeranger.range.tasks.data.Repeat
import dev.freeranger.range.tasks.data.RepeatEnd
import dev.freeranger.range.tasks.data.RepeatUnit
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.data.check
import dev.freeranger.range.tasks.data.withSchedule
import dev.freeranger.range.tasks.ui.detail.TaskDetailActions
import dev.freeranger.range.tasks.ui.detail.TaskDetailScreen
import dev.freeranger.range.tasks.ui.detail.TaskHistoryScreen
import dev.freeranger.range.tasks.ui.list.TaskListActions
import dev.freeranger.range.tasks.ui.list.TaskListScreen
import dev.freeranger.range.tasks.ui.list.TaskListState
import dev.freeranger.range.tasks.ui.schedule.DateSheet
import dev.freeranger.range.tasks.ui.schedule.ReminderSheet
import dev.freeranger.range.tasks.ui.schedule.RepeatSheet
import dev.freeranger.range.tasks.ui.settings.TasksSettingsScreen
import dev.freeranger.range.tasks.ui.upcoming.UpcomingScreen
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
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Renders every screen on the JVM, sheets and dialogs included.
 * `./gradlew :apps:tasks:recordRoborazziGithubDebug` updates apps/tasks/screenshots.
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

    // Ticked off for this week already: on Sunday's occurrence, which can be done early.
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
        initiallyShowingDone: Boolean = false,
        listState: TaskListState = state,
        day: LocalDate? = null,
    ) =
        TaskListScreen(
            state = listState,
            now = now,
            actions = TaskListActions(),
            initiallySelected = day,
            initiallyAdding = initiallyAdding,
            initiallyShowingDone = initiallyShowingDone,
        )

    @Test
    fun list() = capture { List() }

    @Test
    fun listDoneOpen() = capture { List(initiallyShowingDone = true) }

    /** Enough to scroll: the week strip folds away and + down to its icon. */
    @Test
    fun listScrolled() {
        val many = state.copy(tasks = state.tasks + (20L..32L).map { task(it, "Something to do, number ${it - 19}", schedule = Schedule(friday)) })
        compose.setContent { RangeTheme(accent = RangeAccents.Tasks, appearance = RangeAppearance(dynamicColor = false)) { List(listState = many) } }
        compose.onNodeWithText("Pay rent").performTouchInput { swipeUp(startY = 0f, endY = -400f, durationMillis = 300) }
        compose.waitForIdle()
        captureScreenRoboImage()
    }

    @Test
    @Config(qualifiers = "w915dp-h412dp-land-night-xxhdpi")
    fun listLandscape() = capture { List() }

    @Test
    fun sheetDate() = capture {
        List()
        DateSheet("Date", friday.plusDays(6), friday, onPick = {}, onDismiss = {}, onAnytime = {})
    }

    @Test
    fun sheetDatePickingMonth() {
        compose.setContent {
            RangeTheme(accent = RangeAccents.Tasks, appearance = RangeAppearance(dynamicColor = false)) {
                List()
                DateSheet("Starts", friday, friday, onPick = {}, onDismiss = {})
            }
        }
        compose.onNodeWithText("October 2026").performClick()
        compose.waitForIdle()
        captureScreenRoboImage()
    }

    @Test
    fun sheetReminder() = capture {
        List()
        ReminderSheet(Schedule(friday), now, onDone = {}, onDismiss = {})
    }

    private val twice = Schedule(friday, listOf(LocalTime.of(7, 30), LocalTime.of(18, 0)), Repeat(anchor = friday), tickOnce = true)

    @Test
    fun sheetReminderSeveral() = capture {
        List()
        ReminderSheet(twice, now, onDone = {}, onDismiss = {})
    }

    @Test
    @Config(qualifiers = "sv-rSE-$PHONE")
    fun sheetReminderSeveralSwedish() = capture {
        List()
        ReminderSheet(twice, now, onDone = {}, onDismiss = {})
    }

    // Every day since the 6th, ending after 30 times counted from there.
    private val ending = friday.minusDays(17).let { Schedule(it, emptyList(), Repeat(end = RepeatEnd.After(30), anchor = it)) }
    private val weekly = Schedule(friday, emptyList(), Repeat(every = 2, unit = RepeatUnit.Week, weekdays = setOf(1, 3, 5), end = RepeatEnd.OnDate(friday.plusMonths(2)), anchor = friday))

    @Test
    fun sheetRepeatWeekly() = capture {
        List()
        RepeatSheet(weekly, friday, friday, onDone = {}, onDismiss = {})
    }

    @Test
    @Config(qualifiers = "sv-rSE-$PHONE")
    fun sheetRepeatWeeklySwedish() = capture {
        List()
        RepeatSheet(weekly, friday, friday, onDone = {}, onDismiss = {})
    }

    @Test
    @Config(qualifiers = "+notnight")
    fun sheetRepeatWeeklyLight() = capture(RangeAppearance(theme = ThemeMode.Light, dynamicColor = false)) {
        List()
        RepeatSheet(weekly, friday, friday, onDone = {}, onDismiss = {})
    }

    @Test
    fun sheetRepeatEndsAfter() = capture {
        List()
        RepeatSheet(ending, friday, friday, onDone = {}, onDismiss = {})
    }

    @Test
    fun sheetRepeatNever() = capture {
        List()
        RepeatSheet(Schedule(friday), friday, friday, onDone = {}, onDismiss = {})
    }

    private val firstMonday = Schedule(friday.plusDays(10), emptyList(), Repeat(unit = RepeatUnit.Month, weekdays = setOf(1), weekOfMonth = 1, anchor = friday.plusDays(10)))
    private val afterDone = Schedule(friday.minusDays(1), emptyList(), Repeat(every = 3, afterDone = true, anchor = friday.minusDays(1)))

    @Test
    fun sheetRepeatFirstMonday() = capture {
        List()
        RepeatSheet(firstMonday, firstMonday.date, friday, onDone = {}, onDismiss = {})
    }

    @Test
    @Config(qualifiers = "sv-rSE-$PHONE")
    fun sheetRepeatFirstMondaySwedish() = capture {
        List()
        RepeatSheet(firstMonday, firstMonday.date, friday, onDone = {}, onDismiss = {})
    }

    @Test
    fun sheetRepeatAfterDone() = capture {
        List()
        RepeatSheet(afterDone, afterDone.date, friday, onDone = {}, onDismiss = {})
    }

    @Test
    @Config(qualifiers = "sv-rSE-$PHONE")
    fun sheetRepeatAfterDoneSwedish() = capture {
        List()
        RepeatSheet(afterDone, afterDone.date, friday, onDone = {}, onDismiss = {})
    }

    private val planned = state.copy(
        tasks = state.tasks + listOf(
            task(21, "Pay rent", schedule = Schedule(friday.plusDays(7), emptyList(), Repeat(unit = RepeatUnit.Month, weekdays = setOf(5), weekOfMonth = Repeat.LAST_WEEK, anchor = friday.plusDays(7)))),
            task(22, "Gym", schedule = Schedule(friday.plusDays(3), listOf(LocalTime.of(18, 0)), Repeat(unit = RepeatUnit.Week, weekdays = setOf(1, 4), anchor = friday.plusDays(3)))),
            task(23, "Antibiotics", schedule = Schedule(friday, listOf(morning, evening), Repeat(end = RepeatEnd.OnDate(friday.plusDays(6)), anchor = friday))),
            task(24, "Mum’s birthday", schedule = Schedule(LocalDate.of(2026, 12, 12), emptyList(), Repeat(unit = RepeatUnit.Year, anchor = LocalDate.of(2026, 12, 12)))),
        ),
    )

    @Composable
    private fun Coming(day: LocalDate = friday, listState: TaskListState = planned) =
        UpcomingScreen(listState.tasks, listState.completions, selected = day, today = friday, onBack = {}, onOpenTask = {}, onOpenDay = {})

    @Test
    fun upcoming() = capture { Coming() }

    @Test
    @Config(qualifiers = "+notnight")
    fun upcomingLight() = capture(RangeAppearance(theme = ThemeMode.Light, dynamicColor = false)) { Coming() }

    @Test
    @Config(qualifiers = "sv-rSE-$PHONE")
    fun upcomingSwedish() = capture { Coming() }

    @Test
    fun upcomingDecember() = capture { Coming(day = LocalDate.of(2026, 12, 9)) }

    @Test
    fun upcomingEmpty() = capture { Coming(listState = TaskListState(loaded = true)) }

    // Skipped on Thursday; the stretch was missed.
    private val withSkipped = plants.copy(id = 25, title = "Practise piano", repeat = Repeat(anchor = friday.minusDays(9), skipped = setOf(thursday, friday)), dueDate = friday.plusDays(1))
    private val missing = task(26, "Read", schedule = Schedule(friday.minusDays(9), listOf(LocalTime.of(21, 0)), Repeat(anchor = friday.minusDays(9)))).copy(dueDate = friday)

    @Test
    fun listYesterdaySkipped() = capture { List(listState = state.copy(tasks = state.tasks + withSkipped + missing), day = thursday) }

    @Test
    fun listSkipped() = capture { List(listState = state.copy(tasks = state.tasks + withSkipped)) }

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
    fun listSwedish() = capture { List(initiallyShowingDone = true) }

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

    /** Nothing today, but something coming. */
    @Test
    fun listFreeDay() = capture { List(listState = state.copy(tasks = listOf(plants), completions = emptyList())) }

    @Test
    fun listNothingPlanned() = capture { List(listState = TaskListState(tasks = listOf(state.tasks.first()), loaded = true), day = friday.plusDays(4)) }

    @Test
    @Config(qualifiers = "+notnight")
    fun listAllDoneLight() = capture(RangeAppearance(theme = ThemeMode.Light, dynamicColor = false)) {
        List(listState = state.copy(tasks = state.tasks.filter { it.id in setOf(6L, 7L) }, completions = state.completions.filter { it.taskId in setOf(6L, 7L) }))
    }

    /** Sunday's watering, on Sunday's page two days early: it can be ticked off, the vitamins' later days can't. */
    @Test
    fun listSunday() = capture { List(day = friday.plusDays(2)) }

    @Test
    fun listDeleted() = capture {
        val snackbar = remember { SnackbarHostState() }
        LaunchedEffect(Unit) { snackbar.showSnackbar("“Book a dentist appointment” deleted", actionLabel = "Undo", duration = SnackbarDuration.Indefinite) }
        TaskListScreen(state = state, now = now, actions = TaskListActions(), snackbar = snackbar)
    }

    @Test
    fun newTask() = capture { List(initiallyAdding = true) }

    @Test
    @Config(qualifiers = "+notnight")
    fun listLight() = capture(RangeAppearance(theme = ThemeMode.Light, dynamicColor = false)) { List(initiallyShowingDone = true) }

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
    private fun History(initialDay: LocalDate = friday) =
        TaskHistoryScreen(vitaminsSince, vitaminsHistory, friday, onBack = {}, onOpenDay = {}, initialDay = initialDay)

    @Test
    fun history() = capture { History() }

    @Test
    fun historyLastMonth() = capture { History(initialDay = friday.minusMonths(1)) }

    @Test
    @Config(qualifiers = "+notnight")
    fun historyLight() = capture(RangeAppearance(theme = ThemeMode.Light, dynamicColor = false)) { History(initialDay = friday.minusMonths(1)) }

    @Test
    @Config(qualifiers = "sv-rSE-$PHONE")
    fun historySwedish() = capture { History() }

    // Watered every Sunday since August but one, and this week's done two days early.
    private val firstSunday = friday.plusDays(2).minusWeeks(9)
    private val plantsSince = Task(id = 4, title = "Water the plants", createdAt = firstSunday.atTime(7, 0).atZone(ZoneId.systemDefault()).toInstant())
        .withSchedule(Schedule(firstSunday, emptyList(), Repeat(unit = RepeatUnit.Week, anchor = firstSunday)), firstSunday.atTime(7, 0))
        .copy(dueDate = friday.plusDays(9), occurrence = 11, lastDoneAt = nowInstant, lastDoneDay = friday.plusDays(2))
    private val plantsHistory = (0L..9L).filter { it != 4L }.map { week ->
        Completion(taskId = 4, day = firstSunday.plusWeeks(week), at = firstSunday.plusWeeks(week).atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant())
    }

    @Test
    fun historyWeekly() = capture { TaskHistoryScreen(plantsSince, plantsHistory, friday, onBack = {}, onOpenDay = {}) }

    /** A weekly task done for this week already. */
    @Test
    fun detailDone() = capture { TaskDetailScreen(plantsSince, now, TaskDetailActions(), history = plantsHistory) }

    @Test
    @Config(qualifiers = "sv-rSE-$PHONE")
    fun detailSwedish() = capture { TaskDetailScreen(vitaminsSince, now, TaskDetailActions(), history = vitaminsHistory) }

    @Test
    fun historySkipped() = capture {
        val week = (8L..12L).map(friday::minusDays).toSet()
        TaskHistoryScreen(vitaminsSince.copy(repeat = vitaminsSince.repeat!!.copy(skipped = week)), vitaminsHistory.filter { it.day !in week }, friday, onBack = {}, onOpenDay = {})
    }

    // Every three days or so, whenever it was done, and a day overdue.
    private val filter = task(27, "Clean the coffee machine", schedule = afterDone)
    private val filterHistory = listOf(4L, 8, 11, 15, 18, 21, 26).map {
        Completion(taskId = 27, day = friday.minusDays(it), at = friday.minusDays(it).atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant())
    }

    @Test
    fun detailAfterDone() = capture { TaskDetailScreen(filter, now, TaskDetailActions(), history = filterHistory) }

    @Test
    fun historyAfterDone() = capture { TaskHistoryScreen(filter, filterHistory, friday, onBack = {}, onOpenDay = {}) }

    @Test
    @Config(qualifiers = "sv-rSE-$PHONE")
    fun historyAfterDoneSwedish() = capture { TaskHistoryScreen(filter, filterHistory, friday, onBack = {}, onOpenDay = {}) }

    /** The menu, where a repeat's day can be skipped. */
    @Test
    fun detailMenu() {
        compose.setContent {
            RangeTheme(accent = RangeAccents.Tasks, appearance = RangeAppearance(dynamicColor = false)) { TaskDetailScreen(vitaminsSince, now, TaskDetailActions(), history = vitaminsHistory) }
        }
        compose.onNodeWithContentDescription("More").performClick()
        compose.waitForIdle()
        captureScreenRoboImage()
    }

    @Test
    fun detailEarly() = capture { TaskDetailScreen(plants, now, TaskDetailActions()) }

    @Test
    fun detailAnytime() = capture { TaskDetailScreen(state.tasks.first { it.id == 5L }, now, TaskDetailActions()) }

    @Test
    fun settings() = capture { Settings() }

    @Test
    fun settingsPickingTime() = capture { Settings(initiallyPickingTime = true) }

    @Test
    fun settingsPickingSnooze() {
        compose.setContent { RangeTheme(accent = RangeAccents.Tasks, appearance = RangeAppearance(dynamicColor = false)) { Settings() } }
        compose.onNodeWithText("Snooze").performClick()
        compose.waitForIdle()
        captureScreenRoboImage()
    }

    @Test
    @Config(qualifiers = "sv-rSE-$PHONE")
    fun settingsSwedish() = capture { Settings() }

    @Composable
    private fun Settings(initiallyPickingTime: Boolean = false) = TasksSettingsScreen(
        appearance = RangeAppearance(),
        onAppearanceChange = {},
        allDayReminder = LocalTime.of(8, 30),
        onAllDayReminderChange = {},
        snooze = Duration.ofHours(1),
        onSnoozeChange = {},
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
