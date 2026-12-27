package dev.freeranger.range.tasks.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.LocalDate
import java.time.LocalTime

@Serializable
enum class RepeatUnit { Day, Week, Month, Year }

@Serializable
sealed interface RepeatEnd {
    @Serializable
    @SerialName("never")
    data object Never : RepeatEnd

    /** The last date an occurrence may fall on, inclusive. */
    @Serializable
    @SerialName("on")
    data class OnDate(@Serializable(with = LocalDateIso::class) val date: LocalDate) : RepeatEnd

    /** Stop after this many days of the repeat. A day with several times counts once. */
    @Serializable
    @SerialName("after")
    data class After(val count: Int) : RepeatEnd
}

/** Stored as JSON in the task row, so the rule can grow without schema migrations. */
@Serializable
data class Repeat(
    val every: Int = 1,
    val unit: RepeatUnit = RepeatUnit.Day,
    /** ISO weekdays (1 = Monday) for weekly repeats, or the one [weekOfMonth] is about. Empty means the start date's weekday. */
    val weekdays: Set<Int> = emptySet(),
    /**
     * For monthly repeats that go by weekday, like the first Monday: which of the month's, 1 to 4 or
     * [LAST_WEEK]. Null goes by the start's date.
     */
    val weekOfMonth: Int? = null,
    /**
     * Counts from when it was last done instead of along the calendar: "3 days after it's done". Only
     * its next day is ever known, it's never missed, and it waits until it's ticked off. The [anchor]
     * is then the day it was due when it was last done, so taking that tick back returns it there.
     */
    val afterDone: Boolean = false,
    /** Days left out by hand. They are no longer days of the series: neither done nor missed, and "after 30 times" counts on without them. */
    val skipped: Set<@Serializable(with = LocalDateIso::class) LocalDate> = emptySet(),
    val end: RepeatEnd = RepeatEnd.Never,
    /** The series' start date. Keeps "every 2 weeks" and "monthly on the 31st" aligned as occurrences move. */
    @Serializable(with = LocalDateIso::class) val anchor: LocalDate,
) {
    companion object {
        /** [weekOfMonth] for the last one, whether that's the fourth or the fifth. */
        const val LAST_WEEK = -1
    }
}

/** Which of its month's this day's weekday is, as [Repeat.weekOfMonth] counts them: a fifth one is the last. */
val LocalDate.weekOfMonth: Int get() = ((dayOfMonth - 1) / 7 + 1).takeIf { it <= 4 } ?: Repeat.LAST_WEEK

internal object LocalDateIso : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

internal object LocalTimeIso : KSerializer<LocalTime> {
    override val descriptor = PrimitiveSerialDescriptor("LocalTime", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalTime) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalTime = LocalTime.parse(decoder.decodeString())
}
