package dev.freeranger.range.tasks.ui.detail

import dev.freeranger.range.tasks.data.Completion
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.data.occursOn
import dev.freeranger.range.tasks.data.wasDueOn
import java.time.LocalDate
import java.time.ZoneId

/** How one of a repeating task's days went, as its page's calendar shows it. */
sealed interface DayMark {
    /** Every tick done. */
    data class Done(val steps: Int) : DayMark

    /** Some of the day's ticks: a gone day that went by part done, or today so far. */
    data class Part(val ticks: Int, val steps: Int) : DayMark

    /** Gone, and nothing ticked off for it. */
    data object Missed : DayMark

    /** Today or a later day of the task, nothing ticked yet. */
    data object Due : DayMark
}

/**
 * What a stretch of days added up to: [done] of [days] finished, [partDone] gone by with only some
 * ticks and [missed] with none. [days] counts the gone days, and today once it's finished.
 */
data class PeriodTotals(val done: Int, val days: Int, val partDone: Int, val missed: Int) {
    /** The share of [days] finished, in whole percent, or null with no days yet. */
    val percent: Int? get() = if (days == 0) null else (done * 100 + days / 2) / days
}

/**
 * A repeating task's record, from its history of finished and part-done days and the task as it
 * is now: how each day went, the [streak] of finished days up to today and the [best] one.
 * A part-done or missed day ends a streak; today only adds to one once it's finished.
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

    init {
        var run = 0
        var longest = 0
        var record = false
        var day = first
        while (day <= today) {
            val mark = mark(day)
            if (mark is DayMark.Done || (day < today && mark != null)) record = true
            when (mark) {
                is DayMark.Done -> {
                    run++
                    longest = maxOf(longest, run)
                }
                is DayMark.Part, DayMark.Missed -> if (day < today) run = 0
                DayMark.Due, null -> Unit
            }
            day = day.plusDays(1)
        }
        streak = run
        best = longest
        hasRecord = record
    }

    /** How [day] went, or null if it isn't one of the task's days. */
    fun mark(day: LocalDate): DayMark? {
        byDay[day]?.let { return if (it.isFinished) DayMark.Done(it.steps) else DayMark.Part(it.ticks, it.steps) }
        val open = !task.isCompleted
        return when {
            day < today -> if (task.wasDueOn(day, zone)) DayMark.Missed else null
            day == today && open && task.dueDate == today && task.doneCount > 0 -> DayMark.Part(task.doneCount, task.steps)
            open && task.occursOn(day) -> DayMark.Due
            else -> null
        }
    }

    /** The gone days from [from] to [until], both included, and today once it's finished. */
    fun totals(from: LocalDate, until: LocalDate): PeriodTotals {
        var done = 0
        var partDone = 0
        var missed = 0
        var day = from
        val end = minOf(until, today)
        while (day <= end) {
            when (mark(day)) {
                is DayMark.Done -> done++
                is DayMark.Part -> if (day < today) partDone++
                DayMark.Missed -> missed++
                DayMark.Due, null -> Unit
            }
            day = day.plusDays(1)
        }
        return PeriodTotals(done, done + partDone + missed, partDone, missed)
    }
}
