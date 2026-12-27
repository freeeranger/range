package dev.freeranger.range.tasks.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import dev.freeranger.range.tasks.TasksApplication
import dev.freeranger.range.tasks.data.Repeat
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.data.withSchedule
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Reminders reach the phone once each, whether the alarm goes off or the phone was off when it should have. */
@RunWith(RobolectricTestRunner::class)
class AlarmRemindersTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val notifications = shadowOf(context.getSystemService(NotificationManager::class.java))
    private val zone = ZoneId.systemDefault()
    private val friday = LocalDate.of(2026, 10, 23)
    private var now: LocalDateTime = friday.atTime(7, 0)
    private fun reminders() = AlarmReminders(context, allDayAt = { LocalTime.of(9, 0) }, snoozeFor = { Duration.ofHours(1) }) { Clock.fixed(now.atZone(zone).toInstant(), zone) }
    private val reminders = reminders()

    private val stretch = Task(id = 1, title = "Stretch", createdAt = Instant.EPOCH)
        .withSchedule(Schedule(friday, listOf(LocalTime.of(8, 0)), Repeat(anchor = friday)), now)

    @Before
    fun allow() = shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    /** What the app still has running, in the one test that starts it, would otherwise fail the next test. */
    @After
    fun stop() {
        (context as? TasksApplication)?.let { app -> runBlocking { app.container.scope.coroutineContext.job.cancelAndJoin() } }
    }

    private fun nextAlarm(): LocalDateTime? = alarms.scheduledAlarms.singleOrNull()?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it.triggerAtMs), zone) }

    @Test
    fun `an alarm going off shows its reminder and sets the next day's, ticked or not`() = runTest {
        reminders.sync(stretch)
        assertEquals(friday.atTime(8, 0), nextAlarm())
        assertEquals(0, notifications.size())

        now = friday.atTime(8, 0).plusSeconds(1)
        reminders.remind(stretch)
        assertEquals(1, notifications.size())
        assertEquals(friday.plusDays(1).atTime(8, 0), nextAlarm())
    }

    @Test
    fun `a reminder due while the phone was off shows when it's back, once`() = runTest {
        reminders.sync(stretch)
        now = friday.atTime(11, 30)
        reminders.remind(stretch)
        assertEquals(1, notifications.size())

        // Dismissed, it doesn't come back at the next launch.
        reminders.cancel(stretch.id)
        now = friday.atTime(12, 0)
        reminders.remind(stretch)
        assertEquals(0, notifications.size())
    }

    @Test
    fun `changing a task settles what was due before, and a task not seen before stays quiet`() = runTest {
        now = friday.atTime(8, 30)
        reminders.remind(stretch)
        assertEquals(0, notifications.size())

        now = friday.atTime(7, 0)
        reminders.sync(stretch)
        now = friday.atTime(10, 0)
        reminders.sync(stretch.copy(title = "Stretch well"))
        reminders.remind(stretch)
        assertEquals(0, notifications.size())
    }

    /** Friday's 8:00 reminder shown, then snoozed at 8:10. */
    private suspend fun snoozeFriday() {
        reminders.sync(stretch)
        now = friday.atTime(8, 0).plusSeconds(1)
        reminders.remind(stretch)
        now = friday.atTime(8, 10)
        reminders.snooze(stretch, friday, LocalTime.of(8, 0))
    }

    @Test
    fun `a snoozed reminder goes away and comes back once, an hour later`() = runTest {
        snoozeFriday()
        assertEquals(0, notifications.size())
        assertEquals(friday.atTime(9, 10), nextAlarm())

        // Early, as opening the app would be.
        now = friday.atTime(9, 0)
        reminders.remind(stretch)
        assertEquals(0, notifications.size())
        assertEquals(friday.atTime(9, 10), nextAlarm())

        now = friday.atTime(9, 10)
        reminders.remind(stretch)
        assertEquals(1, notifications.size())
        assertEquals(friday.plusDays(1).atTime(8, 0), nextAlarm())

        reminders.dismiss(stretch.id)
        now = friday.atTime(10, 0)
        reminders.remind(stretch)
        assertEquals(0, notifications.size())
    }

    @Test
    fun `a snoozed reminder survives a restart, and midnight`() = runTest {
        snoozeFriday()
        now = friday.atTime(23, 30)
        reminders.snooze(stretch, friday, LocalTime.of(8, 0))
        // The app has moved the task on to Saturday since.
        val moved = stretch.copy(dueDate = friday.plusDays(1), occurrence = 2)
        now = friday.plusDays(1).atTime(0, 31)
        reminders().remind(moved)
        assertEquals(1, notifications.size())
        assertEquals(friday.plusDays(1).atTime(8, 0), nextAlarm())
    }

    @Test
    fun `ticking off, or settling its day, takes a snoozed reminder with it`() = runTest {
        snoozeFriday()
        reminders.settle(stretch.id, friday.minusDays(1))
        assertEquals(friday.atTime(9, 10), nextAlarm())
        reminders.settle(stretch.id, friday)
        now = friday.atTime(9, 10)
        reminders.remind(stretch)
        assertEquals(0, notifications.size())

        snoozeFriday()
        reminders.cancel(stretch.id)
        reminders.sync(stretch.copy(dueDate = friday.plusDays(1), occurrence = 2))
        assertEquals(friday.plusDays(1).atTime(8, 0), nextAlarm())
    }

    @Test
    fun `a reminder can be marked done or snoozed from its notification`() = runTest {
        reminders.sync(stretch)
        now = friday.atTime(8, 0).plusSeconds(1)
        reminders.remind(stretch)
        assertEquals(listOf("Mark done", "Snooze 1 hour"), notifications.allNotifications.single().actions.map { it.title.toString() })
    }

    /** The button's own broadcast, through the app's receiver and database. */
    @Test
    @Config(application = TasksApplication::class)
    fun `tapping Snooze sets the reminder to come back`() {
        val repository = (context as TasksApplication).container.repository
        val today = LocalDate.now()
        val id = runBlocking { repository.add("Stretch", schedule = Schedule(today, remind = false)) }
        assertEquals(null, nextAlarm())
        val before = System.currentTimeMillis()
        context.sendBroadcast(ReminderReceiver.snooze(context, id, ReminderReceiver.Moment(today, LocalTime.of(8, 0))))
        for (attempt in 1..100) {
            shadowOf(Looper.getMainLooper()).idle()
            if (alarms.scheduledAlarms.isNotEmpty()) break
            Thread.sleep(50)
        }
        assertEquals(60.0, (alarms.scheduledAlarms.single().triggerAtMs - before) / 60_000.0, 1.0)
    }
}
