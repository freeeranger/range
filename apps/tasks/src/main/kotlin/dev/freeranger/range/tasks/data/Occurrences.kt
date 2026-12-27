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

/** Whether [date] is one of this rule's days. One counted from when it's done has no days but the one it's due. */
fun Repeat.matches(date: LocalDate): Boolean {
    if (date < anchor || date in skipped) return false
    if (afterDone) return date == anchor
    return when (unit) {
        RepeatUnit.Day -> ChronoUnit.DAYS.between(anchor, date) % every == 0L
        RepeatUnit.Week -> {
            val days = weekdays.ifEmpty { setOf(anchor.dayOfWeek.value) }
            val weeks = ChronoUnit.WEEKS.between(anchor.startOfWeek(), date.startOfWeek())
            date.dayOfWeek.value in days && weeks % every == 0L
        }
        RepeatUnit.Month -> if (weekOfMonth != null) {
            isWeekdayOfMonth(date, weekOfMonth)
        } else {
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

/** Whether [date] is its month's chosen weekday, like the first Monday, in one of the months the rule covers. */
private fun Repeat.isWeekdayOfMonth(date: LocalDate, week: Int): Boolean {
    val weekday = weekdays.firstOrNull()?.let(DayOfWeek::of) ?: anchor.dayOfWeek
    if (date.dayOfWeek != weekday || date.weekdayOfMonth(week, weekday) != date) return false
    // Started after that month's day had gone by, it begins the month after, so every other month counts from there.
    val gone = anchor.weekdayOfMonth(week, weekday) < anchor
    val first = anchor.withDayOfMonth(1).plusMonths(if (gone) 1 else 0)
    return ChronoUnit.MONTHS.between(first, date.withDayOfMonth(1)) % every == 0L
}

private fun LocalDate.weekdayOfMonth(week: Int, weekday: DayOfWeek): LocalDate =
    with(if (week == Repeat.LAST_WEEK) TemporalAdjusters.lastInMonth(weekday) else TemporalAdjusters.dayOfWeekInMonth(week, weekday))

/** The day an [afterDone][Repeat.afterDone] repeat comes back when it was done on [day]. */
fun Repeat.comesBack(day: LocalDate): LocalDate = when (unit) {
    RepeatUnit.Day -> day.plusDays(every.toLong())
    RepeatUnit.Week -> day.plusWeeks(every.toLong())
    RepeatUnit.Month -> day.plusMonths(every.toLong())
    RepeatUnit.Year -> day.plusYears(every.toLong())
}

/** The first day of this rule strictly after [after], or null if there is none within range or it depends on when it's done. */
fun Repeat.nextDate(after: LocalDate): LocalDate? {
    if (afterDone) return null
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
 * something ahead, so "8:00 every day" created in the evening starts tomorrow. A one-off task, or
 * one counted from when it's done, keeps the chosen day even if it has passed, since the user asked for it.
 */
fun Task.withSchedule(schedule: Schedule?, now: LocalDateTime): Task {
    val reset = copy(doneCount = 0, lastTickAt = null, occurrence = 1, lastDoneAt = null, lastDoneDay = null)
        .withReminders(schedule)
    if (schedule == null) return reset.copy(dueDate = null, repeat = null)

    val times = reset.times
    val repeat = schedule.repeat?.copy(anchor = schedule.date) ?: return reset.copy(dueDate = schedule.date, repeat = null)
    if (repeat.afterDone) return reset.copy(dueDate = schedule.date, repeat = repeat)

    var day = repeat.firstDate(schedule.date) ?: schedule.date
    var index = 1
    while (!hasSomethingAhead(day, times, now)) {
        val next = repeat.nextDate(day)?.takeIf { repeat.end.allows(it, index + 1) } ?: break
        day = next
        index++
    }
    return reset.copy(dueDate = day, repeat = repeat)
}

/** Takes on the [schedule]'s reminders: its times, whether they share one tick, and whether to remind at all. */
private fun Task.withReminders(schedule: Schedule?): Task {
    val times = schedule?.takeIf { it.remind }?.times.orEmpty().distinct().sorted()
    return copy(times = times, tickOnce = schedule?.tickOnce == true && times.size > 1, remind = schedule?.remind ?: true)
}

/** Whether [day] still has a reminder to come, or is all day and not gone. */
private fun hasSomethingAhead(day: LocalDate, times: List<LocalTime>, now: LocalDateTime): Boolean {
    val today = now.toLocalDate()
    return day > today || (day == today && (times.isEmpty() || times.any { it > now.toLocalTime() }))
}

/** The schedule as the editor shows it: a repeat starts on the day its series began, not the day it's on now, unless it's counted from when it's done. */
val Task.editableSchedule: Schedule?
    get() = schedule?.let { schedule -> schedule.repeat?.takeUnless { it.afterDone }?.let { schedule.copy(date = it.anchor) } ?: schedule }

/** A new task's schedule on its rule's first day: "the first Monday" from today isn't today. */
fun Schedule.onFirstDay(): Schedule {
    val first = repeat?.copy(anchor = date)?.firstDate(date) ?: return this
    return copy(date = first, repeat = repeat.copy(anchor = first))
}

/**
 * Applies an edited [schedule]. A repeat that stays a repeat keeps its series: it starts on the
 * schedule's date and its days are counted from there, so "after 30 times" means 30 days from
 * that start, not from the edit. If the day it's on is still one of its days it stays there with
 * that day's ticks, so changing only the end or the times keeps progress; otherwise it moves to
 * the first of its days with something ahead. One counted from when it's done has no series to
 * keep in step, so it's simply on the schedule's date. Anything else starts over, as [withSchedule] does.
 *
 * The new end may already be behind the task, say "ends today" once today's is done: see [endSeries].
 */
fun Task.rescheduled(schedule: Schedule?, now: LocalDateTime): Task {
    val repeat = schedule?.repeat?.copy(anchor = schedule.date)
    val current = dueDate
    if (repeat == null || this.repeat == null || current == null || isCompleted) return withSchedule(schedule, now)

    val edited = withReminders(schedule)
    val steps = edited.steps
    if (repeat.afterDone) {
        val ticks = if (schedule.date == current) doneCount.coerceAtMost(steps - 1) else 0
        // Its times are counted as they're done, so one that went by the calendar starts at its first.
        val counted = this.repeat.afterDone
        return edited.copy(
            dueDate = schedule.date,
            repeat = repeat.copy(anchor = if (counted) this.repeat.anchor else schedule.date),
            occurrence = if (counted) occurrence else 1,
            doneCount = ticks,
            lastTickAt = lastTickAt.takeIf { ticks > 0 },
        )
    }
    val stays = repeat.matches(current)
    val day = if (stays) {
        current
    } else {
        var day = repeat.firstDate(maxOf(current, now.toLocalDate(), repeat.anchor)) ?: return withSchedule(schedule, now)
        while (!hasSomethingAhead(day, edited.times, now)) day = repeat.nextDate(day) ?: break
        day
    }
    val keepsLastDone = lastDoneDay != null && lastDoneDay < day && repeat.matches(lastDoneDay)
    return edited.copy(
        dueDate = day,
        repeat = repeat,
        occurrence = repeat.indexOf(day),
        doneCount = if (stays) doneCount.coerceAtMost(steps - 1) else 0,
        lastTickAt = lastTickAt.takeIf { stays && doneCount.coerceAtMost(steps - 1) > 0 },
        lastDoneAt = lastDoneAt.takeIf { keepsLastDone },
        lastDoneDay = lastDoneDay.takeIf { keepsLastDone },
    )
}

/** A repeat on a day its end no longer allows, after an edit moved the end behind it. */
val Task.isPastEnd: Boolean
    get() {
        val repeat = repeat ?: return false
        val day = dueDate ?: return false
        return !isCompleted && !repeat.end.allows(day, occurrence)
    }

/** Ends a repeat that is [isPastEnd]: none of its days are left. What was ticked off stays in the history. */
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

/** Ticks off once. The last tick of the day finishes it, [doneOn] another day than today if ticked from that day's page. */
fun Task.check(now: LocalDateTime, at: Instant, doneOn: LocalDate = now.toLocalDate()): Task =
    if (doneCount + 1 >= steps) finishDay(now, at, doneOn) else copy(doneCount = doneCount + 1, lastTickAt = at)

/** Takes back one tick on the current day. */
fun Task.uncheck(): Task = if (doneCount > 0 && !isCompleted) copy(doneCount = doneCount - 1) else this

/**
 * Ticks off the whole current day. A one-off task is then completed; a repeating task moves to
 * its next day, skipping days already in the past so a late tick doesn't leave a backlog. One
 * counted from when it's done comes back that long after [doneOn], whenever it was due.
 */
fun Task.finishDay(now: LocalDateTime, at: Instant, doneOn: LocalDate = now.toLocalDate()): Task {
    val day = dueDate
    if (repeat == null || day == null) return copy(doneCount = steps, lastTickAt = null, completedAt = at)
    if (repeat.afterDone) {
        val done = copy(lastTickAt = null, lastDoneAt = at, lastDoneDay = doneOn)
        val back = repeat.comesBack(doneOn)
        if (!repeat.end.allows(back, occurrence + 1)) return done.copy(doneCount = steps, completedAt = at)
        return done.copy(dueDate = back, repeat = repeat.copy(anchor = day), doneCount = 0, occurrence = occurrence + 1)
    }
    val (next, index) = nextDayFrom(now.toLocalDate())
        // The series is over.
        ?: return copy(doneCount = steps, lastTickAt = null, completedAt = at, lastDoneAt = at, lastDoneDay = day)
    return copy(dueDate = next, doneCount = 0, lastTickAt = null, occurrence = index, lastDoneAt = at, lastDoneDay = day)
}

/**
 * A repeat whose day is over, moved on to the latest of its days that has come by [today], or
 * else its next one. Null when it stays where it is:
 *
 * - A day with no ticks is over once the next one comes. Until then it's overdue, so Sunday's
 *   watering waits all week, while a missed daily task is simply on today, with yesterday missed.
 * - A day with some of its ticks is over as soon as it's gone, so the next tick counts for the new
 *   day rather than finishing the old one. Ticks made late, after it went by, are finishing it off,
 *   so then it waits for the next day too.
 * - The last day of a series stays until it's ticked off, as one-off tasks do, and so does a day
 *   counted from when the task was last done.
 */
fun Task.leaveGoneDay(today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Task? {
    val day = dueDate ?: return null
    if (repeat == null || isCompleted || day >= today) return null
    val finishingLate = lastTickAt != null && lastTickAt.atZone(zone).toLocalDate() > day
    val leftPartDone = doneCount > 0 && !finishingLate
    val next = latestDayBy(today) ?: (if (leftPartDone) nextDayFrom(today) else null) ?: return null
    return onDay(next)
}

/** The task as it will be on its next day, whatever becomes of the one it's on; null for one-off tasks and after a series' last day. */
internal fun Task.onNextDay(): Task? = dueDate?.let { nextDayFrom(it.plusDays(1)) }?.let(::onDay)

private fun Task.onDay(next: Pair<LocalDate, Int>): Task = copy(dueDate = next.first, doneCount = 0, lastTickAt = null, occurrence = next.second)

/** The latest of a repeat's days after the one it is on that has come by [today], with its number in the series, or null if none has. */
private fun Task.latestDayBy(today: LocalDate): Pair<LocalDate, Int>? {
    val repeat = repeat ?: return null
    var next = repeat.nextDate(dueDate ?: return null)
    var index = occurrence + 1
    var latest: Pair<LocalDate, Int>? = null
    while (next != null && next <= today && repeat.end.allows(next, index)) {
        latest = next to index
        next = repeat.nextDate(next)
        index++
    }
    return latest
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

/**
 * Leaves out the repeat's [day]: it's no longer one of its days, so neither done nor missed. If the
 * task is on that day it goes on to its next, dropping any ticks, and a skipped last day ends the
 * series. A day it has already moved past is only taken out of its record. One counted from when
 * it's done comes back as if it had been done.
 */
fun Task.skip(day: LocalDate, now: LocalDateTime, at: Instant): Task {
    val repeat = repeat ?: return this
    val current = dueDate ?: return this
    val today = now.toLocalDate()
    val without = repeat.copy(skipped = repeat.skipped + day)
    if (day != current || isCompleted) {
        if (repeat.afterDone || day >= current || !repeat.matches(day)) return this
        return copy(repeat = without, occurrence = without.indexOf(current))
    }
    // The next day takes over the skipped one's number in the series.
    val next = if (repeat.afterDone) {
        (repeat.comesBack(maxOf(day, today)) to occurrence).takeIf { repeat.end.allows(it.first, it.second) }
    } else {
        copy(repeat = without, occurrence = occurrence - 1).nextDayFrom(today)
    }
    val left = copy(repeat = without, doneCount = 0, lastTickAt = null)
    return if (next == null) left.copy(completedAt = at) else left.onDay(next)
}

/**
 * Puts a skipped [day] back. Unless the task has been done since, it returns to that day, or to
 * the latest that has come since then; ticks on the day it's on are kept if that's the same one.
 */
fun Task.unskip(day: LocalDate, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Task {
    val current = dueDate ?: return this
    val rule = repeat?.takeIf { day in it.skipped }?.let { it.copy(skipped = it.skipped - day) } ?: return this
    val with = copy(repeat = rule, occurrence = if (rule.afterDone) occurrence else rule.indexOf(current))
    if (day > current || (lastDoneDay != null && lastDoneDay >= day)) return with
    val back = with.copy(dueDate = day, doneCount = 0, lastTickAt = null, completedAt = null, occurrence = if (rule.afterDone) occurrence else rule.indexOf(day))
    val settled = back.leaveGoneDay(today, zone) ?: back
    return if (settled.dueDate == current && !isCompleted) with else settled
}

/** Undoes the last finished day, for tasks shown under Completed: takes back that day's last tick. */
fun Task.reopen(): Task {
    if (isCompleted) {
        // A series whose last day was skipped gets that day back.
        val whole = repeat?.let { repeat -> dueDate?.let { repeat.copy(skipped = repeat.skipped - it) } }
        return copy(repeat = whole, completedAt = null, doneCount = steps - 1, lastTickAt = null, lastDoneAt = null, lastDoneDay = null)
    }
    val day = lastDoneDay ?: return this
    return copy(
        dueDate = if (repeat?.afterDone == true) repeat.anchor else day,
        doneCount = steps - 1,
        lastTickAt = null,
        occurrence = (occurrence - 1).coerceAtLeast(1),
        lastDoneAt = null,
        lastDoneDay = null,
    )
}

/**
 * The days this task falls on, from the day it is currently on up to [until]: just its due day
 * for a one-off task or one counted from when it's done, every day of the series for any other
 * repeating one. Used to show tasks on future days.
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
 * Whether [day], already gone, was one of the task's days: the due day of a one-off task, or one
 * counted from when it's done, while it's still open, or a repeat's day from when the task was made
 * up to the day it's on now (its last day, once the series is over). A repeat started before the day
 * it was made, to catch up on what was done before it was added, counts from its start instead.
 * Whether it was ticked off then is the history's to say.
 */
fun Task.wasDueOn(day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Boolean {
    val current = dueDate ?: return false
    val repeat = repeat?.takeUnless { it.afterDone } ?: return !isCompleted && day == current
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
