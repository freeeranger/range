package dev.freeranger.range.tasks.data

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import java.time.Instant
import java.time.LocalDate

/**
 * One day of a task's history: a one-off task ticked off, a whole day of a repeating one, or a
 * repeat's day that went by [part done][isFinished]. A history log, not a task: a repeating task
 * stays one row that moves from day to day, and this only remembers how each day went, so each
 * day can list what was ticked off on it and a task's page can show its record.
 */
@Entity(
    tableName = "completions",
    foreignKeys = [ForeignKey(entity = Task::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("taskId")],
)
data class Completion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    /**
     * The day it counts for: the day a repeat's tick was for, even when ticked off late or from a
     * past day, and the day a one-off task was ticked off, which can be later than it was due.
     */
    val day: LocalDate,
    /**
     * Matches the task's [Task.completedAt] or [Task.lastDoneAt] from that tick, so undoing it can find
     * this row. For a part-done day, when the task moved on from it.
     */
    val at: Instant,
    /** How many ticks the day needed: the task's [Task.steps] then, kept as they were if its times change later. */
    @ColumnInfo(defaultValue = "1") val steps: Int = 1,
    /** How many of [steps] were ticked off: all of them for a finished day, fewer for a part-done one. */
    @ColumnInfo(defaultValue = "1") val ticks: Int = steps,
) {
    /** Every tick done. A part-done day still counts as missed, and can be ticked off later from its page. */
    val isFinished: Boolean get() = ticks >= steps
}
