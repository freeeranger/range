package dev.freeranger.range.tasks.ui.list

import dev.freeranger.range.tasks.data.Completion
import dev.freeranger.range.tasks.data.RepeatUnit
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.tasks.data.days
import dev.freeranger.range.tasks.data.leaveGoneDay
import dev.freeranger.range.tasks.data.occursOn
import dev.freeranger.range.tasks.data.wasDueOn
import java.time.LocalDate
import java.time.LocalTime

/**
 * What the list shows for one day. Today has every section, and is the only day with the undated
 * tasks, so other days show just what belongs to them. A later day lists what falls on it,
 * including each repeat of a repeating task, and what was already done for it early. An earlier
 * day lists what was ticked off on it, and what was due then but [missed], which can still be
 * ticked off for that day; a day that went by part done is missed too, with its ticks in [missedTicks].
 * Every day lists the repeats [skipped] on it, so that can be taken back.
 */
data class DayView(
    val missed: List<Task> = emptyList(),
    /** Ticks a missed task got that day, for those that went by part done. */
    val missedTicks: Map<Long, Int> = emptyMap(),
    val overdue: List<Task> = emptyList(),
    val due: List<Task> = emptyList(),
    val anytime: List<Task> = emptyList(),
    val completed: List<Task> = emptyList(),
    val skipped: List<Task> = emptyList(),
) {
    val hasOpenTasks: Boolean get() = overdue.isNotEmpty() || due.isNotEmpty() || anytime.isNotEmpty()
}

fun dayView(stored: List<Task>, completions: List<Completion>, day: LocalDate, today: LocalDate): DayView {
    // A repeat whose day is over shows on its new one at once, before the database has moved it there.
    val tasks = stored.map { it.leaveGoneDay(today) ?: it }
    return sections(tasks, completions, day, today).copy(skipped = tasks.filter { it.repeat != null && day in it.repeat.skipped }.sortedBy { it.createdAt })
}

private fun sections(tasks: List<Task>, completions: List<Completion>, day: LocalDate, today: LocalDate): DayView {
    if (day > today) {
        return DayView(
            due = tasks.filter { it.occursOn(day) }.sortedWith(timeOrder),
            completed = completedOn(day, tasks, completions),
        )
    }
    if (day < today) {
        val partDone = completions.filter { it.day == day && !it.isFinished }.associate { it.taskId to it.ticks }
        return DayView(missed = missedOn(day, tasks, completions), missedTicks = partDone, completed = completedOn(day, tasks, completions))
    }

    val open = tasks.filterNot { it.isDone(today) }
    val view = DayView(
        overdue = open.filter { it.dueDate != null && it.dueDate < today }.sortedWith(dueOrder),
        due = open.filter { it.dueDate == today }.sortedWith(timeOrder),
        anytime = open.filter { it.dueDate == null }.sortedBy { it.createdAt },
    )
    // A late tick on yesterday's repeat leaves today's still open: it's listed there, not twice.
    val listed = (view.overdue + view.due + view.anytime).mapTo(HashSet()) { it.id }
    return view.copy(completed = completedOn(day, tasks, completions).filterNot { it.id in listed })
}

/** What was ticked off on [day], latest first; a task finished twice that day is listed once. */
private fun completedOn(day: LocalDate, tasks: List<Task>, completions: List<Completion>): List<Task> {
    val byId = tasks.associateBy { it.id }
    return completions.filter { it.day == day && it.isFinished }
        .sortedByDescending { it.at }
        .distinctBy { it.taskId }
        .mapNotNull { byId[it.taskId] }
}

/** What fell on [day], already gone, and wasn't ticked off for it, or only part of it was. */
private fun missedOn(day: LocalDate, tasks: List<Task>, completions: List<Completion>): List<Task> {
    val done = completions.filter { it.day == day && it.isFinished }.mapTo(HashSet()) { it.taskId }
    return tasks.filter { it.id !in done && it.wasDueOn(day) }.sortedWith(timeOrder)
}

/**
 * Days from [from] to [until] that get a dot in the week strip: past days where something was
 * ticked off, today and later days with something still to do. Everyday repeats don't count:
 * they would mark every day, and a dot on every day says nothing.
 */
fun markedDays(tasks: List<Task>, completions: List<Completion>, today: LocalDate, from: LocalDate, until: LocalDate): Set<LocalDate> = buildSet {
    val counted = tasks.filterNot { it.isEveryDay }
    val countedIds = counted.mapTo(HashSet()) { it.id }
    completions.forEach { if (it.isFinished && it.day < today && it.day in from..until && it.taskId in countedIds) add(it.day) }
    if (until < today) return@buildSet
    counted.forEach { task ->
        when {
            task.isCompleted -> Unit
            // Undated and overdue tasks are on today's list.
            task.dueDate == null || task.dueDate < today -> if (!task.isDone(today) && today >= from) add(today)
            else -> task.days(until).filterTo(this) { it >= today && it >= from && !(it == today && task.isDone(today)) }
        }
    }
}

private val Task.isEveryDay: Boolean get() = repeat?.let { it.unit == RepeatUnit.Day && it.every == 1 && !it.afterDone } == true

/**
 * What's coming: each of the [days] with something on it, soonest first. Tasks repeated [everyDay]
 * would fill them all, so those are listed once instead.
 */
data class Upcoming(val everyDay: List<Task> = emptyList(), val days: List<Pair<LocalDate, List<Task>>> = emptyList()) {
    val isEmpty: Boolean get() = everyDay.isEmpty() && days.isEmpty()
}

/** What falls on the days from [from] to [until] that are still to come; today has its own page. */
fun upcoming(stored: List<Task>, today: LocalDate, from: LocalDate, until: LocalDate): Upcoming {
    val start = maxOf(from, today.plusDays(1))
    val falling = stored.map { it.leaveGoneDay(today) ?: it }.associateWith { task -> task.days(until).filter { it >= start } }.filterValues { it.isNotEmpty() }
    val (daily, others) = falling.keys.partition { it.isEveryDay }
    val days = others.flatMap { task -> falling.getValue(task).map { it to task } }.groupBy({ it.first }, { it.second })
    return Upcoming(daily.sortedWith(timeOrder), days.toSortedMap().map { (day, tasks) -> day to tasks.sortedWith(timeOrder) })
}

/** Soonest first; all-day before timed on the same day; oldest first after that. */
private val dueOrder = compareBy<Task, LocalDate?>(nullsLast()) { it.dueDate }
    .thenBy(nullsFirst()) { it.nextTime }
    .thenBy { it.createdAt }

/** Within one day: all-day first, then by the next reminder time. */
private val timeOrder = compareBy<Task, LocalTime?>(nullsFirst()) { it.nextTime }
    .thenBy { it.createdAt }
