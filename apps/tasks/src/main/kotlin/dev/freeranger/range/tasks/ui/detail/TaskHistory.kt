package dev.freeranger.range.tasks.ui.detail

import dev.freeranger.range.tasks.data.Completion
import dev.freeranger.range.tasks.data.Repeat
import dev.freeranger.range.tasks.data.RepeatUnit
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.data.occursOn
import dev.freeranger.range.tasks.data.wasDueOn
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** How one of a repeating task's days went, as its page's calendar shows it. */
sealed interface DayMark {
    /** Every tick done. */
    data class Done(val steps: Int) : DayMark

    /** Some of the day's ticks: a gone day that went by part done, or today so far. */
    data class Part(val ticks: Int, val steps: Int) : DayMark

    /** Gone, and nothing ticked off for it. */
    data object Missed : DayMark

    /** Left out by hand, so it counts neither way. */
    data object Skipped : DayMark

    /** Today or a later day of the task, nothing ticked yet. */
    data object Due : DayMark
}

/** What a streak counts: a weekly task done three times running has gone three weeks, not three days. */
enum class StreakUnit { Day, Week, Month, Year, Time }

val Repeat.streakUnit: StreakUnit
    get() = when {
        every != 1 -> StreakUnit.Time
        unit == RepeatUnit.Day -> StreakUnit.Day
        unit == RepeatUnit.Week -> if (weekdays.size <= 1) StreakUnit.Week else StreakUnit.Time
        unit == RepeatUnit.Month -> StreakUnit.Month
        else -> StreakUnit.Year
    }

/**
 * What a stretch of days added up to: [done] of [days] finished, [partDone] gone by with only some
 * ticks and [missed] with none. [days] counts the gone days, and today and later ones once finished,
 * but not those [skipped].
 */
data class PeriodTotals(val done: Int, val days: Int, val partDone: Int, val missed: Int, val skipped: Int = 0) {
    /** The share of [days] finished, in whole percent, or null with no days yet. */
    val percent: Int? get() = if (days == 0) null else (done * 100 + days / 2) / days
}

/**
 * A repeating task's record, from its history of finished and part-done days and the task as it
 * is now: how each day went, the [streak] of finished days up to now and the [best] one.
 * A part-done or missed day ends a streak, a skipped one doesn't; today, or a later day done early,
 * only adds to one once it's finished. A task counted from when it's done never misses a day, so
 * instead of streaks its record is when it was [lastDone], how many [times] and how far [apart].
 */
class TaskHistory(
    private val task: Task,
    completions: List<Completion>,
    private val today: LocalDate,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    // A finished row wins if a day somehow has two.
    private val byDay: Map<LocalDate, Completion> = completions
        .groupBy { it.day }
        .mapValues { (_, rows) -> rows.maxBy { if (it.isFinished) Int.MAX_VALUE else it.ticks } }

    /** The first day with anything to show: the day its repeat started, or its earliest history if older. */
    val first: LocalDate = listOfNotNull(task.repeat?.anchor ?: task.createdAt.atZone(zone).toLocalDate(), byDay.keys.minOrNull()).min()

    val streak: Int
    val best: Int

    /** Whether a day has gone by or been finished yet, so there's a record to speak of. */
    val hasRecord: Boolean

    /** How many days it was finished on. */
    val times: Int
    val lastDone: LocalDate?

    /** Days between one time and the next, on average, or null until it's been done twice. */
    val apart: Int?

    init {
        var count = 0
        var firstDone: LocalDate? = null
        var latestDone: LocalDate? = null
        var run = 0
        var longest = 0
        var record = false
        var day = first
        val end = maxOf(today, byDay.keys.maxOrNull() ?: today)
        while (day <= end) {
            val mark = mark(day)
            if (mark is DayMark.Done || (day < today && (mark is DayMark.Part || mark == DayMark.Missed))) record = true
            when (mark) {
                is DayMark.Done -> {
                    count++
                    firstDone = firstDone ?: day
                    latestDone = day
                    run++
                    longest = maxOf(longest, run)
                }
                is DayMark.Part, DayMark.Missed -> if (day < today) run = 0
                DayMark.Skipped, DayMark.Due, null -> Unit
            }
            day = day.plusDays(1)
        }
        streak = run
        best = longest
        hasRecord = record
        times = count
        lastDone = latestDone
        apart = if (count < 2) null else (ChronoUnit.DAYS.between(firstDone, latestDone).toDouble() / (count - 1)).roundToInt()
    }

    /** How [day] went, or null if it isn't one of the task's days. */
    fun mark(day: LocalDate): DayMark? {
        byDay[day]?.let { return if (it.isFinished) DayMark.Done(it.steps) else DayMark.Part(it.ticks, it.steps) }
        val open = !task.isCompleted
        return when {
            task.repeat != null && day in task.repeat.skipped -> DayMark.Skipped
            day < today -> when {
                !task.wasDueOn(day, zone) -> null
                // It waits until it's done, however late.
                task.repeat?.afterDone == true -> DayMark.Due
                else -> DayMark.Missed
            }
            day == today && open && task.dueDate == today && task.doneCount > 0 -> DayMark.Part(task.doneCount, task.steps)
            open && task.occursOn(day) -> DayMark.Due
            else -> null
        }
    }

    /** How the last [count] of the task's days went, oldest first, ending with today's or the latest done early. */
    fun recent(count: Int): List<DayMark> {
        val marks = ArrayDeque<DayMark>()
        var day = maxOf(today, byDay.keys.maxOrNull() ?: today)
        while (day >= first && marks.size < count) {
            mark(day)?.takeIf { it != DayMark.Skipped && (day <= today || it is DayMark.Done) }?.let(marks::addFirst)
            day = day.minusDays(1)
        }
        return marks
    }

    /** The gone days from [from] to [until], both included, and today and later ones once finished. */
    fun totals(from: LocalDate, until: LocalDate): PeriodTotals {
        var done = 0
        var partDone = 0
        var missed = 0
        var skipped = 0
        var day = from
        while (day <= until) {
            when (mark(day)) {
                is DayMark.Done -> done++
                is DayMark.Part -> if (day < today) partDone++
                DayMark.Missed -> missed++
                DayMark.Skipped -> skipped++
                DayMark.Due, null -> Unit
            }
            day = day.plusDays(1)
        }
        return PeriodTotals(done, done + partDone + missed, partDone, missed, skipped)
    }
}
