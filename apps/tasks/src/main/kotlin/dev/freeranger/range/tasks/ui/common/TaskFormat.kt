package dev.freeranger.range.tasks.ui.common

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import dev.freeranger.range.tasks.R
import dev.freeranger.range.tasks.data.Repeat
import dev.freeranger.range.tasks.data.RepeatEnd
import dev.freeranger.range.tasks.data.RepeatUnit
import dev.freeranger.range.tasks.data.Schedule
import dev.freeranger.range.tasks.data.Task
import dev.freeranger.range.ui.components.RangeCalendarText
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** Turns dates, times and repeat rules into the short phrases shown in lists, sheets and notifications. */
class TaskFormat(context: Context) {
    private val res = context.resources

    /**
     * The app's language with the phone's region: English words in the order and clock people
     * expect where they live ("Friday 23 October" in Sweden, "Friday, October 23" in the US).
     */
    val locale: Locale = Locale.Builder()
        .setLanguage(res.getString(R.string.format_language))
        .setRegion(res.configuration.locales[0].country)
        .build()

    private val timeFormat = pattern(if (DateFormat.is24HourFormat(context)) "Hm" else "hma")
    private val weekdayFormat = pattern("EEEE")
    private val shortDateFormat = pattern("EEEdMMM")
    private val longDateFormat = pattern("EEEdMMMy")
    private val headerFormat = pattern("EEEEdMMMM")
    private val dayMonthFormat = pattern("dMMMM")
    private val dayMonthYearFormat = pattern("dMMMMy")
    private val monthFormat = pattern("LLLL")
    private val monthYearFormat = pattern("MMMMy")
    private val monthShortFormat = pattern("LLL")

    /** The day this region's calendars start the week on: Monday in Sweden, Sunday in the US. */
    val firstDayOfWeek: DayOfWeek = WeekFields.of(locale).firstDayOfWeek

    /** Weekdays in the order this region's calendars use. */
    val weekdays: List<DayOfWeek> = (0L until 7L).map { firstDayOfWeek.plus(it) }

    fun time(time: LocalTime): String = time.format(timeFormat)

    fun header(today: LocalDate): String = today.format(headerFormat).capitalized()

    /** The day's page: "Today", "Tomorrow", "Yesterday" or the weekday's whole name, with [daySubtitle] under it. */
    fun dayTitle(date: LocalDate, today: LocalDate): String = nearby(date, today) ?: date.format(weekdayFormat).capitalized()

    /** What [dayTitle] leaves out: "Friday, October 23" under Today, but just "October 26" under Monday. The year is added when it isn't this one. */
    fun daySubtitle(date: LocalDate, today: LocalDate): String = when {
        nearby(date, today) != null -> header(date)
        date.year == today.year -> date.format(dayMonthFormat).capitalized()
        else -> date.format(dayMonthYearFormat).capitalized()
    }

    /** "October" above a month of history, with the year when it isn't this one: "January 2027". */
    fun month(date: LocalDate, today: LocalDate): String =
        date.format(if (date.year == today.year) monthFormat else monthYearFormat).capitalized()

    /** "October", or "oktober" in Swedish, for the middle of a sentence. */
    fun monthName(date: LocalDate): String = date.format(monthFormat)

    /** "Oct", or "Okt" in Swedish: above a month in a year's overview. */
    fun monthShort(date: LocalDate): String = date.format(monthShortFormat).removeSuffix(".").capitalized()

    /** "October 2026" above a calendar. */
    fun monthYear(date: LocalDate): String = date.format(monthYearFormat).capitalized()

    fun weekday(day: DayOfWeek): String = day.getDisplayName(TextStyle.SHORT, locale)

    /** "Friday", for screen readers where only [weekdayShort] fits. */
    fun weekdayFull(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL, locale)

    /** "Fri", or "Fre" in Swedish: for the day strip. */
    fun weekdayShort(date: LocalDate): String = weekdayShort(date.dayOfWeek)

    fun weekdayShort(day: DayOfWeek): String = weekday(day).removeSuffix(".").capitalized()

    /** "Today", "Tomorrow", "Wednesday" within the coming week, else a short date. Capitalised, as it starts a line. */
    fun day(date: LocalDate, today: LocalDate): String = dayInline(date, today).capitalized()

    /** [day] for the middle of a sentence: "tomorrow", and "fredag" in Swedish, which writes weekdays in lowercase. */
    fun dayInline(date: LocalDate, today: LocalDate): String = nearby(date, today)?.replaceFirstChar { it.lowercase(locale) } ?: when {
        date > today && date < today.plusDays(7) -> date.format(weekdayFormat)
        date.year == today.year -> date.format(shortDateFormat)
        else -> date.format(longDateFormat)
    }

    private fun nearby(date: LocalDate, today: LocalDate): String? = when (date) {
        today -> R.string.date_today
        today.plusDays(1) -> R.string.date_tomorrow
        today.minusDays(1) -> R.string.date_yesterday
        else -> null
    }?.let(res::getString)

    /** One reminder moment: "Today, 08:00", or just "Today" for all-day tasks. */
    fun moment(date: LocalDate, time: LocalTime?, today: LocalDate): String =
        listOfNotNull(day(date, today), time?.let(::time)).joinToString(", ")

    /** The day the task is on, with all its times: "Today, 08:00, 20:00". */
    fun due(task: Task, today: LocalDate): String? = task.schedule?.let { schedule(it, today) }

    /** The whole schedule, with every time of day: "Today, 08:00, 20:00". */
    fun schedule(schedule: Schedule, today: LocalDate): String =
        (listOf(day(schedule.date, today)) + schedule.times.map(::time)).joinToString(", ")

    /** "1 hour" or "30 min". */
    fun duration(duration: Duration): String {
        val hours = duration.toHours().toInt()
        val minutes = duration.toMinutes().toInt()
        return if (hours * 60 == minutes) res.getQuantityString(R.plurals.count_hours, hours, hours) else res.getString(R.string.count_minutes, minutes)
    }

    /** "3 days", "1 week". */
    fun count(unit: RepeatUnit, count: Int): String = when (unit) {
        RepeatUnit.Day -> R.plurals.count_days
        RepeatUnit.Week -> R.plurals.count_weeks
        RepeatUnit.Month -> R.plurals.count_months
        RepeatUnit.Year -> R.plurals.count_years
    }.let { res.getQuantityString(it, count, count) }

    /** "first" or "last", for the week of a month as [Repeat.weekOfMonth] counts them. */
    fun weekOfMonth(week: Int): String = when (week) {
        1 -> R.string.week_first
        2 -> R.string.week_second
        3 -> R.string.week_third
        4 -> R.string.week_fourth
        else -> R.string.week_last
    }.let(res::getString)

    /** "Every 2 weeks on Mon, Wed · until Fri 30 Oct", "Every month on the first Monday" or "3 days after it's done". */
    fun repeat(repeat: Repeat, today: LocalDate): String {
        val every = when (repeat.unit) {
            RepeatUnit.Day -> R.plurals.repeat_days
            RepeatUnit.Week -> R.plurals.repeat_weeks
            RepeatUnit.Month -> R.plurals.repeat_months
            RepeatUnit.Year -> R.plurals.repeat_years
        }.let { res.getQuantityString(it, repeat.every, repeat.every) }

        val base = when {
            repeat.afterDone -> res.getString(R.string.repeat_after_done, count(repeat.unit, repeat.every))
            repeat.unit == RepeatUnit.Week && repeat.weekdays.isNotEmpty() -> {
                val days = weekdays.filter { it.value in repeat.weekdays }.joinToString(", ", transform = ::weekday)
                res.getString(R.string.repeat_on_days, every, days)
            }
            repeat.unit == RepeatUnit.Month && repeat.weekOfMonth != null -> {
                val weekday = repeat.weekdays.firstOrNull()?.let(DayOfWeek::of) ?: repeat.anchor.dayOfWeek
                res.getString(R.string.repeat_on_week, every, weekOfMonth(repeat.weekOfMonth), weekdayFull(weekday))
            }
            else -> every
        }

        val end = when (val end = repeat.end) {
            RepeatEnd.Never -> null
            is RepeatEnd.OnDate -> untilInline(end.date, today)
            is RepeatEnd.After -> res.getQuantityString(R.plurals.repeat_count, end.count, end.count)
        }
        return listOfNotNull(base, end).joinToString(" · ")
    }

    /** "Until Thursday", for a repeat's last day. */
    fun until(lastDay: LocalDate, today: LocalDate): String = untilInline(lastDay, today).capitalized()

    private fun untilInline(lastDay: LocalDate, today: LocalDate): String = res.getString(R.string.repeat_until, dayInline(lastDay, today))

    /** How the shared calendar writes its days and months. */
    val calendar = RangeCalendarText(weekday = ::weekdayShort, month = ::monthYear, monthShort = ::monthShort, describe = ::header)

    // Swedish writes weekdays and months in lowercase, even at the start of a line.
    private fun String.capitalized() = replaceFirstChar { it.titlecase(locale) }

    private fun pattern(skeleton: String): DateTimeFormatter =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
}

/** A [TaskFormat] that refreshes when the phone's language, region or clock setting changes. */
@Composable
fun rememberTaskFormat(): TaskFormat {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration) { TaskFormat(context) }
}
