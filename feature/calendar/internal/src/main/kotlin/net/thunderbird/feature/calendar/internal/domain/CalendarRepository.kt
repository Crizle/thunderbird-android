package net.thunderbird.feature.calendar.internal.domain

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/**
 * Access to the calendars on this device. All functions need the calendar permissions.
 */
internal interface CalendarRepository {
    /**
     * Emits whenever calendars or events have changed, for example after a sync.
     */
    fun observeChanges(): Flow<Unit>

    suspend fun getCalendars(): List<CalendarInfo>

    /**
     * Shows or hides a calendar in this app only.
     */
    suspend fun setCalendarVisible(calendarId: Long, isVisible: Boolean)

    /**
     * Creates a calendar that isn't synchronized.
     */
    suspend fun createLocalCalendar(name: String)

    /**
     * Returns everything in the visible calendars that takes place between [firstDay] and [lastDay].
     */
    suspend fun getOccurrences(firstDay: LocalDate, lastDay: LocalDate): List<Occurrence>

    suspend fun getEvent(eventId: Long): Event?

    suspend fun createEvent(draft: EventDraft)

    /**
     * Changes the event including all of its occurrences.
     */
    suspend fun updateEvent(event: Event, draft: EventDraft)

    /**
     * Changes a single occurrence of a repeating event.
     */
    suspend fun updateOccurrence(event: Event, beginMillis: Long, draft: EventDraft)

    suspend fun deleteEvent(event: Event)

    suspend fun deleteOccurrence(event: Event, beginMillis: Long)
}
