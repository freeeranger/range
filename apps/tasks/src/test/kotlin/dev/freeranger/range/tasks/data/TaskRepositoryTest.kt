package dev.freeranger.range.tasks.data

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

/** Runs the real Room database in memory, with reminders recorded instead of scheduled. */
@RunWith(RobolectricTestRunner::class)
class TaskRepositoryTest {
    private val database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), TasksDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .build()
    private val reminders = RecordingReminders()
    private val friday = LocalDate.of(2026, 10, 23)
    private var now: LocalDateTime = friday.atTime(7, 0)
    private val repository = TaskRepository(database.tasks(), reminders) { Clock.fixed(now.toInstant(ZoneOffset.UTC), ZoneOffset.UTC) }

    @After
    fun close() = database.close()

    private val vitamins = Schedule(friday, listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)), Repeat(anchor = friday))

    @Test
    fun `ticking, unticking, undoing and reopening a repeating task never makes a second row`() = runTest {
        val id = repository.add("Take vitamins", schedule = vitamins)

        now = friday.atTime(8, 5)
        val before = repository.check(id)!!
        repository.restore(before)
        repository.check(id)
        repository.uncheck(id)
        repository.check(id)
        now = friday.atTime(20, 5)
        repository.check(id)
        assertEquals(friday.plusDays(1), repository.get(id)!!.dueDate)

        repository.reopen(id)
        assertEquals(1, repository.get(id)!!.doneCount)
        repository.check(id)

        val tasks = repository.tasks.first()
        assertEquals(1, tasks.size)
        assertEquals(friday.plusDays(1), tasks.single().dueDate)
    }

    @Test
    fun `undo puts the task back exactly as it was`() = runTest {
        val id = repository.add("Pay rent", schedule = Schedule(friday))
        val before = repository.check(id)!!
        assertNotNull(repository.get(id)!!.completedAt)
        repository.restore(before)
        assertEquals(before, repository.get(id))
    }

    @Test
    fun `tomorrow's occurrence can't be ticked off today`() = runTest {
        val id = repository.add("Take vitamins", schedule = vitamins)
        now = friday.atTime(21, 0)
        repository.check(id)
        repository.check(id)
        val tomorrow = repository.get(id)!!
        assertEquals(friday.plusDays(1), tomorrow.dueDate)

        repository.check(id)
        assertEquals(tomorrow, repository.get(id))
    }

    @Test
    fun `the notification's Mark done ticks once, and ignores stale days`() = runTest {
        val id = repository.add("Take vitamins", schedule = vitamins)
        now = friday.atTime(8, 0)
        repository.completeFromReminder(id, friday)
        assertEquals(1, repository.get(id)!!.doneCount)

        repository.completeFromReminder(id, friday.minusDays(1))
        assertEquals(1, repository.get(id)!!.doneCount)
    }

    @Test
    fun `completing a one-off task completes it`() = runTest {
        val id = repository.add("Pay rent", schedule = Schedule(friday))
        repository.check(id)
        assertNotNull(repository.get(id)!!.completedAt)
        assertEquals(1, repository.tasks.first().size)
    }

    @Test
    fun `finished days are logged, and undo and reopen take them back out`() = runTest {
        val id = repository.add("Take vitamins", schedule = vitamins)
        now = friday.atTime(8, 5)
        repository.check(id)
        assertEquals(emptyList<LocalDate>(), days())

        now = friday.atTime(20, 5)
        val before = repository.check(id)!!
        assertEquals(listOf(friday), days())
        repository.restore(before)
        assertEquals(emptyList<LocalDate>(), days())

        repository.check(id)
        repository.reopen(id)
        assertEquals(emptyList<LocalDate>(), days())

        repository.check(id)
        now = friday.plusDays(1).atTime(20, 5)
        repository.check(id)
        repository.check(id)
        assertEquals(listOf(friday, friday.plusDays(1)), days())

        // Rescheduling starts the task over but doesn't rewrite what was done.
        repository.setSchedule(id, null)
        assertEquals(listOf(friday, friday.plusDays(1)), days())
    }

    @Test
    fun `a repeat started in the past can have its gone days ticked off`() = runTest {
        now = friday.atTime(12, 0)
        val monday = friday.minusDays(4)
        val id = repository.add("Stretch", schedule = Schedule(monday, emptyList(), Repeat(anchor = monday)))
        assertEquals(friday, repository.get(id)!!.dueDate)
        assertNotNull(repository.backfill(id, monday))
        assertNotNull(repository.backfill(id, monday.plusDays(2)))
        repository.check(id)
        assertEquals(listOf(monday, monday.plusDays(2), friday), repository.completions.first().map { it.day }.sorted())
    }

    @Test
    fun `an end already behind a repeat ends it, keeping its history`() = runTest {
        val id = repository.add("Stretch", schedule = Schedule(friday, emptyList(), Repeat(anchor = friday)))
        repeat(3) { day ->
            now = friday.plusDays(day.toLong()).atTime(9, 0)
            repository.check(id)
        }
        now = friday.plusDays(3).atTime(9, 0)
        repository.setSchedule(id, Schedule(friday, emptyList(), Repeat(end = RepeatEnd.After(2), anchor = friday)))

        val task = repository.get(id)!!
        assertNotNull(task.completedAt)
        assertEquals(friday, task.repeat!!.anchor)
        assertEquals(3, repository.completions.first().size)
    }

    @Test
    fun `ticking off yesterday's repeat late logs it under yesterday`() = runTest {
        val id = repository.add("Water the plants", schedule = weekly)
        now = friday.plusDays(1).atTime(9, 0)
        repository.check(id)
        assertEquals(listOf(friday), repository.completions.first().map { it.day })
        assertEquals(friday.plusWeeks(1), repository.get(id)!!.dueDate)
    }

    private val weekly = Schedule(friday, emptyList(), Repeat(unit = RepeatUnit.Week, anchor = friday))
    private val stretch = Schedule(friday, listOf(LocalTime.of(8, 0)), Repeat(anchor = friday))

    private suspend fun days() = repository.completions.first().map { it.day }.sorted()

    @Test
    fun `a missed day is never logged as done, and doesn't hold up today's`() = runTest {
        val id = repository.add("Stretch", schedule = stretch)
        val monday = friday.plusDays(3)
        now = monday.atTime(9, 0)
        // Ticked before the app got round to moving it on.
        val before = repository.check(id)!!
        assertEquals(monday, before.dueDate)
        assertEquals(listOf(monday), days())
        assertEquals(monday.plusDays(1), repository.get(id)!!.dueDate)
    }

    @Test
    fun `done a day early it counts for its own day, and can be taken back`() = runTest {
        val id = repository.add("Water the plants", schedule = weekly)
        now = friday.minusDays(1).atTime(18, 0)
        repository.check(id)
        repository.check(id)
        assertEquals(listOf(friday), days())
        assertEquals(friday.plusWeeks(1), repository.get(id)!!.dueDate)

        repository.untick(id, friday)
        assertEquals(emptyList<LocalDate>(), days())
        assertEquals(friday, repository.get(id)!!.dueDate)
    }

    @Test
    fun `a wrong tick on a gone day can be taken back, leaving the task where it is`() = runTest {
        val id = repository.add("Stretch", schedule = stretch)
        val saturday = friday.plusDays(1)
        val sunday = friday.plusDays(2)
        now = friday.atTime(9, 0)
        repository.check(id)
        now = saturday.atTime(9, 0)
        repository.check(id)
        now = sunday.atTime(7, 0)

        repository.untick(id, friday)
        assertEquals(listOf(saturday), days())
        repository.untick(id, saturday)
        assertEquals(emptyList<LocalDate>(), days())
        assertEquals(sunday, repository.get(id)!!.dueDate)
        // Ticking today's off again still works, and is for today.
        repository.check(id)
        assertEquals(listOf(sunday), days())
        // Nothing to take back on a day that wasn't done.
        repository.untick(id, friday)
        assertEquals(listOf(sunday), days())
    }

    @Test
    fun `taking back a tick of a gone day done several times leaves the others`() = runTest {
        val id = repository.add("Take vitamins", schedule = vitamins)
        now = friday.atTime(20, 5)
        repository.check(id)
        repository.check(id)
        now = friday.plusDays(1).atTime(7, 0)
        repository.untick(id, friday)
        val row = repository.completions.first().single()
        assertEquals(1, row.ticks)
        assertFalse(row.isFinished)
        assertEquals(friday.plusDays(1), repository.get(id)!!.dueDate)
    }

    @Test
    fun `a finished one-off taken back from a gone day is open again`() = runTest {
        val id = repository.add("Pay rent", schedule = Schedule(friday))
        repository.check(id)
        now = friday.plusDays(2).atTime(9, 0)
        repository.untick(id, friday)
        assertEquals(null, repository.get(id)!!.completedAt)
        assertEquals(emptyList<LocalDate>(), days())
    }

    @Test
    fun `yesterday's notification ticked after midnight counts for yesterday`() = runTest {
        val id = repository.add("Stretch", schedule = stretch)
        now = friday.plusDays(1).atTime(0, 30)
        repository.completeFromReminder(id, friday)
        assertEquals(listOf(friday), days())
        assertEquals(friday.plusDays(1), repository.get(id)!!.dueDate)
        assertEquals(null, repository.get(id)!!.completedAt)
    }

    @Test
    fun `ticks in quick succession can all be undone, latest first`() = runTest {
        val undo = UndoStack(repository)
        val ids = listOf("Pay rent", "Buy oat milk", "Call the bank").map { repository.add(it) }
        ids.forEach { id ->
            val before = repository.check(id)!!
            undo.push(Undoable.Tick(before, repository.get(id)!!))
        }
        undo.push(Undoable.Delete(repository.delete(ids[0])!!))
        assertEquals(2, repository.tasks.first().size)

        repeat(4) { undo.undo(undo.latest.first()!!) }
        assertEquals(null, undo.latest.first())
        assertEquals(ids, repository.tasks.first().filter { it.completedAt == null }.map { it.id }.sorted())
        assertEquals(emptyList<LocalDate>(), days())
    }

    @Test
    fun `a gone day can be ticked off from its page, and undone`() = runTest {
        val id = repository.add("Take vitamins", schedule = vitamins)
        now = friday.plusDays(2).atTime(21, 0)
        repository.leaveGoneDays()
        assertEquals(friday.plusDays(2), repository.get(id)!!.dueDate)
        assertNotNull(repository.backfill(id, friday))

        val saturday = repository.backfill(id, friday.plusDays(1))!!
        assertEquals(listOf(friday, friday.plusDays(1)), repository.completions.first().map { it.day }.sorted())
        // Not twice, not a day it doesn't fall on, and not the day it's on now: that's an ordinary tick.
        assertEquals(null, repository.backfill(id, friday.plusDays(1)))
        assertEquals(null, repository.backfill(id, friday.minusDays(1)))
        assertEquals(null, repository.backfill(id, friday.plusDays(2)))
        assertEquals(friday.plusDays(2), repository.get(id)!!.dueDate)

        repository.unbackfill(saturday)
        assertEquals(listOf(friday), repository.completions.first().map { it.day })
    }

    @Test
    fun `a late tick logged under the wrong day by an older version is moved, not doubled`() = runTest {
        val id = repository.add("Take vitamins", schedule = vitamins)
        val saturday = friday.plusDays(1)
        now = friday.atTime(20, 5)
        repository.check(id)
        repository.check(id)
        now = saturday.atTime(9, 0)
        // As the older version logged it: under the day the late tick was made.
        val row = repository.completions.first().single()
        database.tasks().moveCompletion(row.id, saturday)

        val moved = repository.backfill(id, friday)!!
        assertEquals(listOf(friday), repository.completions.first().map { it.day })
        repository.unbackfill(moved)
        assertEquals(listOf(saturday), repository.completions.first().map { it.day })
    }

    @Test
    fun `a one-off task ticked off from its gone day's page is logged under that day`() = runTest {
        val id = repository.add("Pay rent", schedule = Schedule(friday))
        now = friday.plusDays(3).atTime(9, 0)
        repository.check(id, on = friday)
        assertEquals(listOf(friday), repository.completions.first().map { it.day })
        val other = repository.add("Call bank", schedule = Schedule(friday))
        repository.check(other)
        assertEquals(friday.plusDays(3), repository.completions.first().single { it.taskId == other }.day)
    }

    @Test
    fun `deleting a task deletes its history`() = runTest {
        val id = repository.add("Pay rent", schedule = Schedule(friday))
        val other = repository.add("Buy oat milk")
        repository.check(id)
        repository.check(other)
        repository.delete(id)
        assertEquals(listOf(other), repository.completions.first().map { it.taskId })
    }

    @Test
    fun `a blank title edit keeps the old title`() = runTest {
        val id = repository.add("Pay rent")
        repository.editText(id, "   ", "before Friday")
        val task = repository.get(id)!!
        assertEquals("Pay rent", task.title)
        assertEquals("before Friday", task.details)
    }

    @Test
    fun `schedules survive the trip through the database`() = runTest {
        val repeat = Repeat(every = 2, unit = RepeatUnit.Week, weekdays = setOf(1, 5), end = RepeatEnd.After(4), anchor = friday)
        val id = repository.add("Run", schedule = Schedule(friday, listOf(LocalTime.of(18, 30), LocalTime.of(7, 15)), repeat))
        val task = repository.get(id)!!
        assertEquals(listOf(LocalTime.of(7, 15), LocalTime.of(18, 30)), task.times)
        assertEquals(repeat, task.repeat)
    }

    @Test
    fun `undoing a delete brings the task back with its history and reminder`() = runTest {
        val id = repository.add("Take vitamins", schedule = vitamins)
        now = friday.atTime(20, 5)
        repository.check(id)
        repository.check(id)
        val task = repository.get(id)!!
        val history = repository.completions.first()

        val deleted = repository.delete(id)!!
        assertEquals(emptyList<Task>(), repository.tasks.first())
        assertEquals(id, reminders.cancelled.last())

        repository.restore(deleted)
        assertEquals(task, repository.get(id))
        assertEquals(history, repository.completions.first())
        assertEquals(task, reminders.synced.last())
    }

    @Test
    fun `a backup restores everything exactly, and anything else is turned away untouched`() = runTest {
        val rent = repository.add("Pay rent", "before Friday", Schedule(friday))
        val vitaminsId = repository.add("Take vitamins", schedule = Schedule(friday, vitamins.times, vitamins.repeat!!.copy(end = RepeatEnd.After(10))))
        repository.add("Buy oat milk")
        now = friday.atTime(8, 5)
        repository.check(rent)
        repository.check(vitaminsId)
        // Friday goes by one of two done.
        now = friday.plusDays(1).atTime(9, 0)
        repository.leaveGoneDays()
        val tasks = repository.tasks.first().sortedBy { it.id }
        val completions = repository.completions.first()
        val backup = repository.exportBackup()

        repository.delete(rent)
        repository.add("Something new")
        assertFalse(repository.importBackup("""{"format":2,"exercises":[],"workouts":[],"entries":[],"sets":[]}"""))
        assertFalse(repository.importBackup("not json"))
        assertEquals(3, repository.tasks.first().size)

        reminders.cancelled.clear()
        assertTrue(repository.importBackup(backup))
        assertEquals(tasks, repository.tasks.first().sortedBy { it.id })
        assertEquals(completions, repository.completions.first())
        // The task only in the replaced data has its reminder cleared.
        assertTrue(4L in reminders.cancelled)
    }

    @Test
    fun `a backup from before part-done days reads every day as finished`() {
        val task = """{"id":1,"title":"Take vitamins","details":"","dueDate":"2026-10-24","times":["08:00","20:00"],"doneCount":0,""" +
            """"repeat":null,"occurrence":1,"completedAt":null,"lastDoneAt":null,"lastDoneDay":null,"createdAt":0}"""
        val text = """{"format":1,"tasks":[$task],"completions":[{"id":1,"taskId":1,"day":"2026-10-23","at":0}]}"""
        val row = Backup.decode(text)!!.completions.single()
        assertEquals(2, row.steps)
        assertTrue(row.isFinished)
    }

    @Test
    fun `a backup from before shared ticks and quiet tasks reads each time as a tick and reminds`() {
        val task = """{"id":1,"title":"Take vitamins","details":"","dueDate":"2026-10-24","times":["08:00","20:00"],"doneCount":0,""" +
            """"repeat":null,"occurrence":1,"completedAt":null,"lastDoneAt":null,"lastDoneDay":null,"createdAt":0}"""
        val read = Backup.decode("""{"format":2,"tasks":[$task],"completions":[]}""")!!.tasks.single()
        assertEquals(2, read.steps)
        assertTrue(read.remind)

        val quiet = read.copy(tickOnce = true, remind = false)
        assertEquals(quiet, Backup.decode(Backup(listOf(quiet), emptyList()).encode())!!.tasks.single())
    }

    @Test
    fun `a day that goes by part done is logged as such, and the next tick is the new day's`() = runTest {
        val id = repository.add("Take vitamins", schedule = vitamins)
        now = friday.atTime(8, 5)
        repository.check(id)

        val saturday = friday.plusDays(1)
        now = saturday.atTime(8, 5)
        val before = repository.check(id)!!
        assertEquals(saturday, before.dueDate)
        assertEquals(0, before.doneCount)
        assertEquals(1, repository.get(id)!!.doneCount)
        val logged = repository.completions.first().single()
        assertEquals(Triple(friday, 1, 2), Triple(logged.day, logged.ticks, logged.steps))
        assertFalse(logged.isFinished)

        // Undo takes back Saturday's tick and leaves Friday's record alone.
        repository.restore(before)
        assertEquals(before, repository.get(id))
        assertEquals(listOf(logged), repository.completions.first())
    }

    @Test
    fun `part-done days are left at launch, and can be finished later from their page`() = runTest {
        val id = repository.add("Take vitamins", schedule = vitamins)
        now = friday.atTime(8, 5)
        repository.check(id)

        val sunday = friday.plusDays(2)
        now = sunday.atTime(7, 0)
        repository.catchUpReminders()
        assertEquals(sunday, repository.get(id)!!.dueDate)
        assertEquals(0, repository.get(id)!!.doneCount)
        assertEquals(sunday, reminders.reminded.last().dueDate)
        // Saturday went by untouched: missed, and not logged.
        assertEquals(listOf(friday), repository.completions.first().map { it.day })

        val finished = repository.backfill(id, friday)!!
        assertTrue(repository.completions.first().single().isFinished)
        assertEquals(null, repository.backfill(id, friday))
        repository.unbackfill(finished)
        assertEquals(1, repository.completions.first().single().ticks)
        assertNotNull(repository.backfill(id, friday.plusDays(1)))
        assertEquals(listOf(friday, friday.plusDays(1)), repository.completions.first().map { it.day }.sorted())
    }

    @Test
    fun `a reminder's Mark done on a repeat's next day counts for that day`() = runTest {
        val id = repository.add("Take vitamins", schedule = vitamins)
        now = friday.atTime(8, 5)
        repository.check(id)

        val saturday = friday.plusDays(1)
        now = saturday.atTime(8, 5)
        repository.completeFromReminder(id, saturday)
        assertEquals(saturday, repository.get(id)!!.dueDate)
        assertEquals(1, repository.get(id)!!.doneCount)
    }

    @Test
    fun `a day skipped, put back or undone leaves no trace in the history`() = runTest {
        val id = repository.add("Take vitamins", schedule = vitamins)
        now = friday.atTime(8, 5)
        val before = repository.skip(id, friday)!!
        assertEquals(friday.plusDays(1), repository.get(id)!!.dueDate)
        assertEquals(friday.plusDays(1), reminders.synced.last().dueDate)
        assertEquals(id, reminders.cancelled.last())

        repository.restore(before)
        assertEquals(before, repository.get(id))
        repository.skip(id, friday)
        repository.unskip(id, friday)
        assertEquals(before, repository.get(id))
        assertEquals(friday, reminders.synced.last().dueDate)
        assertEquals(emptyList<LocalDate>(), days())
    }

    @Test
    fun `a missed day can be skipped, one with anything ticked off can't`() = runTest {
        val id = repository.add("Take vitamins", schedule = vitamins)
        now = friday.atTime(8, 5)
        repository.check(id)
        val sunday = friday.plusDays(2)
        now = sunday.atTime(7, 0)
        repository.leaveGoneDays()

        // Friday went by with one of two.
        assertEquals(null, repository.skip(id, friday))
        assertNotNull(repository.skip(id, friday.plusDays(1)))
        val task = repository.get(id)!!
        assertEquals(sunday, task.dueDate)
        assertEquals(setOf(friday.plusDays(1)), task.repeat!!.skipped)
        assertEquals(id to friday.plusDays(1), reminders.settled.last())
        // It's no longer one of its days, so it can't be ticked off either until it's put back.
        assertEquals(null, repository.backfill(id, friday.plusDays(1)))
        repository.unskip(id, friday.plusDays(1))
        assertNotNull(repository.backfill(id, friday.plusDays(1)))
    }

    @Test
    fun `one counted from when it's done is logged under the day it was done`() = runTest {
        val id = repository.add("Clean the filter", schedule = Schedule(friday, repeat = Repeat(3, afterDone = true, anchor = friday)))
        val monday = friday.plusDays(3)
        now = monday.atTime(18, 0)
        repository.leaveGoneDays()
        assertEquals(friday, repository.get(id)!!.dueDate)
        val before = repository.check(id)!!
        assertEquals(listOf(monday), days())
        assertEquals(monday.plusDays(3), repository.get(id)!!.dueDate)

        repository.restore(before)
        assertEquals(emptyList<LocalDate>(), days())
        // From yesterday's page, where it was still waiting.
        repository.check(id, on = friday)
        assertEquals(listOf(friday), days())
        assertEquals(monday, repository.get(id)!!.dueDate)
    }

    @Test
    fun `snoozing passes on which reminder it was, and midnight leaves it be`() = runTest {
        val id = repository.add("Take vitamins", schedule = vitamins)
        now = friday.atTime(23, 30)
        repository.snooze(id, friday, LocalTime.of(20, 0))
        assertEquals(Triple(id, friday, LocalTime.of(20, 0)), reminders.snoozed.single())
        reminders.cancelled.clear()
        now = friday.plusDays(1).atTime(0, 1)
        repository.leaveGoneDays()
        assertEquals(emptyList<Long>(), reminders.cancelled)
        assertEquals(id, reminders.dismissed.last())
    }

    @Test
    fun `a backup keeps the newer kinds of repeats and what was skipped`() {
        val repeats = listOf(
            Repeat(unit = RepeatUnit.Month, weekdays = setOf(1), weekOfMonth = Repeat.LAST_WEEK, anchor = friday),
            Repeat(3, afterDone = true, anchor = friday),
            Repeat(skipped = setOf(friday, friday.plusDays(4)), anchor = friday),
        )
        val tasks = repeats.mapIndexed { index, repeat -> Task(id = index + 1L, title = "t", dueDate = friday, repeat = repeat, createdAt = Instant.EPOCH) }
        assertEquals(tasks, Backup.decode(Backup(tasks, emptyList()).encode())!!.tasks)
    }

    private class RecordingReminders : Reminders {
        val snoozed = mutableListOf<Triple<Long, LocalDate, LocalTime?>>()
        val dismissed = mutableListOf<Long>()
        val settled = mutableListOf<Pair<Long, LocalDate>>()
        override suspend fun snooze(task: Task, day: LocalDate, time: LocalTime?) {
            snoozed += Triple(task.id, day, time)
        }
        override fun dismiss(taskId: Long) {
            dismissed += taskId
        }
        override fun settle(taskId: Long, day: LocalDate) {
            settled += taskId to day
        }
        val synced = mutableListOf<Task>()
        val reminded = mutableListOf<Task>()
        val cancelled = mutableListOf<Long>()
        override suspend fun remind(task: Task) {
            reminded += task
        }
        override suspend fun sync(task: Task) {
            synced += task
        }
        override fun cancel(taskId: Long) {
            cancelled += taskId
        }
    }
}
