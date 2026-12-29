package net.thunderbird.feature.calendar.internal.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import android.provider.CalendarContract.Reminders
import androidx.core.database.getStringOrNull
import java.time.DateTimeException
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import net.thunderbird.feature.calendar.internal.domain.CalendarInfo
import net.thunderbird.feature.calendar.internal.domain.CalendarRepository
import net.thunderbird.feature.calendar.internal.domain.CurrentTime
import net.thunderbird.feature.calendar.internal.domain.Event
import net.thunderbird.feature.calendar.internal.domain.EventDraft
import net.thunderbird.feature.calendar.internal.domain.Occurrence

private const val LOCAL_ACCOUNT_NAME = "BB Mail"
private const val LOCAL_CALENDAR_COLOR = 0xFF1373D9.toInt()
private const val OPAQUE = 0xFF000000.toInt()

/**
 * Uses the calendar storage of Android, which apps like DAVx⁵ and Google Calendar synchronize.
 */
// The numbers are the column indexes of the projections
@Suppress("TooManyFunctions", "MagicNumber")
internal class AndroidCalendarRepository(
    private val contentResolver: ContentResolver,
    private val visibilityStore: CalendarVisibilityStore,
    private val currentTime: CurrentTime,
) : CalendarRepository {
    private val deviceZone: ZoneId
        get() = currentTime.now().zone

    override fun observeChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)

        awaitClose { contentResolver.unregisterContentObserver(observer) }
    }.conflate()

    override suspend fun getCalendars(): List<CalendarInfo> = withContext(Dispatchers.IO) { queryCalendars() }

    override suspend fun setCalendarVisible(calendarId: Long, isVisible: Boolean) = withContext(Dispatchers.IO) {
        visibilityStore.setVisible(calendarId, isVisible)
    }

    override suspend fun createLocalCalendar(name: String): Unit = withContext(Dispatchers.IO) {
        // Only sync adapters can create calendars. Apps may act as one for local accounts.
        val uri = Calendars.CONTENT_URI.buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
            .appendQueryParameter(Calendars.ACCOUNT_NAME, LOCAL_ACCOUNT_NAME)
            .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            .build()
        val values = ContentValues().apply {
            put(Calendars.ACCOUNT_NAME, LOCAL_ACCOUNT_NAME)
            put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.OWNER_ACCOUNT, LOCAL_ACCOUNT_NAME)
            put(Calendars.NAME, name)
            put(Calendars.CALENDAR_DISPLAY_NAME, name)
            put(Calendars.CALENDAR_COLOR, LOCAL_CALENDAR_COLOR)
            put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
            put(Calendars.CALENDAR_TIME_ZONE, deviceZone.id)
            put(Calendars.VISIBLE, 1)
            put(Calendars.SYNC_EVENTS, 1)
        }
        insert(uri, values)
    }

    override suspend fun getOccurrences(firstDay: LocalDate, lastDay: LocalDate): List<Occurrence> {
        return withContext(Dispatchers.IO) {
            val visibleCalendarIds = queryCalendars().filter { it.isVisible }.map { it.id }.toSet()

            queryOccurrences(firstDay, lastDay)
                .filter { it.calendarId in visibleCalendarIds && it.firstDay <= lastDay && it.lastDay >= firstDay }
                .sortedWith(compareBy({ !it.isAllDay }, { it.start }, { it.title }))
        }
    }

    override suspend fun getEvent(eventId: Long): Event? = withContext(Dispatchers.IO) {
        val reminderMinutes = queryReminderMinutes(eventId)
        val uri = ContentUris.withAppendedId(Events.CONTENT_URI, eventId)
        query(uri, EVENT_PROJECTION) { it.toEvent(reminderMinutes) }.firstOrNull()
    }

    override suspend fun createEvent(draft: EventDraft): Unit = withContext(Dispatchers.IO) {
        val values = draft.toSeriesValues()
        values.put(Events.CALENDAR_ID, draft.calendarId)

        val eventId = ContentUris.parseId(insert(Events.CONTENT_URI, values))
        draft.reminderMinutes?.let { insertReminder(eventId, it) }
    }

    override suspend fun updateEvent(event: Event, draft: EventDraft): Unit = withContext(Dispatchers.IO) {
        val uri = ContentUris.withAppendedId(Events.CONTENT_URI, event.id)
        contentResolver.update(uri, draft.toSeriesValues(), null, null)
        updateReminder(event.id, event.details.reminderMinutes, draft.reminderMinutes)
    }

    override suspend fun updateOccurrence(
        event: Event,
        beginMillis: Long,
        draft: EventDraft,
    ): Unit = withContext(Dispatchers.IO) {
        val time = draft.toEventTime(deviceZone)
        // The calendar provider calculates the end from the duration
        val values = draft.toCommonValues(time).apply {
            put(Events.ORIGINAL_INSTANCE_TIME, beginMillis)
            put(Events.STATUS, Events.STATUS_CONFIRMED)
            put(Events.DURATION, time.duration)
        }
        // This copies everything else from the repeating event, including the reminders
        val exceptionId = ContentUris.parseId(insert(exceptionUri(event), values))
        updateReminder(exceptionId, event.details.reminderMinutes, draft.reminderMinutes)
    }

    override suspend fun deleteEvent(event: Event): Unit = withContext(Dispatchers.IO) {
        val uri = ContentUris.withAppendedId(Events.CONTENT_URI, event.id)
        if (event.isException) {
            // Without the changed occurrence, the original one would show up again
            contentResolver.update(uri, canceledValues(), null, null)
        } else {
            contentResolver.delete(uri, null, null)
        }
    }

    override suspend fun deleteOccurrence(event: Event, beginMillis: Long): Unit = withContext(Dispatchers.IO) {
        val values = canceledValues().apply { put(Events.ORIGINAL_INSTANCE_TIME, beginMillis) }
        insert(exceptionUri(event), values)
    }

    private fun queryCalendars(): List<CalendarInfo> {
        return query(Calendars.CONTENT_URI, CALENDAR_PROJECTION, sortOrder = CALENDAR_SORT_ORDER) { cursor ->
            val id = cursor.getLong(0)
            CalendarInfo(
                id = id,
                name = cursor.getStringOrNull(1).orEmpty(),
                accountName = cursor.getStringOrNull(2).orEmpty(),
                color = cursor.getInt(3) or OPAQUE,
                isWritable = cursor.getInt(4) >= Calendars.CAL_ACCESS_CONTRIBUTOR,
                isVisible = visibilityStore.isVisible(id, default = cursor.getInt(5) != 0),
            )
        }
    }

    private fun queryOccurrences(firstDay: LocalDate, lastDay: LocalDate): List<Occurrence> {
        // All-day events use UTC, so look at one more day on each side to find them in every time zone
        val beginMillis = firstDay.minusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val endMillis = lastDay.plusDays(2).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val uri = Instances.CONTENT_URI.buildUpon()
            .also { ContentUris.appendId(it, beginMillis) }
            .also { ContentUris.appendId(it, endMillis) }
            .build()
        val zone = deviceZone

        return query(uri, INSTANCE_PROJECTION, INSTANCE_SELECTION) { cursor ->
            val time = EventTime(
                beginMillis = cursor.getLong(5),
                endMillis = cursor.getLong(6),
                isAllDay = cursor.getInt(7) != 0,
            )
            Occurrence(
                eventId = cursor.getLong(0),
                calendarId = cursor.getLong(1),
                title = cursor.getStringOrNull(2).orEmpty(),
                location = cursor.getStringOrNull(3).orEmpty(),
                color = cursor.getInt(4) or OPAQUE,
                beginMillis = time.beginMillis,
                endMillis = time.endMillis,
                isAllDay = time.isAllDay,
                start = time.start(zone),
                end = time.end(zone),
            )
        }
    }

    private fun Cursor.toEvent(reminderMinutes: Int?): Event {
        val beginMillis = getLong(5)
        val duration = parseDuration(getStringOrNull(7))
        val time = EventTime(
            beginMillis = beginMillis,
            endMillis = if (isNull(6)) beginMillis + (duration?.toMillis() ?: 0) else getLong(6),
            isAllDay = getInt(8) != 0,
        )
        return Event(
            id = getLong(0),
            details = EventDraft(
                calendarId = getLong(1),
                title = getStringOrNull(2).orEmpty(),
                location = getStringOrNull(3).orEmpty(),
                description = getStringOrNull(4).orEmpty(),
                isAllDay = time.isAllDay,
                start = time.start(deviceZone),
                end = time.end(deviceZone),
                zone = parseZone(getStringOrNull(9)).takeUnless { time.isAllDay } ?: deviceZone,
                recurrenceRule = getStringOrNull(10)?.takeIf { it.isNotBlank() },
                reminderMinutes = reminderMinutes,
            ),
            isException = !isNull(11),
        )
    }

    private fun parseZone(id: String?): ZoneId? {
        return try {
            id?.let { ZoneId.of(it) }
        } catch (_: DateTimeException) {
            null
        }
    }

    private fun EventDraft.toSeriesValues(): ContentValues {
        val time = toEventTime(deviceZone)
        return toCommonValues(time).apply {
            // Repeating events need a duration, all others need an end
            put(Events.RRULE, recurrenceRule)
            put(Events.DURATION, time.duration.takeIf { recurrenceRule != null })
            put(Events.DTEND, time.endMillis.takeIf { recurrenceRule == null })
        }
    }

    private fun EventDraft.toCommonValues(time: EventTime) = ContentValues().apply {
        put(Events.TITLE, title.trim())
        put(Events.EVENT_LOCATION, location.trim())
        put(Events.DESCRIPTION, description.trim())
        put(Events.DTSTART, time.beginMillis)
        put(Events.ALL_DAY, if (isAllDay) 1 else 0)
        put(Events.EVENT_TIMEZONE, if (isAllDay) "UTC" else zone.id)
    }

    private fun canceledValues() = ContentValues().apply { put(Events.STATUS, Events.STATUS_CANCELED) }

    private fun exceptionUri(event: Event) = ContentUris.withAppendedId(Events.CONTENT_EXCEPTION_URI, event.id)

    private fun queryReminderMinutes(eventId: Long): Int? {
        return query(
            uri = Reminders.CONTENT_URI,
            projection = arrayOf(Reminders.MINUTES),
            selection = "${Reminders.EVENT_ID} = ?",
            selectionArgs = arrayOf(eventId.toString()),
            sortOrder = Reminders.MINUTES,
        ) { it.getInt(0) }.firstOrNull()
    }

    private fun updateReminder(eventId: Long, oldMinutes: Int?, newMinutes: Int?) {
        // An event can have more reminders than the one we show. Keep them unless the user made a change.
        if (oldMinutes == newMinutes) return

        contentResolver.delete(Reminders.CONTENT_URI, "${Reminders.EVENT_ID} = ?", arrayOf(eventId.toString()))
        newMinutes?.let { insertReminder(eventId, it) }
    }

    private fun insertReminder(eventId: Long, minutes: Int) {
        val values = ContentValues().apply {
            put(Reminders.EVENT_ID, eventId)
            put(Reminders.MINUTES, minutes)
            put(Reminders.METHOD, Reminders.METHOD_ALERT)
        }
        insert(Reminders.CONTENT_URI, values)
    }

    private fun insert(uri: Uri, values: ContentValues): Uri {
        return checkNotNull(contentResolver.insert(uri, values)) { "The calendar storage rejected the change" }
    }

    private fun <T> query(
        uri: Uri,
        projection: Array<String>,
        selection: String? = null,
        selectionArgs: Array<String>? = null,
        sortOrder: String? = null,
        mapper: (Cursor) -> T,
    ): List<T> {
        return contentResolver.query(uri, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(mapper(cursor))
            }
        }.orEmpty()
    }

    private companion object {
        val CALENDAR_PROJECTION = arrayOf(
            Calendars._ID,
            Calendars.CALENDAR_DISPLAY_NAME,
            Calendars.ACCOUNT_NAME,
            Calendars.CALENDAR_COLOR,
            Calendars.CALENDAR_ACCESS_LEVEL,
            Calendars.VISIBLE,
        )
        const val CALENDAR_SORT_ORDER = "${Calendars.ACCOUNT_NAME}, ${Calendars.CALENDAR_DISPLAY_NAME}"

        val INSTANCE_PROJECTION = arrayOf(
            Instances.EVENT_ID,
            Instances.CALENDAR_ID,
            Instances.TITLE,
            Instances.EVENT_LOCATION,
            Instances.DISPLAY_COLOR,
            Instances.BEGIN,
            Instances.END,
            Instances.ALL_DAY,
        )
        const val INSTANCE_SELECTION =
            "(${Instances.STATUS} IS NULL OR ${Instances.STATUS} != ${Instances.STATUS_CANCELED})"

        val EVENT_PROJECTION = arrayOf(
            Events._ID,
            Events.CALENDAR_ID,
            Events.TITLE,
            Events.EVENT_LOCATION,
            Events.DESCRIPTION,
            Events.DTSTART,
            Events.DTEND,
            Events.DURATION,
            Events.ALL_DAY,
            Events.EVENT_TIMEZONE,
            Events.RRULE,
            Events.ORIGINAL_ID,
        )
    }
}
