package dev.freeranger.range.tasks.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import dev.freeranger.range.tasks.data.Reminders
import dev.freeranger.range.tasks.data.Task
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * One exact alarm per task, keyed by task id, so rescheduling replaces it. Each alarm is for
 * the task's next pending time; when it fires, the receiver shows it and schedules the one after.
 *
 * Alarms are lost while the phone is off, so each task also remembers up to when its reminders
 * are settled: shown, or passed before the user last changed it. Whatever came due since then is
 * shown as soon as the app runs again. An alarm that fires goes the same way, so a reminder is
 * shown once whether the alarm or the catching up gets to it first. A snoozed reminder is kept the
 * same way, so it survives a restart too, and the task's alarm goes off for whichever comes first.
 */
class AlarmReminders(
    private val context: Context,
    /** When all-day tasks remind, from Settings. */
    private val allDayAt: suspend () -> LocalTime,
    /** How long Snooze lasts, from Settings. */
    private val snoozeFor: suspend () -> Duration,
    private val clock: () -> Clock = { Clock.systemDefaultZone() },
) : Reminders {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val settled = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    private val lock = Mutex()

    override suspend fun sync(task: Task) = lock.withLock { settleAndSchedule(task, clock()) }

    override suspend fun remind(task: Task) = lock.withLock {
        val clock = clock()
        val due = settledUntil(task.id)?.let { since ->
            task.dueReminder(LocalDateTime.ofInstant(since, clock.zone), LocalDateTime.now(clock), allDayAt())
        }?.let { (at, time) -> ReminderReceiver.Moment(at.toLocalDate(), time) }
        val snoozed = snoozed(task.id)?.takeIf { it.until <= clock.millis() }
        if (snoozed != null) settled.edit(commit = true) { remove(snoozeKey(task.id)) }
        // Of two at once, the one of its own is the later, and there's room for one notification a task.
        (due ?: snoozed?.moment?.takeIf(task::stillWants))?.let { moment ->
            settled.edit(commit = true) { putLong(shownKey(task.id), moment.date.toEpochDay()) }
            TaskNotifications.show(context, task, moment, snoozeFor())
        }
        settleAndSchedule(task, clock)
    }

    override suspend fun snooze(task: Task, day: LocalDate, time: LocalTime?) = lock.withLock {
        val clock = clock()
        val snooze = Snooze(clock.millis() + snoozeFor().toMillis(), ReminderReceiver.Moment(day, time))
        settled.edit(commit = true) { putString(snoozeKey(task.id), snooze.encode()) }
        dismiss(task.id)
        settleAndSchedule(task, clock)
    }

    override fun dismiss(taskId: Long) = TaskNotifications.cancel(context, taskId)

    override fun settle(taskId: Long, day: LocalDate) {
        // Its alarm may still go off, and finds nothing to say.
        if (snoozed(taskId)?.moment?.date == day) settled.edit(commit = true) { remove(snoozeKey(taskId)) }
        if (settled.getLong(shownKey(taskId), Long.MIN_VALUE) == day.toEpochDay()) dismiss(taskId)
    }

    override fun cancel(taskId: Long) {
        alarms.cancel(alarmIntent(taskId))
        settled.edit(commit = true) { remove(snoozeKey(taskId)) }
        dismiss(taskId)
    }

    private fun snoozed(taskId: Long): Snooze? = settled.getString(snoozeKey(taskId), null)?.let(Snooze::decode)

    /** Null for a task not seen before, as after updating from a version that didn't keep track: nothing of it is shown late. */
    private fun settledUntil(taskId: Long): Instant? =
        settled.getLong(taskId.toString(), -1).takeIf { it >= 0 }?.let(Instant::ofEpochMilli)

    private suspend fun settleAndSchedule(task: Task, clock: Clock) {
        settled.edit(commit = true) { putLong(task.id.toString(), clock.millis()) }
        val intent = alarmIntent(task.id)
        val next = task.nextReminder(LocalDateTime.now(clock), allDayAt())?.first?.atZone(clock.zone)?.toInstant()?.toEpochMilli()
        val millis = listOfNotNull(next, snoozed(task.id)?.until).minOrNull()
        if (millis == null) {
            alarms.cancel(intent)
            return
        }
        // Exact alarms come from USE_EXACT_ALARM, granted at install. The inexact fallback
        // only matters if a future Android version takes that away.
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent)
        }
    }

    private fun alarmIntent(taskId: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        taskId.toInt(),
        Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_REMIND)
            .putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/** A reminder put off [until] then, in milliseconds since 1970, and the [moment] it's still about. */
private data class Snooze(val until: Long, val moment: ReminderReceiver.Moment) {
    fun encode(): String = listOf(until, moment.date, moment.time ?: "").joinToString("|")

    companion object {
        fun decode(text: String): Snooze {
            val (until, date, time) = text.split("|")
            return Snooze(until.toLong(), ReminderReceiver.Moment(LocalDate.parse(date), time.takeIf { it.isNotEmpty() }?.let(LocalTime::parse)))
        }
    }
}

private fun snoozeKey(taskId: Long) = "snoozed-$taskId"

/** The day the last notification shown was about. */
private fun shownKey(taskId: Long) = "shown-$taskId"

/** Whether a snoozed reminder is still worth showing. One for a day the repeat has since left is: ticking, skipping or deleting would have cancelled it. */
private fun Task.stillWants(moment: ReminderReceiver.Moment): Boolean =
    !isCompleted && remind && (dueDate != moment.date || wantsReminder(moment.time))
