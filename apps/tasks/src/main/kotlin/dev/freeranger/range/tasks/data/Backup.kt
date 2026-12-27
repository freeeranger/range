package dev.freeranger.range.tasks.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * Everything Tasks keeps, as one file the user saves wherever they like and restores from. Kept
 * apart from the Room entities, so the file's shape only changes on purpose: [FORMAT] goes up when it does.
 */
data class Backup(val tasks: List<Task>, val completions: List<Completion>) {
    fun encode(): String = json.encodeToString(
        BackupFile.serializer(),
        BackupFile(
            format = FORMAT,
            tasks = tasks.map {
                BackupFile.TaskRow(
                    id = it.id,
                    title = it.title,
                    details = it.details,
                    dueDate = it.dueDate?.toString(),
                    times = it.times.map(LocalTime::toString),
                    tickOnce = it.tickOnce,
                    remind = it.remind,
                    doneCount = it.doneCount,
                    lastTickAt = it.lastTickAt?.toEpochMilli(),
                    repeat = it.repeat,
                    occurrence = it.occurrence,
                    completedAt = it.completedAt?.toEpochMilli(),
                    lastDoneAt = it.lastDoneAt?.toEpochMilli(),
                    lastDoneDay = it.lastDoneDay?.toString(),
                    createdAt = it.createdAt.toEpochMilli(),
                )
            },
            completions = completions.map {
                BackupFile.CompletionRow(it.id, it.taskId, it.day.toString(), it.at.toEpochMilli(), steps = it.steps, ticks = it.ticks)
            },
        ),
    )

    companion object {
        /**
         * 2: history rows say how many ticks their day needed and got, so part-done days come along; tasks say when their last tick was.
         * 3: tasks say whether their times share one tick, and whether they remind; repeats can go by a
         * month's weekday or by when they were last done, and know their skipped days.
         */
        const val FORMAT = 3
        private val json = Json { ignoreUnknownKeys = true }

        /** Reads a backup file, or returns null if it isn't one this version understands. */
        fun decode(text: String): Backup? = runCatching {
            val file = json.decodeFromString(BackupFile.serializer(), text)
            require(file.format in 1..FORMAT)
            val tasks = file.tasks.map {
                Task(
                    id = it.id,
                    title = it.title,
                    details = it.details,
                    dueDate = it.dueDate?.let(LocalDate::parse),
                    times = it.times.map(LocalTime::parse).sorted(),
                    tickOnce = it.tickOnce,
                    remind = it.remind,
                    doneCount = it.doneCount,
                    lastTickAt = it.lastTickAt?.let(Instant::ofEpochMilli),
                    repeat = it.repeat,
                    occurrence = it.occurrence,
                    completedAt = it.completedAt?.let(Instant::ofEpochMilli),
                    lastDoneAt = it.lastDoneAt?.let(Instant::ofEpochMilli),
                    lastDoneDay = it.lastDoneDay?.let(LocalDate::parse),
                    createdAt = Instant.ofEpochMilli(it.createdAt),
                )
            }
            // Format 1 only had finished days, as many ticks as the task has times.
            val steps = tasks.associate { it.id to it.steps }
            Backup(
                tasks = tasks,
                completions = file.completions.map {
                    val needed = it.steps ?: steps[it.taskId] ?: 1
                    Completion(it.id, it.taskId, LocalDate.parse(it.day), Instant.ofEpochMilli(it.at), steps = needed, ticks = it.ticks ?: needed)
                },
            )
        }.getOrNull()
    }
}

/** The backup file's JSON. Days are ISO dates, times "08:00", moments milliseconds since 1970. */
@Serializable
private data class BackupFile(
    val format: Int,
    val tasks: List<TaskRow>,
    val completions: List<CompletionRow> = emptyList(),
) {
    @Serializable
    data class TaskRow(
        val id: Long,
        val title: String,
        val details: String,
        val dueDate: String?,
        val times: List<String>,
        /** Came with format 3, as did [remind]. */
        val tickOnce: Boolean = false,
        val remind: Boolean = true,
        val doneCount: Int,
        /** Came with format 2. */
        val lastTickAt: Long? = null,
        /** The repeat rule as the database already stores it, a JSON shape that only grows. */
        val repeat: Repeat?,
        val occurrence: Int,
        val completedAt: Long?,
        val lastDoneAt: Long?,
        val lastDoneDay: String?,
        val createdAt: Long,
    )

    /** [steps] and [ticks] came with format 2. */
    @Serializable
    data class CompletionRow(
        val id: Long,
        val taskId: Long,
        val day: String,
        val at: Long,
        val steps: Int? = null,
        val ticks: Int? = null,
    )
}
