package net.thunderbird.feature.calendar.internal

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import net.thunderbird.feature.calendar.internal.domain.CalendarInfo
import net.thunderbird.feature.calendar.internal.domain.CalendarRepository
import net.thunderbird.feature.calendar.internal.domain.Event
import net.thunderbird.feature.calendar.internal.domain.EventDraft
import net.thunderbird.feature.calendar.internal.domain.Occurrence

internal val ZONE: ZoneId = ZoneId.of("Europe/London")
internal val NOW: ZonedDateTime = ZonedDateTime.of(2026, 12, 29, 12, 20, 0, 0, ZONE)

internal class FakeCalendarRepository : CalendarRepository {
    val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val calls = mutableListOf<String>()
    var calendars = listOf(createCalendar())
    var occurrences = emptyList<Occurrence>()
    var event: Event? = null
    var savedDraft: EventDraft? = null
    var requestedDays: Pair<LocalDate, LocalDate>? = null
    var error: RuntimeException? = null

    override fun observeChanges(): Flow<Unit> = changes

    override suspend fun getCalendars() = calendars

    override suspend fun setCalendarVisible(calendarId: Long, isVisible: Boolean) {
        calendars = calendars.map { if (it.id == calendarId) it.copy(isVisible = isVisible) else it }
    }

    override suspend fun createLocalCalendar(name: String) {
        calendars = calendars + createCalendar(id = 99).copy(name = name)
    }

    override suspend fun getOccurrences(firstDay: LocalDate, lastDay: LocalDate): List<Occurrence> {
        requestedDays = firstDay to lastDay
        return occurrences
    }

    override suspend fun getEvent(eventId: Long) = event?.takeIf { it.id == eventId }

    override suspend fun createEvent(draft: EventDraft) = record("create", draft)

    override suspend fun updateEvent(event: Event, draft: EventDraft) = record("update ${event.id}", draft)

    override suspend fun updateOccurrence(event: Event, beginMillis: Long, draft: EventDraft) {
        record("update ${event.id} at $beginMillis", draft)
    }

    override suspend fun deleteEvent(event: Event) = record("delete ${event.id}")

    override suspend fun deleteOccurrence(event: Event, beginMillis: Long) {
        record("delete ${event.id} at $beginMillis")
    }

    private fun record(call: String, draft: EventDraft? = null) {
        error?.let { throw it }
        calls += call
        savedDraft = draft
    }
}

internal fun createCalendar(id: Long = 1, isWritable: Boolean = true, isVisible: Boolean = true) = CalendarInfo(
    id = id,
    name = "Calendar $id",
    accountName = "Account",
    color = 0xFF1373D9.toInt(),
    isWritable = isWritable,
    isVisible = isVisible,
)
