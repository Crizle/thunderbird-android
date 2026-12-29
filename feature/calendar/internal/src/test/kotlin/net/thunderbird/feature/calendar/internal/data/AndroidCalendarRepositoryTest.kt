package net.thunderbird.feature.calendar.internal.data

import android.app.Application
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import android.provider.CalendarContract.Reminders
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlinx.coroutines.test.runTest
import net.thunderbird.feature.calendar.internal.NOW
import net.thunderbird.feature.calendar.internal.ZONE
import net.thunderbird.feature.calendar.internal.data.FakeCalendarProvider.Companion.INSERTED_ID
import net.thunderbird.feature.calendar.internal.domain.Event
import net.thunderbird.feature.calendar.internal.domain.EventDraft
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private val DAY = LocalDate.of(2026, 12, 29)
private const val HOUR_MILLIS = 3_600_000L

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
internal class AndroidCalendarRepositoryTest {
    private val provider = Robolectric.buildContentProvider(FakeCalendarProvider::class.java)
        .create(CalendarContract.AUTHORITY)
        .get()
    private val context = RuntimeEnvironment.getApplication()
    private val testSubject = AndroidCalendarRepository(
        contentResolver = context.contentResolver,
        visibilityStore = CalendarVisibilityStore(context),
        currentTime = { NOW },
    )
    private val draft = EventDraft(
        calendarId = 3,
        title = " Dentist ",
        start = DAY.atTime(10, 0),
        end = DAY.atTime(11, 0),
        zone = ZONE,
        reminderMinutes = 15,
    )
    private val beginMillis = DAY.atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun `single event is stored with an end`() = runTest {
        testSubject.createEvent(draft)

        val (event, reminder) = provider.changes
        assertThat(event.summary).isEqualTo("insert /events")
        assertThat(event.values.getAsLong(Events.CALENDAR_ID)).isEqualTo(3L)
        assertThat(event.values.getAsString(Events.TITLE)).isEqualTo("Dentist")
        assertThat(event.values.getAsLong(Events.DTSTART)).isEqualTo(beginMillis)
        assertThat(event.values.getAsLong(Events.DTEND)).isEqualTo(beginMillis + HOUR_MILLIS)
        assertThat(event.values.getAsString(Events.DURATION)).isNull()
        assertThat(event.values.getAsString(Events.EVENT_TIMEZONE)).isEqualTo("Europe/London")
        assertThat(reminder.summary).isEqualTo("insert /reminders")
        assertThat(reminder.values.getAsLong(Reminders.EVENT_ID)).isEqualTo(INSERTED_ID)
        assertThat(reminder.values.getAsInteger(Reminders.MINUTES)).isEqualTo(15)
    }

    @Test
    fun `repeating event is stored with a duration`() = runTest {
        testSubject.updateEvent(Event(5, draft, isException = false), draft.copy(recurrenceRule = "FREQ=DAILY"))

        val change = provider.changes.single()
        assertThat(change.summary).isEqualTo("update /events/5")
        assertThat(change.values.getAsString(Events.DURATION)).isEqualTo("P3600S")
        assertThat(change.values.containsKey(Events.DTEND)).isTrue()
        assertThat(change.values.getAsLong(Events.DTEND)).isNull()
    }

    @Test
    fun `changed reminder replaces the old one`() = runTest {
        testSubject.updateEvent(Event(5, draft, isException = false), draft.copy(reminderMinutes = 30))

        assertThat(provider.changes.map { it.summary })
            .containsExactly("update /events/5", "delete /reminders", "insert /reminders")
    }

    @Test
    fun `changing one occurrence stores an exception`() = runTest {
        val event = Event(5, draft.copy(recurrenceRule = "FREQ=DAILY"), isException = false)

        testSubject.updateOccurrence(event, beginMillis, draft.copy(start = DAY.atTime(9, 0)))

        val change = provider.changes.single()
        assertThat(change.summary).isEqualTo("insert /exception/5")
        assertThat(change.values.getAsLong(Events.ORIGINAL_INSTANCE_TIME)).isEqualTo(beginMillis)
        assertThat(change.values.getAsLong(Events.DTSTART)).isEqualTo(beginMillis - HOUR_MILLIS)
        assertThat(change.values.getAsString(Events.DURATION)).isEqualTo("P7200S")
        assertThat(change.values.containsKey(Events.DTEND)).isFalse()
        assertThat(change.values.containsKey(Events.RRULE)).isFalse()
    }

    @Test
    fun `deleting one occurrence keeps the series`() = runTest {
        val event = Event(5, draft.copy(recurrenceRule = "FREQ=DAILY"), isException = false)

        testSubject.deleteOccurrence(event, beginMillis)

        val change = provider.changes.single()
        assertThat(change.summary).isEqualTo("insert /exception/5")
        assertThat(change.values.getAsInteger(Events.STATUS)).isEqualTo(Events.STATUS_CANCELED)
    }

    @Test
    fun `deleting a changed occurrence cancels it`() = runTest {
        testSubject.deleteEvent(Event(6, draft, isException = true))
        testSubject.deleteEvent(Event(7, draft, isException = false))

        assertThat(provider.changes.map { it.summary }).containsExactly("update /events/6", "delete /events/7")
        assertThat(provider.changes.first().values.getAsInteger(Events.STATUS)).isEqualTo(Events.STATUS_CANCELED)
    }

    @Test
    fun `event is read with its duration, rule and reminder`() = runTest {
        provider.rows["events"] = listOf(
            mapOf(
                Events._ID to 5L,
                Events.CALENDAR_ID to 3L,
                Events.TITLE to "Dentist",
                Events.DTSTART to beginMillis,
                Events.DURATION to "P3600S",
                Events.ALL_DAY to 0,
                Events.EVENT_TIMEZONE to "Europe/London",
                Events.RRULE to "FREQ=DAILY",
            ),
        )
        provider.rows["reminders"] = listOf(mapOf(Reminders.MINUTES to 15))

        assertThat(testSubject.getEvent(5)).isEqualTo(
            Event(5, draft.copy(title = "Dentist", recurrenceRule = "FREQ=DAILY"), isException = false),
        )
    }

    @Test
    fun `only occurrences of visible calendars on the requested days are returned`() = runTest {
        provider.rows["calendars"] = listOf(calendarRow(1), calendarRow(2))
        testSubject.setCalendarVisible(2, isVisible = false)
        val midnight = DAY.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        provider.rows["instances"] = listOf(
            instanceRow("Timed", calendarId = 1, begin = beginMillis, end = beginMillis + HOUR_MILLIS),
            instanceRow("Hidden", calendarId = 2, begin = beginMillis, end = beginMillis + HOUR_MILLIS),
            instanceRow("Ended at midnight", calendarId = 1, begin = midnight - HOUR_MILLIS, end = midnight),
            instanceRow("All day", calendarId = 1, begin = midnight, end = midnight + 24 * HOUR_MILLIS, allDay = 1),
        )

        val occurrences = testSubject.getOccurrences(DAY, DAY)

        assertThat(occurrences.map { it.title }).containsExactly("All day", "Timed")
        assertThat(occurrences.first().lastDay).isEqualTo(DAY)
    }

    private fun calendarRow(id: Long) = mapOf(
        Calendars._ID to id,
        Calendars.CALENDAR_ACCESS_LEVEL to Calendars.CAL_ACCESS_OWNER,
        Calendars.VISIBLE to 1,
    )

    private fun instanceRow(title: String, calendarId: Long, begin: Long, end: Long, allDay: Int = 0) = mapOf(
        Instances.EVENT_ID to 1L,
        Instances.CALENDAR_ID to calendarId,
        Instances.TITLE to title,
        Instances.BEGIN to begin,
        Instances.END to end,
        Instances.ALL_DAY to allDay,
    )
}
