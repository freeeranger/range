package dev.freeranger.range.tasks.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.min

// Bounds the searches below. 20,000 days is about 55 years, past any sensible repeat.
private const val MAX_DAYS = 20_000

/** Whether [date] is one of this rule's days. */
fun Repeat.matches(date: LocalDate): Boolean {
    if (date < anchor) return false
    return when (unit) {
        RepeatUnit.Day -> ChronoUnit.DAYS.between(anchor, date) % every == 0L
        RepeatUnit.Week -> {
            val days = weekdays.ifEmpty { setOf(anchor.dayOfWeek.value) }
            val weeks = ChronoUnit.WEEKS.between(anchor.startOfWeek(), date.startOfWeek())
            date.dayOfWeek.value in days && weeks % every == 0L
        }
        RepeatUnit.Month -> {
            val months = ChronoUnit.MONTHS.between(anchor.withDayOfMonth(1), date.withDayOfMonth(1))
            months % every == 0L && date.dayOfMonth == min(anchor.dayOfMonth, date.lengthOfMonth())
        }
        RepeatUnit.Year -> {
            val years = date.year - anchor.year
            years % every == 0 && date.month == anchor.month &&
                date.dayOfMonth == min(anchor.dayOfMonth, date.lengthOfMonth())
        }
    }
}

/** The first day of this rule strictly after [after], or null if there is none within range. */
fun Repeat.nextDate(after: LocalDate): LocalDate? {
    var date = after.plusDays(1)
    repeat(MAX_DAYS) {
        if (matches(date)) return date
        date = date.plusDays(1)
    }
    return null
}

/** The first day on or after [from] that the rule covers. */
fun Repeat.firstDate(from: LocalDate): LocalDate? = if (matches(from)) from else nextDate(from)

/**
 * Applies a new [schedule]. A repeating task starts on the first of its days that still has
 * something ahead, so "8:00 every day" created in the evening starts tomorrow. A one-off task
 * keeps the chosen day even if it has passed, since the user asked for it.
 */
fun Task.withSchedule(schedule: Schedule?, now: LocalDateTime): Task {
    val reset = copy(doneCount = 0, lastTickAt = null, occurrence = 1, lastDoneAt = null, lastDoneDay = null)
    if (schedule == null) return reset.copy(dueDate = null, times = emptyList(), repeat = null)

    val times = schedule.times.distinct().sorted()
    val repeat = schedule.repeat?.copy(anchor = schedule.date) ?: return reset.copy(dueDate = schedule.date, times = times, repeat = null)

    var day = repeat.firstDate(schedule.date) ?: schedule.date
    var index = 1
    while (!hasSomethingAhead(day, times, now)) {
        val next = repeat.nextDate(day)?.takeIf { repeat.end.allows(it, index + 1) } ?: break
        day = next
        index++
    }
    return reset.copy(dueDate = day, times = times, repeat = repeat)
}

/** Whether [day] still has a reminder to come, or is all day and not gone. */
private fun hasSomethingAhead(day: LocalDate, times: List<LocalTime>, now: LocalDateTime): Boolean {
    val today = now.toLocalDate()
    return day > today || (day == today && (times.isEmpty() || times.any { it > now.toLocalTime() }))
}

/** The schedule as the editor shows it: a repeat starts on the day its series began, not the day it's on now. */
val Task.editableSchedule: Schedule?
    get() = schedule?.let { schedule -> schedule.repeat?.let { schedule.copy(date = it.anchor) } ?: schedule }

/**
 * Applies an edited [schedule]. A repeat that stays a repeat keeps its series: it starts on the
 * schedule's date and its days are counted from there, so "after 30 times" means 30 days from
 * that start, not from the edit. If the day it's on is still one of its days it stays there with
 * that day's ticks, so changing only the end or the times keeps progress; otherwise it moves to
 * the first of its days with something ahead. Anything else starts over, as [withSchedule] does.
 *
 * The new end may already be behind the task ([isPastEnd]); it then stays on its day, which
 * becomes its last, unless [endSeries] ends it now.
 */
fun Task.rescheduled(schedule: Schedule?, now: LocalDateTime): Task {
    val repeat = schedule?.repeat?.copy(anchor = schedule.date)
    val current = dueDate
    if (repeat == null || this.repeat == null || current == null || isCompleted) return withSchedule(schedule, now)

    val times = schedule.times.distinct().sorted()
    val steps = times.size.coerceAtLeast(1)
    val stays = repeat.matches(current)
    val day = if (stays) {
        current
    } else {
        var day = repeat.firstDate(maxOf(current, now.toLocalDate(), repeat.anchor)) ?: return withSchedule(schedule, now)
        while (!hasSomethingAhead(day, times, now)) day = repeat.nextDate(day) ?: break
        day
    }
    val keepsLastDone = lastDoneDay != null && lastDoneDay < day && repeat.matches(lastDoneDay)
    return copy(
        dueDate = day,
        times = times,
        repeat = repeat,
        occurrence = repeat.indexOf(day),
        doneCount = if (stays) doneCount.coerceAtMost(steps - 1) else 0,
        lastTickAt = lastTickAt.takeIf { stays && doneCount.coerceAtMost(steps - 1) > 0 },
        lastDoneAt = lastDoneAt.takeIf { keepsLastDone },
        lastDoneDay = lastDoneDay.takeIf { keepsLastDone },
    )
}

/** A repeat on a day its end no longer allows, after an edit moved the end behind it. That day is its last. */
val Task.isPastEnd: Boolean
    get() {
        val repeat = repeat ?: return false
        val day = dueDate ?: return false
        return !isCompleted && !repeat.end.allows(day, occurrence)
    }

/** Ends a repeat that is [isPastEnd] now, instead of after the day it's on. What was ticked off stays in the history. */
fun Task.endSeries(at: Instant): Task = if (isPastEnd) copy(completedAt = at) else this

/** How many of the repeat's days have come by [today], counting today if it is one. */
fun Repeat.daysBy(today: LocalDate): Int {
    if (today < anchor) return 0
    val index = indexOf(today)
    return if (matches(today)) index else index - 1
}

/** The 1-based number of [day] in the series, or of the first of its days after [day] if it isn't one. */
fun Repeat.indexOf(day: LocalDate): Int {
    var date = firstDate(anchor) ?: return 1
    var index = 1
    while (date < day) {
        date = nextDate(date) ?: break
        index++
    }
    return index
}

/** The last day of a repeat that ends after a number of times, or null if it ends otherwise. */
fun Repeat.lastDay(): LocalDate? {
    val count = (end as? RepeatEnd.After)?.count ?: return null
    var date = firstDate(anchor) ?: return null
    repeat(count - 1) { date = nextDate(date) ?: return null }
    return date
}

/** Ticks off once. The last tick of the day finishes it. */
fun Task.check(now: LocalDateTime, at: Instant): Task =
    if (doneCount + 1 >= steps) finishDay(now, at) else copy(doneCount = doneCount + 1, lastTickAt = at)

/** Takes back one tick on the current day. */
fun Task.uncheck(): Task = if (doneCount > 0 && !isCompleted) copy(doneCount = doneCount - 1) else this

/**
 * Ticks off the whole current day. A one-off task is then completed; a repeating task moves to
 * its next day, skipping days already in the past so a late tick doesn't leave a backlog.
 */
fun Task.finishDay(now: LocalDateTime, at: Instant): Task {
    val day = dueDate
    if (repeat == null || day == null) return copy(doneCount = steps, lastTickAt = null, completedAt = at)
    val (next, index) = nextDayFrom(now.toLocalDate())
        // The series is over.
        ?: return copy(doneCount = steps, lastTickAt = null, completedAt = at, lastDoneAt = at, lastDoneDay = day)
    return copy(dueDate = next, doneCount = 0, lastTickAt = null, occurrence = index, lastDoneAt = at, lastDoneDay = day)
}

/**
 * A repeat whose day went by with only some of its ticks: that day is over, part done, and the
 * task moves on to its next day from [today] on, so the next tick counts for that day rather than
 * finishing the old one. Null when nothing moves: a day with no ticks stays overdue until it's
 * ticked off, as one-off tasks do, and ticks made late, after it went by, are finishing it off.
 * A part-done last day of a series stays too.
 */
fun Task.leaveGoneDay(today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Task? {
    val day = dueDate ?: return null
    if (repeat == null || isCompleted || doneCount == 0 || day >= today) return null
    if (lastTickAt != null && lastTickAt.atZone(zone).toLocalDate() > day) return null
    val (next, index) = nextDayFrom(today) ?: return null
    return copy(dueDate = next, doneCount = 0, lastTickAt = null, occurrence = index)
}

/** A repeat's first day from [today] on after the one it is on, with its number in the series, or null once the series is over. */
private fun Task.nextDayFrom(today: LocalDate): Pair<LocalDate, Int>? {
    val repeat = repeat ?: return null
    var next = dueDate ?: return null
    var index = occurrence
    while (true) {
        next = repeat.nextDate(next) ?: return null
        index++
        if (!repeat.end.allows(next, index)) return null
        if (next >= today) return next to index
    }
}

/** Undoes the last finished day, for tasks shown under Completed: takes back that day's last tick. */
fun Task.reopen(): Task {
    if (isCompleted) return copy(completedAt = null, doneCount = steps - 1, lastTickAt = null, lastDoneAt = null, lastDoneDay = null)
    val day = lastDoneDay ?: return this
    return copy(
        dueDate = day,
        doneCount = steps - 1,
        lastTickAt = null,
        occurrence = (occurrence - 1).coerceAtLeast(1),
        lastDoneAt = null,
        lastDoneDay = null,
    )
}

/**
 * The days this task falls on, from the day it is currently on up to [until]: just its due day
 * for a one-off task, every day of the series for a repeating one. Used to show tasks on future days.
 */
fun Task.days(until: LocalDate): List<LocalDate> {
    val start = dueDate?.takeUnless { isCompleted } ?: return emptyList()
    val repeat = repeat ?: return if (start <= until) listOf(start) else emptyList()
    val days = mutableListOf<LocalDate>()
    var day = start
    var index = occurrence
    while (day <= until) {
        days += day
        day = repeat.nextDate(day) ?: break
        index++
        if (!repeat.end.allows(day, index)) break
    }
    return days
}

fun Task.occursOn(day: LocalDate): Boolean = day in days(until = day)

/**
 * Whether [day], already gone, was one of the task's days: a one-off task's due day while it's
 * still open, or a repeat's day from when the task was made up to the day it's on now (its last
 * day, once the series is over). A repeat started before the day it was made, to catch up on what
 * was done before it was added, counts from its start instead. Whether it was ticked off then is
 * the history's to say.
 */
fun Task.wasDueOn(day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Boolean {
    val current = dueDate ?: return false
    val repeat = repeat ?: return !isCompleted && day == current
    val last = if (isCompleted) lastDoneDay ?: return false else current
    if (day > last || !repeat.matches(day)) return false
    // A task made in the evening for mornings starts the next day, as withSchedule has it.
    val created = createdAt.atZone(zone)
    val firstDay = created.toLocalDate()
    if (repeat.anchor < firstDay) return true
    return day > firstDay || (day == firstDay && (times.isEmpty() || times.any { it > created.toLocalTime() }))
}

private fun RepeatEnd.allows(day: LocalDate, index: Int): Boolean = when (this) {
    RepeatEnd.Never -> true
    is RepeatEnd.OnDate -> day <= date
    is RepeatEnd.After -> index <= count
}

private fun LocalDate.startOfWeek(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
