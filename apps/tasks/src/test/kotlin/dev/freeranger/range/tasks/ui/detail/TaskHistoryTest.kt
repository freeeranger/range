package dev.freeranger.range.tasks.ui.detail

import dev.freeranger.range.tasks.data.Completion
import dev.freeranger.range.tasks.data.Repeat
import dev.freeranger.range.tasks.data.RepeatUnit
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.data.withSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

class TaskHistoryTest {
    private val friday = LocalDate.of(2026, 10, 23)
    private val start = friday.minusDays(10)
    private val zone = ZoneOffset.UTC

    private fun instant(day: LocalDate, hour: Int = 7) = day.atTime(hour, 0).toInstant(zone)

    /** Twice a day since the 13th, on today with its morning tick done. */
    private val vitamins = Task(id = 1, title = "Take vitamins", createdAt = instant(start))
        .withSchedule(Schedule(start, listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)), Repeat(anchor = start)), start.atTime(7, 0))
        .copy(dueDate = friday, doneCount = 1, occurrence = 11)

    // Every day from the 13th to yesterday finished, but the 17th went by one of two and the 19th untouched.
    private val history = generateSequence(start) { it.plusDays(1) }
        .takeWhile { it < friday }
        .filter { it != friday.minusDays(4) }
        .map { Completion(taskId = 1, day = it, at = instant(it, 20), steps = 2, ticks = if (it == friday.minusDays(6)) 1 else 2) }
        .toList()

    @Test
    fun `each day shows as done, part done, missed or still to come`() {
        val record = TaskHistory(vitamins, history, friday, zone)
        assertEquals(DayMark.Done(2), record.mark(friday.minusDays(1)))
        assertEquals(DayMark.Part(1, 2), record.mark(friday.minusDays(6)))
        assertEquals(DayMark.Missed, record.mark(friday.minusDays(4)))
        assertEquals(DayMark.Part(1, 2), record.mark(friday))
        assertEquals(DayMark.Due, record.mark(friday.plusDays(1)))
        assertNull(record.mark(start.minusDays(1)))
        assertEquals(start, record.first)
    }

    @Test
    fun `part-done and missed days end a streak, and today only adds once it's finished`() {
        val record = TaskHistory(vitamins, history, friday, zone)
        // The 20th to the 22nd; the best ran from the 13th to the 16th.
        assertEquals(3, record.streak)
        assertEquals(4, record.best)

        val finishedToday = history + Completion(taskId = 1, day = friday, at = instant(friday, 20), steps = 2)
        assertEquals(4, TaskHistory(vitamins.copy(dueDate = friday.plusDays(1), doneCount = 0), finishedToday, friday, zone).streak)
    }

    @Test
    fun `a period adds up its gone days, not today's still under way`() {
        val record = TaskHistory(vitamins, history, friday, zone)
        val october = record.totals(friday.withDayOfMonth(1), friday.withDayOfMonth(31))
        assertEquals(PeriodTotals(done = 8, days = 10, partDone = 1, missed = 1), october)
        assertEquals(80, october.percent)
        // The week of the 18th: the 19th missed, the rest done, today still going.
        assertEquals(PeriodTotals(done = 4, days = 5, partDone = 0, missed = 1), record.totals(friday.minusDays(5), friday.plusDays(1)))
        val september = record.totals(friday.minusMonths(1).withDayOfMonth(1), friday.withDayOfMonth(1).minusDays(1))
        assertEquals(PeriodTotals(0, 0, 0, 0), september)
        assertNull(september.percent)
    }

    @Test
    fun `today counts toward a period once it's finished`() {
        val finishedToday = history + Completion(taskId = 1, day = friday, at = instant(friday, 20), steps = 2)
        val record = TaskHistory(vitamins.copy(dueDate = friday.plusDays(1), doneCount = 0), finishedToday, friday, zone)
        assertEquals(PeriodTotals(done = 9, days = 11, partDone = 1, missed = 1), record.totals(friday.withDayOfMonth(1), friday.withDayOfMonth(31)))
    }

    @Test
    fun `days a weekly task doesn't fall on are blank, and a brand new task has no record yet`() {
        val gym = Task(id = 2, title = "Gym", createdAt = instant(friday))
            .withSchedule(Schedule(friday, emptyList(), Repeat(unit = RepeatUnit.Week, weekdays = setOf(1, 5), anchor = friday)), friday.atTime(7, 0))
        val record = TaskHistory(gym, emptyList(), friday, zone)
        assertFalse(record.hasRecord)
        assertEquals(DayMark.Due, record.mark(friday))
        assertNull(record.mark(friday.plusDays(1)))
        assertEquals(DayMark.Due, record.mark(friday.plusDays(3)))

        assertTrue(TaskHistory(gym, emptyList(), friday.plusDays(4), zone).hasRecord)
    }

    @Test
    fun `a streak counts in what the task repeats by`() {
        assertEquals(StreakUnit.Day, Repeat(anchor = friday).streakUnit)
        assertEquals(StreakUnit.Week, Repeat(unit = RepeatUnit.Week, anchor = friday).streakUnit)
        assertEquals(StreakUnit.Week, Repeat(unit = RepeatUnit.Week, weekdays = setOf(5), anchor = friday).streakUnit)
        assertEquals(StreakUnit.Time, Repeat(unit = RepeatUnit.Week, weekdays = setOf(1, 5), anchor = friday).streakUnit)
        assertEquals(StreakUnit.Time, Repeat(every = 2, unit = RepeatUnit.Week, anchor = friday).streakUnit)
        assertEquals(StreakUnit.Month, Repeat(unit = RepeatUnit.Month, anchor = friday).streakUnit)
    }

    @Test
    fun `a day done early adds to the streak at once`() {
        val since = friday.minusWeeks(2)
        val plants = Task(id = 3, title = "Water the plants", createdAt = instant(since))
            .withSchedule(Schedule(since, emptyList(), Repeat(unit = RepeatUnit.Week, anchor = since)), since.atTime(7, 0))
            .copy(dueDate = friday.plusWeeks(1), occurrence = 4)
        val done = listOf(since, since.plusWeeks(1), friday).map { Completion(taskId = 3, day = it, at = instant(it)) }
        // Friday's, done on Thursday.
        val record = TaskHistory(plants, done, friday.minusDays(1), zone)
        assertEquals(3, record.streak)
        assertEquals(3, record.totals(since.withDayOfMonth(1), friday.withDayOfMonth(31)).done)
        assertEquals(List(3) { DayMark.Done(1) }, record.recent(7))
    }

    @Test
    fun `recent days are the task's own, however far apart`() {
        val record = TaskHistory(vitamins, history, friday, zone)
        // The 17th part done, the 18th done, the 19th missed, then done up to today's first tick.
        assertEquals(
            listOf(DayMark.Part(1, 2), DayMark.Done(2), DayMark.Missed, DayMark.Done(2), DayMark.Done(2), DayMark.Done(2), DayMark.Part(1, 2)),
            record.recent(7),
        )
    }

    @Test
    fun `a skipped day counts neither way, and a streak carries on past it`() {
        val skipped = vitamins.copy(repeat = vitamins.repeat!!.copy(skipped = setOf(friday.minusDays(4))))
        val record = TaskHistory(skipped, history, friday, zone)
        assertEquals(DayMark.Skipped, record.mark(friday.minusDays(4)))
        // The 18th, then the 20th to the 22nd.
        assertEquals(4, record.streak)
        assertEquals(PeriodTotals(done = 8, days = 9, partDone = 1, missed = 0, skipped = 1), record.totals(friday.withDayOfMonth(1), friday.withDayOfMonth(31)))
        assertFalse(DayMark.Skipped in record.recent(10))
    }

    @Test
    fun `one counted from when it's done has times and how far apart, and never misses`() {
        val filter = Task(id = 4, title = "Clean the filter", createdAt = instant(start))
            .withSchedule(Schedule(friday.minusDays(2), emptyList(), Repeat(3, afterDone = true, anchor = friday.minusDays(2))), start.atTime(7, 0))
        val done = listOf(10L, 7, 5).map { Completion(taskId = 4, day = friday.minusDays(it), at = instant(friday.minusDays(it))) }
        val record = TaskHistory(filter, done, friday, zone)
        assertEquals(3, record.times)
        // Three days, then two.
        assertEquals(3, record.apart)
        assertEquals(friday.minusDays(5), record.lastDone)
        assertEquals(DayMark.Due, record.mark(friday.minusDays(2)))
        assertEquals(0, record.totals(start, friday).missed)
        assertNull(TaskHistory(filter, done.take(1), friday, zone).apart)
    }
}
