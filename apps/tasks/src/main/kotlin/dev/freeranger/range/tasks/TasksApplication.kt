package dev.freeranger.range.tasks

import android.app.Application
import android.content.Context
import dev.freeranger.range.tasks.data.TaskRepository
import dev.freeranger.range.tasks.data.TasksDatabase
import dev.freeranger.range.tasks.data.TasksPreferences
import dev.freeranger.range.tasks.data.UndoStack
import dev.freeranger.range.tasks.reminders.AlarmReminders
import dev.freeranger.range.tasks.reminders.TaskNotifications
import dev.freeranger.range.ui.settings.RangeAppearanceStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import dev.freeranger.range.ui.update.RangeUpdates
import dev.freeranger.range.ui.theme.RangeAccents

/** Everything that lives as long as the app. Built by hand: the app is small enough not to need a DI framework. */
class AppContainer(context: Context) {
    /** For work that must outlive a screen: saving on exit, handling notification buttons. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val appearance = RangeAppearanceStore(context)
    val preferences = TasksPreferences(context)
    val repository = TaskRepository(
        dao = TasksDatabase.create(context).tasks(),
        reminders = AlarmReminders(context, allDayAt = { preferences.allDayReminder.first() }, snoozeFor = { preferences.snooze.first() }),
    )
    val undo = UndoStack(repository)
}

class TasksApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // Checks GitHub for updates in GitHub builds; does nothing in F-Droid builds.
        RangeUpdates.start(this, app = "tasks", accent = RangeAccents.Tasks)
        container = AppContainer(this)
        TaskNotifications.createChannel(this)
        // Cheap, and makes up for any alarm the system dropped while the app wasn't running.
        container.scope.launch { container.repository.catchUpReminders() }
    }
}
