package dev.freeranger.range.tasks.data

import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Keeps reminders in step with the database. Implemented with AlarmManager; faked in tests. */
interface Reminders {
    /**
     * Schedules, moves or cancels the task's next reminder to match its current state, after the
     * user changed it. Any reminder due before now is settled by that and won't be shown.
     */
    suspend fun sync(task: Task)

    /**
     * Shows the reminder that has come due since the task last synced or reminded, if it's still
     * wanted, then schedules the next. That is what an alarm going off does, and it also makes up
     * for alarms lost while the phone was off.
     */
    suspend fun remind(task: Task)

    /** Reminds again in a while about the reminder just shown, the one for [time] (null for all day) on [day]. */
    suspend fun snooze(task: Task, day: LocalDate, time: LocalTime?)

    /** Removes any notification showing. A snoozed one still comes: it was asked for, even if midnight passes. */
    fun dismiss(taskId: Long)

    /** Nothing about the task's gone [day] is worth reminding of any more, shown or snoozed. */
    fun settle(taskId: Long, day: LocalDate)

    /** Cancels the reminder, snoozed or not, and removes any notification already showing. */
    fun cancel(taskId: Long)
}

/** The only way the app changes tasks, so every change also updates its reminder. */
class TaskRepository(
    private val dao: TaskDao,
    private val reminders: Reminders,
    /** Read on every call, so a time zone change is picked up without a restart. */
    private val clock: () -> Clock = { Clock.systemDefaultZone() },
) {
    val tasks: Flow<List<Task>> = dao.observeAll()

    /** Every finished or part-done day, for listing what was ticked off on each day. */
    val completions: Flow<List<Completion>> = dao.observeCompletions()

    fun task(id: Long): Flow<Task?> = dao.observe(id)

    /** One task's finished and part-done days, for its page. */
    fun history(id: Long): Flow<List<Completion>> = dao.observeCompletionsOf(id)

    suspend fun get(id: Long): Task? = dao.get(id)

    suspend fun add(title: String, details: String = "", schedule: Schedule? = null): Long {
        val task = Task(title = title.trim(), details = details.trim(), createdAt = clock().instant())
            .withSchedule(schedule, now())
        val id = dao.insert(task)
        reminders.sync(task.copy(id = id))
        return id
    }

    /** Saves text edits. A blank title is ignored rather than leaving an untitled task behind. */
    suspend fun editText(id: Long, title: String, details: String) {
        val task = dao.get(id) ?: return
        val updated = task.copy(title = title.trim().ifEmpty { task.title }, details = details.trim())
        if (updated != task) dao.update(updated)
    }

    /**
     * Applies an edited schedule ([rescheduled]): a repeat keeps its series and progress, anything
     * else starts over. What was already ticked off stays in the history either way. A new end that
     * leaves the task no days, like "ends today" once today's is done, ends it there.
     */
    suspend fun setSchedule(id: Long, schedule: Schedule?) = change(id, history = false) {
        val updated = rescheduled(schedule, now())
        if (updated.repeat != repeat) updated.endSeries(clock().instant()) else updated
    }

    /**
     * Ticks off once (the last tick of the day finishes it) and returns the task as it was before,
     * for Undo. Does nothing more for a repeat already done today. A finished day is logged [on] the
     * day given, from a past day's page, else on the day a repeat was for or the day a one-off was done.
     */
    suspend fun check(id: Long, on: LocalDate? = null): Task? {
        // A tick from today's list is for today, never for a part-done day that has gone by.
        if (on == null) dao.get(id)?.let { leaveGoneDay(it) }
        val before = dao.get(id) ?: return null
        change(id, on = on) { if (canCheck(today(), clock().zone)) check(now(), clock().instant(), on ?: today()) else this }
        return before
    }

    /**
     * Logs a gone [day] of a repeating task as done after all, when the task has already moved past
     * it: the task stays where it is, only the history changes. Returns what was logged for Undo, or
     * null if the day wasn't one of the task's or is already logged.
     *
     * A day that went by part done is finished off. Late ticks used to be logged under the day they
     * were made: if the task's last finished day is this one but was logged under another, that row
     * is moved here instead of adding a second.
     */
    suspend fun backfill(id: Long, day: LocalDate): Backfilled? {
        val task = dao.get(id) ?: return null
        val sittingOnIt = !task.isCompleted && task.dueDate == day
        if (day >= today() || sittingOnIt || !task.wasDueOn(day, clock().zone)) return null
        reminders.settle(id, day)
        val history = dao.completionsOf(id)
        val partDone = history.firstOrNull { it.day == day && !it.isFinished }
        if (partDone != null) {
            dao.setTicks(partDone.id, partDone.steps)
            return Backfilled(partDone.copy(ticks = partDone.steps), ticksBefore = partDone.ticks)
        }
        if (history.any { it.day == day }) return null
        val misfiled = history.firstOrNull { task.lastDoneDay == day && it.at == task.lastDoneAt }
        if (misfiled != null) {
            dao.moveCompletion(misfiled.id, day)
            return Backfilled(misfiled.copy(day = day), movedFrom = misfiled.day)
        }
        val completion = Completion(taskId = id, day = day, at = clock().instant(), steps = task.steps)
        return Backfilled(completion.copy(id = dao.insertCompletion(completion)))
    }

    /** Undoes [backfill]. */
    suspend fun unbackfill(backfilled: Backfilled) {
        val id = backfilled.completion.id
        val from = backfilled.movedFrom
        val ticks = backfilled.ticksBefore
        when {
            ticks != null -> dao.setTicks(id, ticks)
            from != null -> dao.moveCompletion(id, from)
            else -> dao.deleteCompletion(id)
        }
    }

    /**
     * Moves every repeat whose day is over on to its new one ([Task.leaveGoneDay]). A day that got
     * some of its ticks is logged with them; one that got none is simply missed, which its page works
     * out for itself. Run at launch, when the day changes, and when a reminder fires, so a day's ticks
     * never spill over into the next and a missed day never holds up today's.
     */
    suspend fun leaveGoneDays() {
        dao.openWithDueDate().forEach { leaveGoneDay(it) }
    }

    private suspend fun leaveGoneDay(task: Task) {
        val day = task.dueDate ?: return
        val moved = task.leaveGoneDay(today(), clock().zone) ?: return
        val logged = Completion(taskId = task.id, day = day, at = clock().instant(), steps = task.steps, ticks = task.doneCount)
        dao.update(moved, logged.takeIf { it.ticks > 0 }, undone = null)
        reminders.dismiss(task.id)
        reminders.remind(moved)
    }

    /**
     * Skips a repeat's [day] ([Task.skip]): the one it's on, or a gone one it missed. Returns the task
     * as it was, for Undo, or null if there was nothing to skip. A day with ticks in the history has
     * something to show for itself, so it can't be skipped after the fact.
     */
    suspend fun skip(id: Long, day: LocalDate): Task? {
        val before = dao.get(id) ?: return null
        if (day != before.dueDate && dao.completionsOf(id).any { it.day == day }) return null
        val after = before.skip(day, now(), clock().instant())
        if (after == before) return null
        saveSkips(before, after, day)
        return before
    }

    /** Puts a skipped [day] back ([Task.unskip]). */
    suspend fun unskip(id: Long, day: LocalDate) {
        val before = dao.get(id) ?: return
        val after = before.unskip(day, today(), clock().zone)
        if (after != before) saveSkips(before, after, day)
    }

    /** Skipping isn't history, so nothing is logged. Reminders only change if the task is now on another day. */
    private suspend fun saveSkips(before: Task, after: Task, day: LocalDate) {
        dao.update(after)
        if (after.dueDate == before.dueDate && after.isCompleted == before.isCompleted) return reminders.settle(after.id, day)
        reminders.cancel(after.id)
        reminders.sync(after)
    }

    /** Takes back one tick on the task's current day. */
    suspend fun uncheck(id: Long) = change(id) { uncheck() }

    /** Takes a finished task back: the last tick of the day it was finished on. */
    suspend fun reopen(id: Long) = change(id) { reopen() }

    /**
     * Takes back the last tick of a finished [day], from that day's page. If it was the task's
     * latest and its next day hasn't come, the task goes back to it. An earlier day only changes in
     * the history: the task stays on the day it's on now, with that day's ticks.
     */
    suspend fun untick(id: Long, day: LocalDate) {
        val task = dao.get(id) ?: return
        val row = dao.completionsOf(id).firstOrNull { it.day == day && it.isFinished } ?: return
        if (row.at == task.finishedAt && (task.isCompleted || (task.dueDate != null && task.dueDate > today()))) return reopen(id)
        val updated = if (row.at == task.lastDoneAt && !task.isCompleted) task.copy(lastDoneAt = null, lastDoneDay = null) else task
        dao.update(updated, row, ticks = row.steps - 1)
    }

    /** Puts a task back exactly as it was, for Undo. */
    suspend fun restore(task: Task) {
        val current = dao.get(task.id) ?: return
        save(current, task)
        reminders.cancel(task.id)
        reminders.sync(task)
    }

    /**
     * The notification's Mark done button: one tick for the [date] it was about, never for another
     * day. Yesterday's, tapped after midnight, still counts for yesterday.
     */
    suspend fun completeFromReminder(id: Long, date: LocalDate) {
        if (dao.get(id)?.dueDate != date) dao.get(id)?.let { leaveGoneDay(it) }
        val task = dao.get(id) ?: return
        when {
            task.dueDate == date -> change(id) { if (canCheck(today(), clock().zone)) check(now(), clock().instant()) else this }
            task.steps == 1 -> backfill(id, date)
        }
    }

    /** The notification's Snooze button. */
    suspend fun snooze(id: Long, day: LocalDate, time: LocalTime?) {
        dao.get(id)?.let { reminders.snooze(it, day, time) }
    }

    /** Shows the task's reminder that just came due, and sets its next. */
    suspend fun remind(id: Long) {
        dao.get(id)?.let { reminders.remind(it) }
    }

    /** Deletes the task and its history, and returns both so Undo can put them back. */
    suspend fun delete(id: Long): Deleted? {
        val task = dao.get(id) ?: return null
        val history = dao.completionsOf(id)
        dao.delete(id)
        reminders.cancel(id)
        return Deleted(task, history)
    }

    /** Undoes [delete]: the task comes back with its id, its history and its reminder. */
    suspend fun restore(deleted: Deleted) {
        dao.insert(deleted.task, deleted.history)
        reminders.sync(deleted.task)
    }

    /**
     * Shows reminders that came due while the phone was off, and re-registers the rest: alarms don't
     * survive reboots, and time changes can move them. Leaves days that are over first, so their
     * tasks remind about their new day.
     */
    suspend fun catchUpReminders() {
        leaveGoneDays()
        dao.openWithDueDate().forEach { reminders.remind(it) }
    }

    /** Moves every reminder to a new time picked in Settings, or to what a backup says, without showing any that would already have been due. */
    suspend fun resetReminders() {
        dao.openWithDueDate().forEach { reminders.sync(it) }
    }

    /** Everything, as a backup file's text. */
    suspend fun exportBackup(): String = Backup(dao.allTasks(), dao.allCompletions()).encode()

    /** Replaces everything with a backup file's contents. False, and nothing changed, if it isn't a Tasks backup. */
    suspend fun importBackup(text: String): Boolean {
        val backup = Backup.decode(text) ?: return false
        val replaced = dao.allTasks().map { it.id }
        if (runCatching { dao.replaceAll(backup) }.isFailure) return false
        replaced.forEach(reminders::cancel)
        resetReminders()
        leaveGoneDays()
        return true
    }

    private suspend fun change(id: Long, history: Boolean = true, on: LocalDate? = null, transform: Task.() -> Task) {
        val task = dao.get(id) ?: return
        val updated = task.transform()
        if (updated == task) return
        if (history) save(task, updated, on) else dao.update(updated)
        // Clears a notification for a time that has just been ticked off, then sets the next reminder.
        reminders.cancel(id)
        reminders.sync(updated)
    }

    /**
     * Saves [after] and logs a newly finished day, or removes the one that was just taken back. A
     * repeat's day is logged under the day it was for, so ticking off yesterday's late still counts
     * for yesterday, or for one counted from when it's done, under that day; [on] overrides that.
     */
    private suspend fun save(before: Task, after: Task, on: LocalDate? = null) {
        val was = before.finishedAt
        val now = after.finishedAt
        val undone = was?.takeIf { now == null || now < it }
        val finished = now?.takeIf { was == null || it > was }?.let {
            val day = on ?: after.lastDoneDay.takeIf { after.repeat != null } ?: it.atZone(clock().zone).toLocalDate()
            Completion(taskId = after.id, day = day, at = it, steps = before.steps)
        }
        dao.update(after, finished, undone)
    }

    private fun now() = LocalDateTime.now(clock())

    private fun today() = LocalDate.now(clock())
}

/**
 * A day logged after the fact: a new row, one moved here [movedFrom] the day a late tick was logged
 * under, or a part-done day finished off, which had [ticksBefore].
 */
data class Backfilled(val completion: Completion, val movedFrom: LocalDate? = null, val ticksBefore: Int? = null)

/** A deleted task and its history of finished days, kept for Undo. */
data class Deleted(val task: Task, val history: List<Completion>)
