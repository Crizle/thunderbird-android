package net.thunderbird.feature.calendar.internal.ui.month

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import assertk.assertions.isTrue
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.ui.testing.coroutines.MainDispatcherHelper
import net.thunderbird.feature.calendar.internal.FakeCalendarRepository
import net.thunderbird.feature.calendar.internal.NOW
import net.thunderbird.feature.calendar.internal.createCalendar
import net.thunderbird.feature.calendar.internal.domain.Occurrence
import net.thunderbird.feature.calendar.internal.ui.month.CalendarContract.Effect
import net.thunderbird.feature.calendar.internal.ui.month.CalendarContract.Event

private val TODAY = LocalDate.of(2026, 12, 29)

@OptIn(ExperimentalCoroutinesApi::class)
internal class CalendarViewModelTest {
    private val mainDispatcher = MainDispatcherHelper(UnconfinedTestDispatcher())
    private val repository = FakeCalendarRepository()

    @BeforeTest
    fun setUp() = mainDispatcher.setUp()

    @AfterTest
    fun tearDown() = mainDispatcher.tearDown()

    @Test
    fun `nothing is read without permission`() {
        val testSubject = CalendarViewModel(repository) { NOW }

        testSubject.event(Event.Resumed(hasPermission = false))
        testSubject.event(Event.MonthChanged(YearMonth.of(2027, 1)))

        assertThat(testSubject.state.value.calendars).isNull()
        assertThat(repository.requestedDays).isNull()
    }

    @Test
    fun `event that ends at midnight is shown on the days before`() {
        val occurrence = createOccurrence(TODAY.atTime(20, 0), TODAY.plusDays(2).atStartOfDay())
        repository.occurrences = listOf(occurrence)

        val testSubject = createViewModel()

        assertThat(testSubject.state.value.occurrences.keys.sorted()).containsExactly(TODAY, TODAY.plusDays(1))
        assertThat(testSubject.state.value.selectedDayOccurrences).containsExactly(occurrence)
    }

    @Test
    fun `changing the month selects its first day and today returns`() {
        val testSubject = createViewModel()

        testSubject.event(Event.MonthChanged(YearMonth.of(2027, 2)))
        assertThat(testSubject.state.value.selectedDay).isEqualTo(LocalDate.of(2027, 2, 1))
        val (firstDay, lastDay) = checkNotNull(repository.requestedDays)
        assertThat(firstDay <= LocalDate.of(2027, 1, 1) && lastDay >= LocalDate.of(2027, 3, 31)).isTrue()

        testSubject.event(Event.TodayClicked)
        assertThat(testSubject.state.value.selectedDay).isEqualTo(TODAY)
    }

    @Test
    fun `changes of other apps are shown`() {
        val testSubject = createViewModel()
        assertThat(testSubject.state.value.selectedDayOccurrences).isEmpty()

        val occurrence = createOccurrence(TODAY.atTime(9, 0), TODAY.atTime(10, 0))
        repository.occurrences = listOf(occurrence)
        repository.changes.tryEmit(Unit)

        assertThat(testSubject.state.value.selectedDayOccurrences).containsExactly(occurrence)
    }

    @Test
    fun `adding an event without a writable calendar offers to create one`() = runTest {
        repository.calendars = listOf(createCalendar(isWritable = false))
        val testSubject = createViewModel()

        testSubject.event(Event.AddClicked)
        assertThat(testSubject.state.value.isCalendarListShown).isTrue()

        testSubject.event(Event.CreateCalendarClicked("Mine"))
        testSubject.effect.test {
            testSubject.event(Event.AddClicked)

            assertThat(awaitItem()).isEqualTo(Effect.AddEvent(TODAY))
        }
    }

    @Test
    fun `month grid starts on the first day of the week`() {
        val month = YearMonth.of(2026, 12)

        val mondayDays = daysOfMonthGrid(month, DayOfWeek.MONDAY)
        val sundayDays = daysOfMonthGrid(month, DayOfWeek.SUNDAY)

        assertThat(mondayDays.first()).isEqualTo(LocalDate.of(2026, 11, 30))
        assertThat(sundayDays.first()).isEqualTo(LocalDate.of(2026, 11, 29))
        assertThat(mondayDays.size).isEqualTo(42)
    }

    private fun createViewModel() = CalendarViewModel(repository) { NOW }.apply {
        event(Event.Resumed(hasPermission = true))
    }

    private fun createOccurrence(start: LocalDateTime, end: LocalDateTime) = Occurrence(
        eventId = 1,
        calendarId = 1,
        title = "Party",
        location = "",
        color = 0xFF1373D9.toInt(),
        beginMillis = 0,
        endMillis = 0,
        isAllDay = false,
        start = start,
        end = end,
    )
}
