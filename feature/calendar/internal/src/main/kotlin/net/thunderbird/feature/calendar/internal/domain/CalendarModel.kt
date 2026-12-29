package net.thunderbird.feature.calendar.internal.domain

import androidx.annotation.ColorInt
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

internal data class CalendarInfo(
    val id: Long,
    val name: String,
    val accountName: String,
    @param:ColorInt val color: Int,
    val isWritable: Boolean,
    val isVisible: Boolean,
)

/**
 * One occurrence of an event. A repeating event has many of them.
 *
 * @property beginMillis The start as stored by the system. Together with [eventId] it identifies the occurrence.
 * @property end For an all-day event this is the start of its last day.
 */
internal data class Occurrence(
    val eventId: Long,
    val calendarId: Long,
    val title: String,
    val location: String,
    @param:ColorInt val color: Int,
    val beginMillis: Long,
    val endMillis: Long,
    val isAllDay: Boolean,
    val start: LocalDateTime,
    val end: LocalDateTime,
) {
    val firstDay: LocalDate
        get() = start.toLocalDate()

    /**
     * An event that ends at midnight doesn't take place on the day that starts then.
     */
    val lastDay: LocalDate
        get() = when {
            isAllDay || end <= start -> maxOf(end.toLocalDate(), firstDay)
            else -> end.minusNanos(1).toLocalDate()
        }
}

/**
 * The parts of an event that can be edited.
 *
 * @property end For an all-day event this is the start of its last day.
 * @property zone The time zone in which the event repeats.
 * @property recurrenceRule An RFC 5545 `RRULE` value, or `null` if the event doesn't repeat.
 * @property reminderMinutes How long before the start to remind, or `null` for no reminder.
 */
internal data class EventDraft(
    val calendarId: Long,
    val title: String = "",
    val location: String = "",
    val description: String = "",
    val isAllDay: Boolean = false,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val zone: ZoneId,
    val recurrenceRule: String? = null,
    val reminderMinutes: Int? = null,
)

/**
 * @property isException Whether this is a changed occurrence of a repeating event.
 */
internal data class Event(
    val id: Long,
    val details: EventDraft,
    val isException: Boolean,
) {
    val isRecurring: Boolean
        get() = details.recurrenceRule != null
}
