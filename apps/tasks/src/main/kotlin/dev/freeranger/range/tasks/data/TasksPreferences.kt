package dev.freeranger.range.tasks.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Duration
import java.time.LocalTime

private val Context.tasksSettings by preferencesDataStore(name = "tasks_settings")

/** Tasks' own settings, saved on the phone. */
class TasksPreferences(context: Context) {
    private val store = context.applicationContext.tasksSettings

    /** When a task with a day but no time reminds: [Task.ALL_DAY_REMINDER] unless the user picks another. */
    val allDayReminder: Flow<LocalTime> = store.data.map { prefs ->
        prefs[ALL_DAY_REMINDER]?.let { LocalTime.ofSecondOfDay(it * 60L) } ?: Task.ALL_DAY_REMINDER
    }

    suspend fun setAllDayReminder(time: LocalTime) {
        store.edit { it[ALL_DAY_REMINDER] = time.hour * 60 + time.minute }
    }

    /** How long the Snooze button on a reminder puts it off. */
    val snooze: Flow<Duration> = store.data.map { prefs -> prefs[SNOOZE]?.let { Duration.ofMinutes(it.toLong()) } ?: DEFAULT_SNOOZE }

    suspend fun setSnooze(duration: Duration) {
        store.edit { it[SNOOZE] = duration.toMinutes().toInt() }
    }

    companion object {
        /** What Settings offers to snooze for. */
        val SNOOZES: List<Duration> = listOf(10L, 30L, 60L, 180L).map(Duration::ofMinutes)
        val DEFAULT_SNOOZE: Duration = Duration.ofHours(1)

        /** Minutes after midnight. */
        private val ALL_DAY_REMINDER = intPreferencesKey("all_day_reminder")

        /** Minutes. */
        private val SNOOZE = intPreferencesKey("snooze")
    }
}
