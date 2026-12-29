package net.thunderbird.feature.calendar.internal.data

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import net.thunderbird.feature.calendar.internal.domain.EventDraft

/**
 * Start and end of an event as stored by the system.
 *
 * All-day events start and end at midnight UTC. The end is exclusive.
 */
internal data class EventTime(
    val beginMillis: Long,
    val endMillis: Long,
    val isAllDay: Boolean,
) {
    /**
     * The duration in the format that the calendar provider uses for repeating events.
     */
    val duration: String
        get() {
            val duration = Duration.ofMillis(endMillis - beginMillis)
            return if (isAllDay) "P${duration.toDays()}D" else "P${duration.seconds}S"
        }

    fun start(zone: ZoneId): LocalDateTime = beginMillis.toLocalDateTime(zone)

    /**
     * The end, or for an all-day event the start of its last day.
     */
    fun end(zone: ZoneId): LocalDateTime {
        val end = endMillis.toLocalDateTime(zone)
        return if (isAllDay) maxOf(end.minusDays(1), start(zone)) else end
    }

    private fun Long.toLocalDateTime(zone: ZoneId): LocalDateTime {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(this), if (isAllDay) ZoneOffset.UTC else zone)
    }
}

/**
 * @param zone The time zone of [EventDraft.start] and [EventDraft.end].
 */
internal fun EventDraft.toEventTime(zone: ZoneId): EventTime {
    return if (isAllDay) {
        EventTime(
            beginMillis = start.toLocalDate().toUtcMillis(),
            endMillis = end.toLocalDate().plusDays(1).toUtcMillis(),
            isAllDay = true,
        )
    } else {
        EventTime(
            beginMillis = start.atZone(zone).toInstant().toEpochMilli(),
            endMillis = end.atZone(zone).toInstant().toEpochMilli(),
            isAllDay = false,
        )
    }
}

private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private val DURATION_REGEX = Regex("""\+?P(\d+W)?(\d+D)?T?(\d+H)?(\d+M)?(\d+S)?""")
private const val DAYS_PER_WEEK = 7

/**
 * Parses an RFC 5545 duration. Also supports the variant without `T` that Android calendars write, like `P3600S`.
 */
internal fun parseDuration(value: String?): Duration? {
    val match = value?.let { DURATION_REGEX.matchEntire(it) } ?: return null

    return match.groupValues.drop(1).filter { it.isNotEmpty() }.fold(Duration.ZERO) { total, part ->
        val amount = part.dropLast(1).toLongOrNull() ?: 0L
        when (part.last()) {
            'W' -> total.plusDays(amount * DAYS_PER_WEEK)
            'D' -> total.plusDays(amount)
            'H' -> total.plusHours(amount)
            'M' -> total.plusMinutes(amount)
            else -> total.plusSeconds(amount)
        }
    }
}
