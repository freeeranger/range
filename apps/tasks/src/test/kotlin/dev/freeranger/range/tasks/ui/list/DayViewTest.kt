package dev.freeranger.range.tasks.ui.list

import dev.freeranger.range.tasks.data.Completion
import dev.freeranger.range.tasks.data.Repeat
import dev.freeranger.range.tasks.data.RepeatEnd
import dev.freeranger.range.tasks.data.RepeatUnit
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.data.check
import dev.freeranger.range.tasks.data.skip
import dev.freeranger.range.tasks.data.withSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class DayViewTest {
    private val friday = LocalDate.of(2026, 10, 23)
    private val morning = LocalTime.of(8, 0)

    private fun task(id: Long, title: String, schedule: Schedule? = null) =
        Task(id = id, title = title, createdAt = Instant.EPOCH).withSchedule(schedule, friday.atStartOfDay())

    private val creatine = task(1, "Creatine", Schedule(friday, listOf(morning), Repeat(anchor = friday)))
    private val rent = task(2, "Pay rent", Schedule(friday.minusDays(1)))
    private val milk = task(3, "Buy oat milk")
    private val dentist = task(4, "Dentist", Schedule(friday.plusDays(3)))
    private val gym = task(5, "Gym", Schedule(friday, emptyList(), Repeat(unit = RepeatUnit.Week, weekdays = setOf(1, 3), anchor = friday)))
    private val all = listOf(creatine, rent, milk, dentist, gym)

    @Test
    fun `today shows overdue, today and undated tasks, and nothing from later days`() {
        val view = dayView(all, emptyList(), friday, friday)
        assertEquals(listOf(rent), view.overdue)
        assertEquals(listOf(creatine), view.due)
        assertEquals(listOf(milk), view.anytime)
    }

    private fun instant(at: LocalDateTime) = at.atZone(ZoneId.systemDefault()).toInstant()

    private fun ticked(task: Task, at: LocalDateTime) = Completion(taskId = task.id, day = at.toLocalDate(), at = instant(at))

    @Test
    fun `tomorrow's repeat of a task done today stays off today's list`() {
        val done = creatine.check(friday.atTime(8, 5), instant(friday.atTime(8, 5)))
        val view = dayView(listOf(done), listOf(ticked(done, friday.atTime(8, 5))), friday, friday)
        assertEquals(emptyList<Task>(), view.due)
        assertEquals(listOf(done), view.completed)
        assertEquals(listOf(done), dayView(listOf(done), emptyList(), friday.plusDays(1), friday).due)
    }

    @Test
    fun `today's Completed lists only what was ticked off today, latest first`() {
        val milkDone = milk.copy(completedAt = instant(friday.atTime(9, 0)))
        val rentDone = rent.copy(completedAt = instant(friday.minusDays(2).atTime(9, 0)))
        val dentistDone = dentist.copy(completedAt = instant(friday.atTime(11, 0)))
        val history = listOf(ticked(milkDone, friday.atTime(9, 0)), ticked(rentDone, friday.minusDays(2).atTime(9, 0)), ticked(dentistDone, friday.atTime(11, 0)))
        val view = dayView(listOf(milkDone, rentDone, dentistDone), history, friday, friday)
        assertEquals(listOf(dentistDone, milkDone), view.completed)
    }

    @Test
    fun `a past day lists what was ticked off on it, read from the history, and what was missed`() {
        val thursday = friday.minusDays(1)
        val history = listOf(ticked(creatine, thursday.atTime(8, 5)), ticked(gym, thursday.atTime(18, 0)), ticked(milk, friday.atTime(9, 0)))
        val view = dayView(all, history, thursday, friday)
        assertEquals(listOf(gym, creatine), view.completed)
        // Rent was due Thursday and is still open.
        assertEquals(DayView(missed = listOf(rent), completed = view.completed), view)
        assertEquals(DayView(), dayView(all, history, friday.minusDays(2), friday))
    }

    @Test
    fun `a repeat's gone days are missed until something is logged for them, from the day it was made`() {
        val monday = friday.minusDays(4)
        // Made on Monday evening for 8:00 every day since Monday, so it started on Tuesday.
        val made = Task(id = 7, title = "Stretch", createdAt = instant(monday.atTime(20, 0)), dueDate = friday, times = listOf(morning), repeat = Repeat(anchor = monday))
        val tuesday = monday.plusDays(1)
        val wednesday = monday.plusDays(2)
        val history = listOf(ticked(made, tuesday.atTime(8, 5)))
        assertEquals(emptyList<Task>(), dayView(listOf(made), history, monday, friday).missed)
        assertEquals(emptyList<Task>(), dayView(listOf(made), history, tuesday, friday).missed)
        assertEquals(listOf(made), dayView(listOf(made), history, wednesday, friday).missed)
        // A late tick counts for the day it was for.
        val late = Completion(taskId = made.id, day = wednesday, at = instant(friday.atTime(9, 0)))
        assertEquals(listOf(made), dayView(listOf(made), history + late, wednesday, friday).completed)
        assertEquals(emptyList<Task>(), dayView(listOf(made), history + late, wednesday, friday).missed)
    }

    @Test
    fun `a repeat started before it was made has its earlier days to tick off`() {
        val monday = friday.minusDays(4)
        // Added on Friday for every day since Monday, to catch up on the week.
        val added = Task(id = 8, title = "Stretch", createdAt = instant(friday.atTime(20, 0)), times = listOf(morning))
            .withSchedule(Schedule(monday, listOf(morning), Repeat(anchor = monday)), friday.atTime(20, 0))
        assertEquals(friday.plusDays(1), added.dueDate)
        assertEquals(listOf(added), dayView(listOf(added), emptyList(), monday, friday.plusDays(1)).missed)
        assertEquals(listOf(added), dayView(listOf(added), emptyList(), friday, friday.plusDays(1)).missed)
        assertEquals(emptyList<Task>(), dayView(listOf(added), emptyList(), monday.minusDays(1), friday.plusDays(1)).missed)
    }

    @Test
    fun `a one-off added for a gone day is missed there until ticked off`() {
        val tuesday = friday.minusDays(3)
        val added = Task(id = 9, title = "Call the bank", createdAt = instant(friday.atTime(9, 0))).withSchedule(Schedule(tuesday), friday.atTime(9, 0))
        assertEquals(listOf(added), dayView(listOf(added), emptyList(), tuesday, friday).missed)
    }

    @Test
    fun `a task finished twice in a day is listed once, and not under Completed while still open`() {
        val twice = listOf(ticked(gym, friday.atTime(8, 0)), ticked(gym, friday.atTime(9, 0)))
        assertEquals(listOf(gym), dayView(listOf(gym), twice, friday, friday).completed)
        // Yesterday's creatine ticked late, today: today's is still open, so it stays under Today only.
        val view = dayView(listOf(creatine), listOf(ticked(creatine, friday.atTime(9, 0))), friday, friday)
        assertEquals(listOf(creatine), view.due)
        assertEquals(emptyList<Task>(), view.completed)
    }

    @Test
    fun `a future day lists one-off tasks due then and every repeat that falls on it`() {
        val monday = friday.plusDays(3)
        assertEquals(setOf(creatine, dentist, gym), dayView(all, emptyList(), monday, friday).due.toSet())
        val tuesday = friday.plusDays(4)
        assertEquals(listOf(creatine), dayView(all, emptyList(), tuesday, friday).due)
    }

    @Test
    fun `undated tasks are on today's list until done, then only under the day they were done`() {
        val saturday = friday.plusDays(1)
        assertEquals(listOf(milk), dayView(all, emptyList(), friday, friday).anytime)
        assertEquals(emptyList<Task>(), dayView(all, emptyList(), saturday, friday).anytime)
        assertEquals(DayView(), dayView(listOf(milk), emptyList(), friday.minusDays(1), friday))

        val done = milk.copy(completedAt = instant(friday.atTime(9, 0)))
        val history = listOf(ticked(done, friday.atTime(9, 0)))
        assertEquals(listOf(done), dayView(listOf(done), history, friday, friday).completed)
        assertEquals(DayView(), dayView(listOf(done), history, saturday, friday))
    }

    @Test
    fun `a missed daily task is on today, and yesterday's page has yesterday's`() {
        val saturday = friday.plusDays(1)
        // Still on Friday in the database, before the app has moved it on.
        val view = dayView(listOf(creatine), emptyList(), saturday, saturday)
        assertEquals(emptyList<Task>(), view.overdue)
        assertEquals(listOf(saturday), view.due.map { it.dueDate })
        assertEquals(listOf(creatine.id), dayView(listOf(creatine), emptyList(), friday, saturday).missed.map { it.id })
    }

    @Test
    fun `a day done early lists it as done, and not to do again`() {
        val monday = friday.plusDays(3)
        val plants = task(10, "Water the plants", Schedule(monday, emptyList(), Repeat(unit = RepeatUnit.Week, anchor = monday)))
        val done = plants.check(friday.atTime(18, 0), instant(friday.atTime(18, 0)))
        val log = listOf(Completion(taskId = done.id, day = monday, at = instant(friday.atTime(18, 0))))
        assertEquals(DayView(completed = listOf(done)), dayView(listOf(done), log, monday, friday))
        assertEquals(listOf(done), dayView(listOf(done), log, monday.plusWeeks(1), friday).due)
    }

    @Test
    fun `repeats stop showing after the series ends`() {
        val short = task(6, "Antibiotics", Schedule(friday, listOf(morning), Repeat(end = RepeatEnd.After(3), anchor = friday)))
        assertEquals(listOf(short), dayView(listOf(short), emptyList(), friday.plusDays(2), friday).due)
        assertEquals(emptyList<Task>(), dayView(listOf(short), emptyList(), friday.plusDays(3), friday).due)
    }

    @Test
    fun `the strip marks today for overdue and undated tasks, and every day something falls on`() {
        val marked = markedDays(listOf(rent, milk, dentist), emptyList(), friday, friday, friday.plusDays(30))
        assertEquals(setOf(friday, friday.plusDays(3)), marked)
        val wednesday = friday.plusDays(5)
        assertTrue(wednesday in markedDays(listOf(gym), emptyList(), friday, friday, friday.plusDays(30)))
    }

    @Test
    fun `everyday repeats mark no days, and past days are marked by what was ticked off`() {
        val thursday = friday.minusDays(1)
        val everyDay = markedDays(listOf(creatine), listOf(ticked(creatine, thursday.atTime(8, 5))), friday, friday.minusDays(7), friday.plusDays(30))
        assertEquals(emptySet<LocalDate>(), everyDay)

        val history = listOf(ticked(gym, thursday.atTime(18, 0)), ticked(rent, friday.minusDays(3).atTime(9, 0)))
        assertEquals(setOf(thursday, friday.minusDays(3)), markedDays(listOf(gym, rent), history, friday, friday.minusDays(7), thursday))
    }

    @Test
    fun `a day that went by part done is missed, with its ticks, and marks nothing`() {
        val thursday = friday.minusDays(1)
        // Started on Thursday, and moved on to Friday at midnight with one of Thursday's two ticks.
        val moved = task(7, "Take vitamins", Schedule(thursday, listOf(morning, LocalTime.of(20, 0)), Repeat(anchor = thursday)))
        val partDone = Completion(taskId = moved.id, day = thursday, at = instant(friday.atStartOfDay()), steps = 2, ticks = 1)

        val view = dayView(listOf(moved), listOf(partDone), thursday, friday)
        assertEquals(listOf(moved), view.missed)
        assertEquals(mapOf(moved.id to 1), view.missedTicks)
        assertEquals(emptyList<Task>(), view.completed)
        assertEquals(emptySet<LocalDate>(), markedDays(listOf(gym), listOf(partDone.copy(taskId = gym.id)), friday, thursday, thursday))
    }

    @Test
    fun `a skipped repeat is listed as skipped, neither to do nor missed`() {
        val skipped = creatine.skip(friday, friday.atTime(9, 0), instant(friday.atTime(9, 0)))
        assertEquals(DayView(skipped = listOf(skipped)), dayView(listOf(skipped), emptyList(), friday, friday))
        val saturday = friday.plusDays(1)
        assertEquals(listOf(skipped), dayView(listOf(skipped), emptyList(), saturday, friday).due)
        val gone = dayView(listOf(skipped), emptyList(), friday, saturday)
        assertEquals(emptyList<Task>(), gone.missed)
        assertEquals(listOf(skipped), gone.skipped)
    }

    @Test
    fun `one counted from when it's done waits under overdue, and is never missed`() {
        val filter = task(11, "Clean the filter", Schedule(friday, emptyList(), Repeat(3, afterDone = true, anchor = friday)))
        val monday = friday.plusDays(3)
        assertEquals(listOf(filter), dayView(listOf(filter), emptyList(), monday, monday).overdue)
        val done = filter.check(monday.atTime(18, 0), instant(monday.atTime(18, 0)))
        assertEquals(DayView(), dayView(listOf(done), listOf(ticked(done, monday.atTime(18, 0))), friday, monday))
        assertEquals(listOf(done), dayView(listOf(done), emptyList(), monday.plusDays(3), monday).due)
        assertEquals(emptyList<Task>(), dayView(listOf(done), emptyList(), monday.plusDays(6), monday).due)
    }

    @Test
    fun `what's coming goes day by day from tomorrow, with everyday tasks once`() {
        val coming = upcoming(all, friday, from = friday.withDayOfMonth(1), until = friday.plusDays(7))
        assertEquals(listOf(creatine), coming.everyDay)
        val monday = friday.plusDays(3)
        // The gym is on Mondays and Wednesdays; overdue and undated tasks are today's.
        assertEquals(listOf(monday to listOf(dentist, gym), friday.plusDays(5) to listOf(gym)), coming.days)
        assertTrue(upcoming(listOf(rent, milk), friday, friday, friday.plusDays(30)).isEmpty)
    }

    @Test
    fun `everyday tasks aren't coming in a month they've ended by, and an overdue one's next day is`() {
        val short = task(6, "Antibiotics", Schedule(friday, listOf(morning), Repeat(end = RepeatEnd.After(3), anchor = friday)))
        val december = LocalDate.of(2026, 12, 1)
        assertTrue(upcoming(listOf(short), friday, december, december.plusDays(30)).isEmpty)

        val plants = task(10, "Water the plants", Schedule(friday, emptyList(), Repeat(unit = RepeatUnit.Week, anchor = friday)))
        val tuesday = friday.plusDays(4)
        assertEquals(listOf(friday.plusWeeks(1)), upcoming(listOf(plants), tuesday, tuesday, tuesday.plusDays(7)).days.map { it.first })
    }
}
