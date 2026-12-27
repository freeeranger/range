package dev.freeranger.range.tasks.data

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * A task. A repeating task is a single row that moves from day to day: [dueDate] is the day it
 * is currently on. A task with several [times] is done that many times a day, unless they all
 * remind about one tick ([tickOnce]); [doneCount] counts how many are ticked off. The times
 * themselves are only when reminders fire.
 */
@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val details: String = "",
    /** The day the task is due, or, for a repeating task, the day it is currently on. Null for undated tasks. */
    val dueDate: LocalDate? = null,
    /** Reminder times on [dueDate], sorted. Empty for all-day tasks. */
    val times: List<LocalTime> = emptyList(),
    /** Several [times] remind about the same one tick, instead of each being a tick of its own. */
    @ColumnInfo(defaultValue = "0") val tickOnce: Boolean = false,
    /** Whether a task with a day reminds at all: at its [times], or without any at the time picked in Settings. */
    @ColumnInfo(defaultValue = "1") val remind: Boolean = true,
    /** How many of the day's [steps] are ticked off. */
    @ColumnInfo(defaultValue = "0") val doneCount: Int = 0,
    /**
     * When the latest of [doneCount]'s ticks was made. Ticks made after their day had gone by are
     * late ones finishing it off, so that day isn't left part done; null for none, or from before v5.
     */
    val lastTickAt: Instant? = null,
    val repeat: Repeat? = null,
    /** 1-based number of the day a repeating task is on, for repeats that end after a number of times. */
    val occurrence: Int = 1,
    /** Set when the task is finished for good: a one-off task ticked off, or a repeat's last day. */
    val completedAt: Instant? = null,
    /** When a repeating task last had a whole day ticked off, so "done for today" can be shown and undone. */
    val lastDoneAt: Instant? = null,
    /** The day that was ticked off at [lastDoneAt]. Undo moves the task back to it. */
    val lastDoneDay: LocalDate? = null,
    val createdAt: Instant,
) {
    val isCompleted: Boolean get() = completedAt != null

    val schedule: Schedule? get() = dueDate?.let { Schedule(it, times, repeat, tickOnce, remind) }

    /** How many times a day the task is done: once per reminder time unless [tickOnce], and at least once. */
    val steps: Int get() = if (tickOnce) 1 else times.size.coerceAtLeast(1)

    /** The reminder time for the next tick, used to order the list. */
    val nextTime: LocalTime? get() = times.getOrNull(doneCount) ?: times.lastOrNull()

    /**
     * Whether the task can be ticked off today. A repeating task's next day can be done early, like
     * Sunday's watering on Saturday, but only one a day: finishing today's doesn't let a second tap
     * get ahead on tomorrow's.
     */
    fun canCheck(today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Boolean = !isCompleted && !isDone(today, zone)

    /** When the latest finished day was ticked off, while that still stands (not reopened or undone). */
    val finishedAt: Instant? get() = listOfNotNull(completedAt, lastDoneAt).maxOrNull()

    /** Finished for good, or a repeating task whose whole day was ticked off today. Left off today's open sections. */
    fun isDone(today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (isCompleted) return true
        val doneToday = lastDoneAt?.atZone(zone)?.toLocalDate() == today
        return repeat != null && doneToday && dueDate != null && dueDate > today
    }

    /**
     * Due day passed, or the day's last time passed with ticks still missing. Earlier times
     * don't count: they say when to be reminded, not a deadline.
     */
    fun isOverdue(now: LocalDateTime): Boolean {
        if (isCompleted || dueDate == null) return false
        val today = now.toLocalDate()
        val last = times.lastOrNull()
        return dueDate < today || (dueDate == today && last != null && last < now.toLocalTime())
    }

    /**
     * Whether the reminder at [time] should still fire. The reminder at the n-th time fires only
     * while fewer than n ticks are done, so ticking off early silences the reminders it covers; with
     * [tickOnce] they all fire until the one tick.
     */
    fun wantsReminder(time: LocalTime?): Boolean {
        if (isCompleted || !remind) return false
        if (time == null || tickOnce) return doneCount == 0
        val index = times.indexOf(time)
        return index >= 0 && doneCount <= index
    }

    /** The reminders still wanted on the day the task is on: when each fires, and the time it is for (null for all-day tasks). */
    private fun reminders(allDayAt: LocalTime): List<Pair<LocalDateTime, LocalTime?>> {
        val day = dueDate ?: return emptyList()
        if (times.isEmpty()) return listOf(day.atTime(allDayAt) to null).filter { wantsReminder(null) }
        return times.filter(::wantsReminder).map { day.atTime(it) to it }
    }

    /**
     * The next moment to remind about, with the time it is for (null for all-day tasks), or null if
     * none is left. All-day tasks remind at [allDayAt]. A repeat with no reminder left on its day
     * reminds on its next one, whether or not this one gets ticked off: ignoring a day never
     * silences the days after it.
     */
    fun nextReminder(now: LocalDateTime, allDayAt: LocalTime = ALL_DAY_REMINDER): Pair<LocalDateTime, LocalTime?>? {
        if (isCompleted) return null
        val task = leaveGoneDay(now.toLocalDate()) ?: this
        return listOfNotNull(task, task.onNextDay()).firstNotNullOfOrNull { on -> on.reminders(allDayAt).firstOrNull { it.first > now } }
    }

    /** The latest reminder that came due after [since] and by [now], and is still wanted: one lost while the phone was off. */
    fun dueReminder(since: LocalDateTime, now: LocalDateTime, allDayAt: LocalTime = ALL_DAY_REMINDER): Pair<LocalDateTime, LocalTime?>? =
        reminders(allDayAt).lastOrNull { it.first > since && it.first <= now }

    companion object {
        /** All-day tasks remind in the morning, as Google Tasks does, unless another time is picked in Settings. */
        val ALL_DAY_REMINDER: LocalTime = LocalTime.of(9, 0)
    }
}

/** What the user picks in the date, reminder and repeat sheets. Serializable, so an unfinished new task survives the phone turning. */
@Serializable
data class Schedule(
    @Serializable(with = LocalDateIso::class) val date: LocalDate,
    val times: List<@Serializable(with = LocalTimeIso::class) LocalTime> = emptyList(),
    val repeat: Repeat? = null,
    /** See [Task.tickOnce]. */
    val tickOnce: Boolean = false,
    /** See [Task.remind]. */
    val remind: Boolean = true,
) {
    /** Whether a new task with this schedule will ever remind, or its only reminder has already passed. */
    fun willRemind(now: LocalDateTime, allDayAt: LocalTime): Boolean =
        Task(title = "", createdAt = Instant.EPOCH).withSchedule(this, now).nextReminder(now, allDayAt) != null
}
