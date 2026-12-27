package dev.freeranger.range.tasks.reminders

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.freeranger.range.tasks.TasksApplication
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

/** Shows a task's notification when its alarm fires, and handles the notification's Mark done and Snooze buttons. */
class ReminderReceiver : BroadcastReceiver() {
    /** The day and time (null for all-day tasks) a reminder is for. */
    data class Moment(val date: LocalDate, val time: LocalTime?)

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1)
        if (taskId < 0) return
        val container = (context.applicationContext as TasksApplication).container
        val pending = goAsync()
        container.scope.launch {
            try {
                when (intent.action) {
                    ACTION_REMIND -> {
                        // A reminder for a repeat's next day can come before the app has moved it there.
                        container.repository.leaveGoneDays()
                        container.repository.remind(taskId)
                    }
                    ACTION_COMPLETE -> intent.date()?.let { container.repository.completeFromReminder(taskId, it) }
                    ACTION_SNOOZE -> intent.date()?.let { container.repository.snooze(taskId, it, intent.time()) }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REMIND = "dev.freeranger.range.tasks.REMIND"
        const val ACTION_COMPLETE = "dev.freeranger.range.tasks.COMPLETE"
        const val ACTION_SNOOZE = "dev.freeranger.range.tasks.SNOOZE"
        const val EXTRA_TASK_ID = "taskId"
        private const val EXTRA_DATE = "date"
        private const val EXTRA_TIME = "time"

        /** What the notification's Mark done button sends: a tick for the day the reminder was about. */
        fun complete(context: Context, taskId: Long, date: LocalDate): Intent =
            Intent(context, ReminderReceiver::class.java)
                .setAction(ACTION_COMPLETE)
                .putExtra(EXTRA_TASK_ID, taskId)
                .putExtra(EXTRA_DATE, date.toEpochDay())

        /** What the notification's Snooze button sends: the same reminder again, in a while. */
        fun snooze(context: Context, taskId: Long, moment: Moment): Intent =
            Intent(context, ReminderReceiver::class.java)
                .setAction(ACTION_SNOOZE)
                .putExtra(EXTRA_TASK_ID, taskId)
                .putExtra(EXTRA_DATE, moment.date.toEpochDay())
                .putExtra(EXTRA_TIME, moment.time?.toString())

        private fun Intent.time(): LocalTime? = getStringExtra(EXTRA_TIME)?.let(LocalTime::parse)

        private fun Intent.date(): LocalDate? = if (hasExtra(EXTRA_DATE)) LocalDate.ofEpochDay(getLongExtra(EXTRA_DATE, 0)) else null
    }
}

/** Shows what came due while the phone was off and puts every alarm back, after a reboot, an app update, or a clock or time zone change. */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED) return
        val container = (context.applicationContext as TasksApplication).container
        val pending = goAsync()
        container.scope.launch {
            try {
                container.repository.catchUpReminders()
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val HANDLED = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}
