package dev.freeranger.range.tasks.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

class OccurrencesTest {
    // A Friday.
    private val friday = LocalDate.of(2026, 10, 23)
    private val morning = LocalTime.of(8, 0)
    private val evening = LocalTime.of(20, 0)
    private val at = Instant.EPOCH

    private fun task(schedule: Schedule?, now: LocalDateTime) =
        Task(title = "t", createdAt = Instant.EPOCH).withSchedule(schedule, now)

    private fun daily(vararg times: LocalTime, end: RepeatEnd = RepeatEnd.Never) =
        Schedule(friday, times.toList(), Repeat(end = end, anchor = friday))

    @Test
    fun `several times a day stay one task and count ticks`() {
        val first = task(daily(evening, morning), friday.atTime(7, 0))
        assertEquals(listOf(morning, evening), first.times)
        assertEquals(2, first.steps)

        val half = first.check(friday.atTime(12, 0), at)
        assertEquals(friday, half.dueDate)
        assertEquals(1, half.doneCount)

        val whole = half.check(friday.atTime(20, 5), at)
        assertEquals(friday.plusDays(1), whole.dueDate)
        assertEquals(0, whole.doneCount)
        assertEquals(friday, whole.lastDoneDay)
    }

    private fun LocalDateTime.utc(): Instant = toInstant(ZoneOffset.UTC)

    private fun weekly(start: LocalDate, vararg times: LocalTime) = Schedule(start, times.toList(), Repeat(unit = RepeatUnit.Week, anchor = start))

    @Test
    fun `finishing today's doesn't let another tick get ahead on tomorrow's`() {
        val done = task(daily(morning), friday.atTime(7, 0)).check(friday.atTime(8, 5), friday.atTime(8, 5).utc())
        assertEquals(friday.plusDays(1), done.dueDate)
        assertFalse(done.canCheck(friday, ZoneOffset.UTC))
        assertTrue(done.canCheck(friday.plusDays(1), ZoneOffset.UTC))
    }

    @Test
    fun `a repeat's next day can be done early, but not the one after that too`() {
        val sunday = friday.plusDays(2)
        val plants = task(weekly(sunday), friday.atTime(7, 0))
        val saturday = sunday.minusDays(1)
        assertTrue(plants.canCheck(saturday, ZoneOffset.UTC))
        val done = plants.check(saturday.atTime(10, 0), saturday.atTime(10, 0).utc())
        assertEquals(sunday, done.lastDoneDay)
        assertEquals(sunday.plusWeeks(1), done.dueDate)
        assertFalse(done.canCheck(saturday, ZoneOffset.UTC))
    }

    @Test
    fun `a one-off task can be ticked off early`() {
        assertTrue(task(Schedule(friday.plusDays(3)), friday.atTime(7, 0)).canCheck(friday))
    }

    @Test
    fun `done today shows under Completed until the day is over`() {
        val done = task(daily(morning), friday.atTime(7, 0)).check(friday.atTime(8, 5), friday.atTime(8, 5).utc())
        assertTrue(done.isDone(friday, ZoneOffset.UTC))
        assertFalse(done.isDone(friday.plusDays(1), ZoneOffset.UTC))
    }

    @Test
    fun `reopening a finished day takes back its last tick`() {
        val done = task(daily(morning, evening), friday.atTime(7, 0)).check(friday.atTime(8, 5), at).check(friday.atTime(20, 5), at)
        val reopened = done.reopen()
        assertEquals(friday, reopened.dueDate)
        assertEquals(1, reopened.doneCount)
        assertNull(reopened.lastDoneAt)
    }

    @Test
    fun `unticking takes back one tick and never goes below zero`() {
        val half = task(daily(morning, evening), friday.atTime(7, 0)).check(friday.atTime(8, 5), at)
        assertEquals(0, half.uncheck().doneCount)
        assertEquals(0, half.uncheck().uncheck().doneCount)
    }

    @Test
    fun `reminders fire at each time only while ticks are missing`() {
        val first = task(daily(morning, evening), friday.atTime(7, 0))
        assertEquals(friday.atTime(8, 0) to morning, first.nextReminder(friday.atTime(7, 0)))
        assertEquals(friday.atTime(20, 0) to evening, first.nextReminder(friday.atTime(9, 0)))

        // Ticking off early covers the morning reminder, but the evening one still comes.
        val early = first.check(friday.atTime(7, 30), at)
        assertEquals(friday.atTime(20, 0) to evening, early.nextReminder(friday.atTime(7, 30)))
        assertFalse(early.wantsReminder(morning))
    }

    @Test
    fun `an all-day task reminds once, at the time picked in Settings`() {
        val task = task(Schedule(friday), friday.atTime(7, 0))
        assertEquals(friday.atTime(9, 0) to null, task.nextReminder(friday.atTime(7, 0)))
        assertEquals(friday.atTime(7, 30) to null, task.nextReminder(friday.atTime(7, 0), allDayAt = LocalTime.of(7, 30)))
        assertEquals(null, task.nextReminder(friday.atTime(8, 0), allDayAt = LocalTime.of(7, 30)))
    }

    @Test
    fun `a task with several times is only overdue after its last time`() {
        val first = task(daily(morning, evening), friday.atTime(7, 0))
        assertFalse(first.isOverdue(friday.atTime(12, 0)))
        assertTrue(first.isOverdue(friday.atTime(20, 30)))
    }

    @Test
    fun `a new repeating series starts on the first day with something ahead`() {
        assertEquals(friday.plusDays(1), task(daily(morning), friday.atTime(21, 0)).dueDate)
        assertEquals(friday, task(daily(morning, evening), friday.atTime(12, 0)).dueDate)
    }

    @Test
    fun `a one-off task keeps its day even when the time has passed`() {
        val first = task(Schedule(friday, listOf(morning)), friday.atTime(21, 0))
        assertEquals(friday, first.dueDate)
        assertTrue(first.isOverdue(friday.atTime(21, 0)))
        assertNotNull(first.check(friday.atTime(21, 0), at).completedAt)
    }

    @Test
    fun `ticking off late skips days already in the past`() {
        val first = task(daily(), friday.atStartOfDay())
        assertEquals(friday.plusDays(3), first.check(friday.plusDays(3).atTime(12, 0), at).dueDate)
    }

    @Test
    fun `weekly on chosen days`() {
        val repeat = Repeat(unit = RepeatUnit.Week, weekdays = setOf(1, 3), anchor = friday) // Mon, Wed
        val first = task(Schedule(friday, emptyList(), repeat), friday.atStartOfDay())
        assertEquals(LocalDate.of(2026, 10, 26), first.dueDate)
        assertEquals(LocalDate.of(2026, 10, 28), first.check(LocalDate.of(2026, 10, 26).atTime(12, 0), at).dueDate)
    }

    @Test
    fun `every two weeks stays aligned to the start week`() {
        val repeat = Repeat(every = 2, unit = RepeatUnit.Week, anchor = friday)
        assertEquals(friday.plusWeeks(2), repeat.nextDate(friday))
        assertEquals(friday.plusWeeks(4), repeat.nextDate(friday.plusWeeks(2)))
    }

    @Test
    fun `monthly on the 31st falls back to the last day of shorter months`() {
        val repeat = Repeat(unit = RepeatUnit.Month, anchor = LocalDate.of(2026, 1, 31))
        assertEquals(LocalDate.of(2026, 2, 28), repeat.nextDate(LocalDate.of(2026, 1, 31)))
        assertEquals(LocalDate.of(2026, 3, 31), repeat.nextDate(LocalDate.of(2026, 2, 28)))
    }

    @Test
    fun `yearly on 29 February falls back to the 28th`() {
        val repeat = Repeat(unit = RepeatUnit.Year, anchor = LocalDate.of(2028, 2, 29))
        assertEquals(LocalDate.of(2029, 2, 28), repeat.nextDate(LocalDate.of(2028, 2, 29)))
    }

    @Test
    fun `ends after a number of days, counting a day with several times once`() {
        val first = task(daily(morning, evening, end = RepeatEnd.After(2)), friday.atTime(7, 0))
        val second = first.finishDay(friday.atTime(21, 0), at)
        assertEquals(2, second.occurrence)
        assertNull(second.completedAt)
        assertNotNull(second.finishDay(friday.plusDays(1).atTime(21, 0), at).completedAt)
    }

    @Test
    fun `ends on a date, inclusive`() {
        val first = task(daily(end = RepeatEnd.OnDate(friday.plusDays(1))), friday.atStartOfDay())
        val second = first.finishDay(friday.atTime(12, 0), at)
        assertEquals(friday.plusDays(1), second.dueDate)
        assertNotNull(second.finishDay(friday.plusDays(1).atTime(12, 0), at).completedAt)
    }

    @Test
    fun `removing the schedule clears every schedule field`() {
        val scheduled = task(daily(morning, evening), friday.atTime(7, 0)).check(friday.atTime(7, 30), at)
        assertEquals(Task(title = "t", createdAt = Instant.EPOCH), scheduled.withSchedule(null, friday.atTime(7, 0)))
    }

    /** A daily task started on [friday], ticked off every day before the [n]th, which it is now on at 7:00. */
    private fun onDay(n: Int, vararg times: LocalTime = arrayOf(morning)): Task {
        var task = task(daily(*times), friday.atTime(7, 0))
        repeat(n - 1) { i -> repeat(task.steps) { task = task.check(friday.plusDays(i.toLong()).atTime(21, 0), at) } }
        assertEquals(friday.plusDays(n - 1L), task.dueDate)
        return task
    }

    private fun Task.edited(end: RepeatEnd, now: LocalDateTime, start: LocalDate = repeat!!.anchor) =
        rescheduled(Schedule(start, times, repeat!!.copy(end = end, anchor = start)), now)

    @Test
    fun `the editor shows a repeat from the day it started`() {
        assertEquals(friday, onDay(18).editableSchedule!!.date)
        assertEquals(friday.plusDays(3), task(Schedule(friday.plusDays(3)), friday.atTime(7, 0)).editableSchedule!!.date)
    }

    @Test
    fun `giving a repeat an end counts its times from the start, not from the edit`() {
        val today = friday.plusDays(17)
        val edited = onDay(18).edited(RepeatEnd.After(30), today.atTime(7, 0))
        assertEquals(friday, edited.repeat!!.anchor)
        assertEquals(today, edited.dueDate)
        assertEquals(18, edited.occurrence)
        assertFalse(edited.isPastEnd)
        assertEquals(friday.plusDays(29), edited.repeat.lastDay())
        assertEquals(friday.plusDays(29), edited.days(until = friday.plusYears(1)).last())
    }

    @Test
    fun `changing only the end keeps the day's ticks and today's done state`() {
        val today = friday.plusDays(17)
        val partDone = onDay(18, morning, evening).check(today.atTime(8, 5), at)
        assertEquals(1, partDone.edited(RepeatEnd.After(30), today.atTime(9, 0)).doneCount)

        val doneToday = onDay(18).check(today.atTime(8, 5), at)
        val edited = doneToday.edited(RepeatEnd.After(30), today.atTime(9, 0))
        assertEquals(today.plusDays(1), edited.dueDate)
        assertEquals(19, edited.occurrence)
        assertEquals(today, edited.lastDoneDay)
        assertEquals(doneToday.lastDoneAt, edited.lastDoneAt)
    }

    @Test
    fun `an end already behind the task makes the day it's on its last`() {
        val today = friday.plusDays(17)
        val edited = onDay(18).edited(RepeatEnd.After(10), today.atTime(7, 0))
        assertTrue(edited.isPastEnd)
        assertEquals(today, edited.dueDate)
        assertEquals(18, edited.repeat!!.daysBy(today))
        assertEquals(listOf(today), edited.days(until = friday.plusYears(1)))
        assertNotNull(edited.check(today.atTime(8, 5), at).completedAt)

        assertEquals(at, edited.endSeries(at).completedAt)
        assertTrue(onDay(18).edited(RepeatEnd.OnDate(friday.plusDays(10)), today.atTime(7, 0)).isPastEnd)
        assertNull(onDay(18).edited(RepeatEnd.After(30), today.atTime(7, 0)).endSeries(at).completedAt)
    }

    @Test
    fun `moving the start back puts the count right again`() {
        val today = friday.plusDays(17)
        // How the edit used to leave it: started over from the day it was on.
        val restarted = onDay(18).withSchedule(Schedule(today, listOf(morning), Repeat(end = RepeatEnd.After(30), anchor = today)), today.atTime(7, 0))
        assertEquals(1, restarted.occurrence)

        val fixed = restarted.edited(RepeatEnd.After(30), today.atTime(7, 0), start = friday)
        assertEquals(today, fixed.dueDate)
        assertEquals(18, fixed.occurrence)
        assertEquals(friday.plusDays(29), fixed.days(until = friday.plusYears(1)).last())
    }

    @Test
    fun `changing the days moves a repeat to its next one, still counted from the start`() {
        val today = friday.plusDays(17) // A Monday.
        val weekly = Schedule(friday, listOf(morning), Repeat(unit = RepeatUnit.Week, weekdays = setOf(3), anchor = friday))
        val edited = onDay(18).rescheduled(weekly, today.atTime(7, 0))
        assertEquals(today.plusDays(2), edited.dueDate)
        // Wednesdays from the start: 28 Oct, 4 Nov, 11 Nov.
        assertEquals(3, edited.occurrence)
        assertEquals(0, edited.doneCount)
        assertNull(edited.lastDoneDay)
    }

    @Test
    fun `a repeat that went by part done moves on, with nothing to show as done`() {
        val half = task(daily(morning, evening), friday.atTime(7, 0)).check(friday.atTime(8, 5), at)
        assertNull(half.leaveGoneDay(friday))

        val sunday = friday.plusDays(2)
        val moved = half.leaveGoneDay(sunday)!!
        assertEquals(sunday, moved.dueDate)
        assertEquals(0, moved.doneCount)
        assertEquals(3, moved.occurrence)
        // Not a finished day: nothing to show as done or to undo.
        assertNull(moved.lastDoneDay)

        // The last day of a series stays, to be finished late.
        assertNull(task(daily(morning, evening, end = RepeatEnd.After(1)), friday.atTime(7, 0)).check(friday.atTime(8, 5), at).leaveGoneDay(sunday))
    }

    @Test
    fun `a part-done day with no reminder left reminds about the next day`() {
        val half = task(daily(morning, evening), friday.atTime(7, 0)).check(friday.atTime(8, 5), at)
        assertEquals(friday.atTime(evening) to evening, half.nextReminder(friday.atTime(12, 0)))
        assertEquals(friday.plusDays(1).atTime(morning) to morning, half.nextReminder(friday.atTime(21, 0)))
    }

    @Test
    fun `an ignored day never silences the ones after it`() {
        val ignored = task(daily(morning), friday.atTime(7, 0))
        assertEquals(friday.plusDays(1).atTime(morning) to morning, ignored.nextReminder(friday.atTime(9, 0)))
        assertEquals(friday.plusDays(4).atTime(morning) to morning, ignored.nextReminder(friday.plusDays(3).atTime(9, 0)))
        // A weekly one is still overdue, and reminds again when its next day comes.
        assertEquals(friday.plusWeeks(1).atTime(morning) to morning, task(weekly(friday, morning), friday.atTime(7, 0)).nextReminder(friday.plusDays(2).atTime(9, 0)))
        // Except after a series' last day, which has none after it.
        assertNull(task(daily(morning, end = RepeatEnd.After(1)), friday.atTime(7, 0)).nextReminder(friday.atTime(9, 0)))
    }

    @Test
    fun `a missed day gives way to the next one, and waits as overdue until then`() {
        val missed = task(daily(morning), friday.atTime(7, 0))
        assertNull(missed.leaveGoneDay(friday))
        val monday = missed.leaveGoneDay(friday.plusDays(3))!!
        assertEquals(friday.plusDays(3), monday.dueDate)
        assertEquals(4, monday.occurrence)

        val plants = task(weekly(friday), friday.atTime(7, 0))
        assertNull(plants.leaveGoneDay(friday.plusDays(6)))
        assertEquals(friday.plusWeeks(1), plants.leaveGoneDay(friday.plusDays(7))!!.dueDate)
        // The last day of a series has nothing to give way to.
        assertNull(task(daily(end = RepeatEnd.After(1)), friday.atTime(7, 0)).leaveGoneDay(friday.plusDays(3)))
    }

    @Test
    fun `several reminders can share one tick, and all remind until it's made`() {
        val once = task(daily(morning, evening).copy(tickOnce = true), friday.atTime(7, 0))
        assertEquals(1, once.steps)
        assertEquals(friday.atTime(evening) to evening, once.nextReminder(friday.atTime(9, 0)))
        val done = once.check(friday.atTime(12, 0), at)
        assertEquals(friday, done.lastDoneDay)
        assertEquals(friday.plusDays(1).atTime(morning) to morning, done.nextReminder(friday.atTime(12, 0)))
        // With one time there is nothing to share.
        assertFalse(task(daily(morning).copy(tickOnce = true), friday.atTime(7, 0)).tickOnce)
    }

    @Test
    fun `a task can have a day and never remind`() {
        val quiet = task(daily(morning).copy(remind = false), friday.atTime(7, 0))
        assertEquals(emptyList<LocalTime>(), quiet.times)
        assertNull(quiet.nextReminder(friday.atTime(7, 0)))
        assertNull(quiet.dueReminder(friday.atTime(7, 0), friday.atTime(23, 0)))
    }

    @Test
    fun `a schedule knows whether it will still remind`() {
        val usual = LocalTime.of(9, 0)
        assertTrue(Schedule(friday).willRemind(friday.atTime(8, 0), usual))
        assertFalse(Schedule(friday).willRemind(friday.atTime(10, 0), usual))
        assertTrue(Schedule(friday, listOf(evening)).willRemind(friday.atTime(10, 0), usual))
        assertTrue(Schedule(friday, repeat = Repeat(anchor = friday)).willRemind(friday.atTime(10, 0), usual))
        assertFalse(Schedule(friday.plusDays(1), remind = false).willRemind(friday.atTime(10, 0), usual))
    }

    @Test
    fun `a reminder lost while the phone was off is the latest one still wanted`() {
        val first = task(daily(morning, evening), friday.atTime(7, 0))
        assertEquals(friday.atTime(morning) to morning, first.dueReminder(friday.atTime(7, 0), friday.atTime(12, 0)))
        assertEquals(friday.atTime(evening) to evening, first.dueReminder(friday.atTime(7, 0), friday.atTime(22, 0)))
        // Already shown, or already ticked off.
        assertNull(first.dueReminder(friday.atTime(morning), friday.atTime(12, 0)))
        assertNull(first.check(friday.atTime(7, 30), at).dueReminder(friday.atTime(7, 0), friday.atTime(12, 0)))
    }

    @Test
    fun `ticks made late finish off the gone day rather than leaving it part done`() {
        val saturday = friday.plusDays(1)
        val late = task(weekly(friday, morning, evening), friday.atTime(7, 0)).check(saturday.atTime(9, 0), saturday.atTime(9, 0).utc())
        assertNull(late.leaveGoneDay(saturday, ZoneOffset.UTC))
        val done = late.check(saturday.atTime(9, 1), at)
        assertEquals(friday, done.lastDoneDay)
        assertEquals(friday.plusWeeks(1), done.dueDate)
    }

    private fun Repeat.days(count: Int): List<LocalDate> = generateSequence(firstDate(anchor)) { nextDate(it) }.take(count).toList()

    private fun date(month: Int, day: Int, year: Int = 2026) = LocalDate.of(year, month, day)

    @Test
    fun `a monthly repeat can go by weekday, like the first Monday or the last Friday`() {
        val firstMonday = Repeat(unit = RepeatUnit.Month, weekdays = setOf(1), weekOfMonth = 1, anchor = friday)
        assertEquals(listOf(date(11, 2), date(12, 7), date(1, 4, 2027)), firstMonday.days(3))
        // October has five Fridays, November four.
        val lastFriday = Repeat(unit = RepeatUnit.Month, weekdays = setOf(5), weekOfMonth = Repeat.LAST_WEEK, anchor = friday)
        assertEquals(listOf(date(10, 30), date(11, 27), date(12, 25)), lastFriday.days(3))
        // Every other month counts from the first one it falls in, not from the month it was made in.
        assertEquals(listOf(date(11, 2), date(1, 4, 2027), date(3, 1, 2027)), firstMonday.copy(every = 2).days(3))
        assertEquals(listOf(date(10, 30), date(12, 25), date(2, 26, 2027)), lastFriday.copy(every = 2).days(3))
    }

    @Test
    fun `a new task that goes by weekday starts on the first of its days`() {
        val schedule = Schedule(friday, repeat = Repeat(unit = RepeatUnit.Month, weekdays = setOf(1), weekOfMonth = 1, anchor = friday))
        assertEquals(date(11, 2), schedule.onFirstDay().date)
        assertEquals(date(11, 2), schedule.onFirstDay().repeat!!.anchor)
        assertEquals(date(11, 2), task(schedule, friday.atTime(7, 0)).dueDate)
        assertEquals(Schedule(friday), Schedule(friday).onFirstDay())
    }

    @Test
    fun `a weekday is the first to the fourth of its month, and a fifth one is the last`() {
        assertEquals(listOf(1, 1, 2, 4, Repeat.LAST_WEEK), listOf(1, 7, 8, 28, 29).map { date(10, it).weekOfMonth })
    }

    private fun afterDone(every: Int, unit: RepeatUnit = RepeatUnit.Day, end: RepeatEnd = RepeatEnd.Never) =
        Schedule(friday, repeat = Repeat(every, unit, afterDone = true, end = end, anchor = friday))

    @Test
    fun `one counted from when it's done waits until then, and comes back that long after`() {
        val filter = task(afterDone(3), friday.atTime(7, 0))
        val wednesday = friday.plusDays(5)
        // However late, it's on the day it was due.
        assertNull(filter.leaveGoneDay(wednesday, ZoneOffset.UTC))
        assertTrue(filter.isOverdue(wednesday.atTime(7, 0)))
        assertEquals(listOf(friday), filter.days(friday.plusDays(30)))

        val done = filter.check(wednesday.atTime(18, 0), wednesday.atTime(18, 0).utc())
        assertEquals(wednesday.plusDays(3), done.dueDate)
        assertEquals(wednesday, done.lastDoneDay)
        assertTrue(done.isDone(wednesday, ZoneOffset.UTC))
        // Taking the tick back returns it to the day it was due.
        val back = done.reopen()
        assertEquals(friday, back.dueDate)
        assertEquals(1, back.occurrence)

        // Done a day early, it comes back a day earlier.
        val early = done.check(wednesday.plusDays(2).atTime(9, 0), at)
        assertEquals(wednesday.plusDays(5), early.dueDate)
        // Ticked on a gone day's page, it counts from that day.
        assertEquals(friday.plusDays(4), filter.check(wednesday.atTime(18, 0), at, doneOn = friday.plusDays(1)).dueDate)
        assertEquals(friday.plusMonths(1), task(afterDone(1, RepeatUnit.Month), friday.atTime(7, 0)).check(friday.atTime(8, 0), at).dueDate)
    }

    @Test
    fun `one counted from when it's done ends after so many times, or once it would come back too late`() {
        val twice = task(afterDone(3, end = RepeatEnd.After(2)), friday.atTime(7, 0)).check(friday.atTime(8, 0), at)
        assertFalse(twice.isCompleted)
        assertTrue(twice.check(friday.plusDays(3).atTime(8, 0), at).isCompleted)

        val until = task(afterDone(3, end = RepeatEnd.OnDate(friday.plusDays(4))), friday.atTime(7, 0))
        assertEquals(friday.plusDays(3), until.check(friday.atTime(8, 0), at).dueDate)
        assertTrue(until.check(friday.plusDays(2).atTime(8, 0), at).isCompleted)
    }

    @Test
    fun `turning a calendar repeat into one counted from when it's done keeps its day and starts the count`() {
        val since = friday.minusDays(200)
        val daily = task(Schedule(since, repeat = Repeat(anchor = since)), since.atTime(7, 0)).copy(dueDate = friday, occurrence = 201)
        val edited = daily.rescheduled(afterDone(3, end = RepeatEnd.After(10)), friday.atTime(9, 0))
        assertEquals(friday, edited.dueDate)
        assertEquals(1, edited.occurrence)
        assertFalse(edited.isPastEnd)

        // Editing it again keeps how far it has come, and where a tick taken back returns to.
        val later = edited.check(friday.atTime(10, 0), at)
        val again = later.rescheduled(later.editableSchedule!!.copy(times = listOf(evening)), friday.atTime(11, 0))
        assertEquals(friday.plusDays(3), again.dueDate)
        assertEquals(2, again.occurrence)
        assertEquals(friday, again.reopen().dueDate)

        // And back to the calendar, from the day picked.
        val calendar = again.rescheduled(Schedule(friday.plusDays(3), repeat = Repeat(anchor = friday.plusDays(3))), friday.atTime(12, 0))
        assertEquals(friday.plusDays(3), calendar.dueDate)
        assertEquals(1, calendar.occurrence)
    }

    @Test
    fun `skipping today's goes on to the next day, and taking it back returns there`() {
        val first = task(daily(morning, evening), friday.atTime(7, 0)).check(friday.atTime(8, 0), at)
        val skipped = first.skip(friday, friday.atTime(9, 0), at)
        assertEquals(friday.plusDays(1), skipped.dueDate)
        assertEquals(0, skipped.doneCount)
        assertEquals(setOf(friday), skipped.repeat!!.skipped)
        assertFalse(skipped.repeat.matches(friday))
        assertFalse(skipped.wasDueOn(friday, ZoneOffset.UTC))

        val back = skipped.unskip(friday, friday, ZoneOffset.UTC)
        assertEquals(friday, back.dueDate)
        assertEquals(emptySet<LocalDate>(), back.repeat!!.skipped)
        // Put back the day after, it's a missed day and today's stays on.
        assertEquals(friday.plusDays(1), skipped.unskip(friday, friday.plusDays(1), ZoneOffset.UTC).dueDate)
        assertTrue(skipped.unskip(friday, friday.plusDays(1), ZoneOffset.UTC).wasDueOn(friday, ZoneOffset.UTC))
    }

    @Test
    fun `an overdue week or a day still to come can be skipped`() {
        val plants = task(weekly(friday), friday.atTime(7, 0))
        val tuesday = friday.plusDays(4)
        assertEquals(friday.plusWeeks(1), plants.skip(friday, tuesday.atTime(9, 0), at).dueDate)
        val next = plants.check(friday.atTime(8, 0), at)
        val ahead = next.skip(friday.plusWeeks(1), friday.atTime(9, 0), at)
        assertEquals(friday.plusWeeks(2), ahead.dueDate)
        // Only the day it's on, or one it missed: later ones aren't here yet.
        assertEquals(plants, plants.skip(friday.plusWeeks(3), friday.atTime(9, 0), at))
        assertEquals(plants, plants.skip(friday.plusDays(1), friday.plusDays(2).atTime(9, 0), at))
        assertEquals(task(Schedule(friday), friday.atTime(7, 0)), task(Schedule(friday), friday.atTime(7, 0)).skip(friday, friday.atTime(9, 0), at))
    }

    @Test
    fun `a skipped day doesn't count toward a number of times, and a skipped last one ends the series`() {
        val three = task(daily(end = RepeatEnd.After(3)), friday.atTime(7, 0))
        val skipped = three.skip(friday, friday.atTime(8, 0), at)
        assertEquals(1, skipped.occurrence)
        // Three more days, not two.
        assertEquals(listOf(1L, 2L, 3L).map(friday::plusDays), skipped.days(friday.plusDays(30)))
        assertEquals(friday.plusDays(3), skipped.repeat!!.lastDay())

        // A gone one it missed makes room at the end too.
        val sunday = three.copy(dueDate = friday.plusDays(2), occurrence = 3)
        assertEquals(listOf(friday.plusDays(2), friday.plusDays(3)), sunday.skip(friday, friday.plusDays(2).atTime(8, 0), at).days(friday.plusDays(30)))

        val until = task(daily(end = RepeatEnd.OnDate(friday)), friday.atTime(7, 0))
        val over = until.skip(friday, friday.atTime(8, 0), at)
        assertTrue(over.isCompleted)
        assertEquals(until, over.unskip(friday, friday, ZoneOffset.UTC))
        assertEquals(friday, over.reopen().dueDate)
        assertEquals(emptySet<LocalDate>(), over.reopen().repeat!!.skipped)
    }

    @Test
    fun `skipping one counted from when it's done puts it off without counting it as done`() {
        val filter = task(afterDone(3, end = RepeatEnd.After(2)), friday.atTime(7, 0))
        val sunday = friday.plusDays(2)
        val skipped = filter.skip(friday, sunday.atTime(9, 0), at)
        assertEquals(sunday.plusDays(3), skipped.dueDate)
        assertEquals(1, skipped.occurrence)
        assertNull(skipped.lastDoneDay)
        assertEquals(friday, skipped.unskip(friday, sunday, ZoneOffset.UTC).dueDate)
    }

    @Test
    fun `once the task has been done again, a skipped day put back leaves it where it is`() {
        val skipped = task(daily(), friday.atTime(7, 0)).skip(friday, friday.atTime(8, 0), at)
        val saturday = friday.plusDays(1)
        val done = skipped.check(saturday.atTime(9, 0), saturday.atTime(9, 0).utc())
        val back = done.unskip(friday, saturday, ZoneOffset.UTC)
        assertEquals(friday.plusDays(2), back.dueDate)
        assertEquals(3, back.occurrence)
        assertTrue(back.wasDueOn(friday, ZoneOffset.UTC))
    }

    @Test
    fun `an edit keeps the days that were skipped`() {
        val skipped = task(daily(), friday.atTime(7, 0)).skip(friday, friday.atTime(8, 0), at)
        val schedule = skipped.editableSchedule!!
        val edited = skipped.rescheduled(schedule.copy(times = listOf(evening)), friday.atTime(9, 0))
        assertEquals(friday.plusDays(1), edited.dueDate)
        assertFalse(edited.repeat!!.matches(friday))
    }
}
