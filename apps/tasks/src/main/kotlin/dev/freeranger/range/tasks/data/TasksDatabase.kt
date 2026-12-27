package dev.freeranger.range.tasks.data

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.ColumnTypeConverter
import androidx.room3.ColumnTypeConverters
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.DeleteColumn
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.Update
import androidx.room3.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Dao
abstract class TaskDao {
    @Query("SELECT * FROM tasks")
    abstract fun observeAll(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    abstract fun observe(id: Long): Flow<Task?>

    @Query("SELECT * FROM tasks WHERE id = :id")
    abstract suspend fun get(id: Long): Task?

    @Query("SELECT * FROM tasks WHERE completedAt IS NULL AND dueDate IS NOT NULL")
    abstract suspend fun openWithDueDate(): List<Task>

    @Insert
    abstract suspend fun insert(task: Task): Long

    @Update
    abstract suspend fun update(task: Task)

    /** Also removes the task's history, through the foreign key. */
    @Query("DELETE FROM tasks WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Query("SELECT * FROM completions")
    abstract fun observeCompletions(): Flow<List<Completion>>

    @Query("SELECT * FROM tasks")
    abstract suspend fun allTasks(): List<Task>

    @Query("SELECT * FROM completions")
    abstract suspend fun allCompletions(): List<Completion>

    @Query("SELECT * FROM completions WHERE taskId = :taskId")
    abstract suspend fun completionsOf(taskId: Long): List<Completion>

    @Query("SELECT * FROM completions WHERE taskId = :taskId")
    abstract fun observeCompletionsOf(taskId: Long): Flow<List<Completion>>

    @Insert
    abstract suspend fun insertTasks(tasks: List<Task>)

    @Insert
    abstract suspend fun insertCompletions(completions: List<Completion>)

    @Query("DELETE FROM tasks")
    abstract suspend fun clearTasks()

    @Query("DELETE FROM completions")
    abstract suspend fun clearCompletions()

    /** Puts a deleted task back with its history, ids and all. */
    @Transaction
    open suspend fun insert(task: Task, history: List<Completion>) {
        insert(task)
        insertCompletions(history)
    }

    /** Replaces everything with [backup], all or nothing. */
    @Transaction
    open suspend fun replaceAll(backup: Backup) {
        clearCompletions()
        clearTasks()
        insertTasks(backup.tasks)
        insertCompletions(backup.completions)
    }

    @Insert
    abstract suspend fun insertCompletion(completion: Completion): Long

    @Query("DELETE FROM completions WHERE taskId = :taskId AND at = :at")
    abstract suspend fun deleteCompletion(taskId: Long, at: Instant)

    @Query("DELETE FROM completions WHERE id = :id")
    abstract suspend fun deleteCompletion(id: Long)

    @Query("UPDATE completions SET day = :day WHERE id = :id")
    abstract suspend fun moveCompletion(id: Long, day: LocalDate)

    @Query("UPDATE completions SET ticks = :ticks WHERE id = :id")
    abstract suspend fun setTicks(id: Long, ticks: Int)

    /** Saves a task together with a day of its history that now has fewer [ticks], or is gone with none left. */
    @Transaction
    open suspend fun update(task: Task, completion: Completion, ticks: Int) {
        update(task)
        if (ticks > 0) setTicks(completion.id, ticks) else deleteCompletion(completion.id)
    }

    /** Saves a task together with the change to its history, so the two never disagree. */
    @Transaction
    open suspend fun update(task: Task, finished: Completion?, undone: Instant?) {
        update(task)
        if (undone != null) deleteCompletion(task.id, undone)
        if (finished != null) insertCompletion(finished)
    }
}

@Database(
    entities = [Task::class, Completion::class],
    version = 6,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2, spec = TasksDatabase.OneRowPerSeries::class),
        AutoMigration(from = 2, to = 3, spec = TasksDatabase.TimesAreReminders::class),
        AutoMigration(from = 3, to = 4, spec = TasksDatabase.CompletionHistory::class),
        AutoMigration(from = 4, to = 5, spec = TasksDatabase.PartDoneDays::class),
        // v6: several reminders for one tick, and tasks that don't remind. New columns, off by default.
        AutoMigration(from = 5, to = 6),
    ],
)
@ColumnTypeConverters(Converters::class)
abstract class TasksDatabase : RoomDatabase() {
    abstract fun tasks(): TaskDao

    /** v2: a repeating task stays one row and records which of its day's times are done, instead of a row per time. */
    @DeleteColumn(tableName = "tasks", columnName = "dueTime")
    class OneRowPerSeries : AutoMigrationSpec

    /**
     * v3: a task's times are reminders and progress is a count of ticks, not a list of ticked times.
     * Today's ticks on tasks with several times start over once.
     */
    @DeleteColumn(tableName = "tasks", columnName = "doneTimes")
    class TimesAreReminders : AutoMigrationSpec

    /**
     * v4: a history of finished days, so each day can list what was ticked off on it. Filled from
     * what tasks already remember: when one-off tasks were completed and each repeating task's
     * last finished day. Earlier days of repeating tasks were never stored.
     */
    class CompletionHistory : AutoMigrationSpec {
        override suspend fun onPostMigrate(connection: SQLiteConnection) {
            val finished = mutableListOf<Pair<Long, Long>>()
            connection.prepare("SELECT id, completedAt, lastDoneAt FROM tasks").use {
                while (it.step()) {
                    val id = it.getLong(0)
                    listOf(1, 2).filterNot(it::isNull).map(it::getLong).distinct().forEach { at -> finished += id to at }
                }
            }
            val zone = ZoneId.systemDefault()
            connection.prepare("INSERT INTO completions (taskId, day, at) VALUES (?, ?, ?)").use {
                finished.forEach { (id, at) ->
                    it.bindLong(1, id)
                    it.bindLong(2, Instant.ofEpochMilli(at).atZone(zone).toLocalDate().toEpochDay())
                    it.bindLong(3, at)
                    it.step()
                    it.reset()
                }
            }
        }
    }

    /**
     * v5: the history also keeps part-done days, so each row says how many ticks its day needed and
     * got. Every row so far is a finished day, needing as many ticks as its task has times (at least one).
     * Tasks remember when their last tick was, so late ticks can be told from a day left part done.
     */
    class PartDoneDays : AutoMigrationSpec {
        override suspend fun onPostMigrate(connection: SQLiteConnection) {
            // Times are stored as "08:00,20:00": one more time than there are commas.
            connection.execSQL(
                """
                UPDATE completions SET steps = coalesce((
                    SELECT CASE WHEN times = '' THEN 1 ELSE length(times) - length(replace(times, ',', '')) + 1 END
                    FROM tasks WHERE tasks.id = completions.taskId
                ), 1)
                """.trimIndent(),
            )
            connection.execSQL("UPDATE completions SET ticks = steps")
        }
    }

    companion object {
        fun create(context: Context): TasksDatabase =
            Room.databaseBuilder(context, TasksDatabase::class.java, "tasks.db")
                .setDriver(AndroidSQLiteDriver())
                .build()
    }
}

internal object Converters {
    private val json = Json { ignoreUnknownKeys = true }

    @ColumnTypeConverter fun fromDate(value: LocalDate?): Long? = value?.toEpochDay()
    @ColumnTypeConverter fun toDate(value: Long?): LocalDate? = value?.let(LocalDate::ofEpochDay)

    @ColumnTypeConverter fun fromTime(value: LocalTime?): Int? = value?.toSecondOfDay()
    @ColumnTypeConverter fun toTime(value: Int?): LocalTime? = value?.let { LocalTime.ofSecondOfDay(it.toLong()) }

    @ColumnTypeConverter fun fromInstant(value: Instant?): Long? = value?.toEpochMilli()
    @ColumnTypeConverter fun toInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    /** Times of day as "08:00,20:00". */
    @ColumnTypeConverter fun fromTimes(value: List<LocalTime>): String = value.joinToString(",")
    @ColumnTypeConverter fun toTimes(value: String): List<LocalTime> =
        if (value.isEmpty()) emptyList() else value.split(",").map(LocalTime::parse)

    @ColumnTypeConverter fun fromRepeat(value: Repeat?): String? = value?.let { json.encodeToString(Repeat.serializer(), it) }
    @ColumnTypeConverter fun toRepeat(value: String?): Repeat? = value?.let { json.decodeFromString(Repeat.serializer(), it) }
}
