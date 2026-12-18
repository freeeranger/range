package dev.freeranger.range.tasks.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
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

    /** How a task's history was last shown, Month at first. */
    val historyView: Flow<HistoryView> = store.data.map { prefs ->
        HistoryView.entries.firstOrNull { it.name == prefs[HISTORY_VIEW] } ?: HistoryView.Month
    }

    suspend fun setHistoryView(view: HistoryView) {
        store.edit { it[HISTORY_VIEW] = view.name }
    }

    private companion object {
        /** Minutes after midnight. */
        val ALL_DAY_REMINDER = intPreferencesKey("all_day_reminder")
        val HISTORY_VIEW = stringPreferencesKey("history_view")
    }
}

/** The stretch of days a task's history shows at once. */
enum class HistoryView { Week, Month, Year }
