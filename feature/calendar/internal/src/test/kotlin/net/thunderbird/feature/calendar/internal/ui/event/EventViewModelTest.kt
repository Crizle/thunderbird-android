package net.thunderbird.feature.calendar.internal.ui.event

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.ui.testing.coroutines.MainDispatcherHelper
import net.thunderbird.feature.calendar.internal.FakeCalendarRepository
import net.thunderbird.feature.calendar.internal.NOW
import net.thunderbird.feature.calendar.internal.ZONE
import net.thunderbird.feature.calendar.internal.createCalendar
import net.thunderbird.feature.calendar.internal.domain.EventDraft
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.Dialog
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.Effect
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.Event
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.Scope
import net.thunderbird.feature.calendar.internal.domain.Event as CalendarEvent

private val DAY = LocalDate.of(2026, 12, 29)
private const val HOUR_MILLIS = 3_600_000L
private const val DAY_MILLIS = 24 * HOUR_MILLIS

@OptIn(ExperimentalCoroutinesApi::class)
internal class EventViewModelTest {
    private val mainDispatcher = MainDispatcherHelper(UnconfinedTestDispatcher())
    private val repository = FakeCalendarRepository()
    private val details = EventDraft(
        calendarId = 1,
        title = "Stand-up",
        start = DAY.atTime(10, 0),
        end = DAY.atTime(11, 0),
        zone = ZONE,
    )
    private val series = CalendarEvent(5, details.copy(recurrenceRule = "FREQ=WEEKLY;BYDAY=TU"), isException = false)

    /** The second occurrence of [series]. */
    private val beginMillis = details.start.toInstant(ZoneOffset.UTC).toEpochMilli() + 7 * DAY_MILLIS

    @BeforeTest
    fun setUp() = mainDispatcher.setUp()

    @AfterTest
    fun tearDown() = mainDispatcher.tearDown()

    @Test
    fun `new event starts at the next full hour in a writable calendar`() = runTest {
        repository.calendars = listOf(createCalendar(1, isWritable = false), createCalendar(2))
        val testSubject = createViewModel(EventArguments.New(DAY))

        val draft = checkNotNull(testSubject.state.value.draft)
        assertThat(draft.calendarId).isEqualTo(2)
        assertThat(draft.start).isEqualTo(DAY.atTime(13, 0))
        assertThat(draft.end).isEqualTo(DAY.atTime(14, 0))

        testSubject.effect.test {
            testSubject.event(Event.DraftChanged(draft.copy(title = "Lunch")))
            testSubject.event(Event.SaveClicked)

            assertThat(awaitItem()).isEqualTo(Effect.Close)
        }
        assertThat(repository.calls).containsExactly("create")
        assertThat(repository.savedDraft).isEqualTo(draft.copy(title = "Lunch"))
    }

    @Test
    fun `moving the start moves the end but an early end can't be saved`() {
        val testSubject = createViewModel(EventArguments.New(DAY))
        val draft = checkNotNull(testSubject.state.value.draft)

        testSubject.event(Event.DraftChanged(draft.copy(start = draft.start.plusDays(2))))

        val movedDraft = checkNotNull(testSubject.state.value.draft)
        assertThat(movedDraft.end).isEqualTo(draft.end.plusDays(2))

        testSubject.event(Event.DraftChanged(movedDraft.copy(end = draft.end)))
        testSubject.event(Event.SaveClicked)

        assertThat(testSubject.state.value.canSave).isFalse()
        assertThat(repository.calls).isEmpty()
    }

    @Test
    fun `editing only this event uses the date of the occurrence`() {
        val testSubject = createSeriesViewModel()

        testSubject.event(Event.EditClicked)
        assertThat(testSubject.state.value.dialog).isEqualTo(Dialog.EDIT_SCOPE)
        testSubject.event(Event.ScopeSelected(Scope.THIS))
        assertThat(testSubject.state.value.draft?.start).isEqualTo(DAY.plusDays(7).atTime(10, 0))
        testSubject.event(Event.SaveClicked)

        assertThat(repository.calls).containsExactly("update 5 at $beginMillis")
    }

    @Test
    fun `moving all events adapts the rule`() {
        val testSubject = createSeriesViewModel()

        testSubject.event(Event.EditClicked)
        testSubject.event(Event.ScopeSelected(Scope.ALL))
        val draft = checkNotNull(testSubject.state.value.draft)
        assertThat(draft.start).isEqualTo(DAY.atTime(10, 0))
        testSubject.event(Event.DraftChanged(draft.copy(start = draft.start.plusDays(1))))
        testSubject.event(Event.SaveClicked)

        assertThat(repository.calls).containsExactly("update 5")
        assertThat(repository.savedDraft?.recurrenceRule).isEqualTo("FREQ=WEEKLY;BYDAY=WE")
    }

    @Test
    fun `deleting asks first`() {
        val testSubject = createSeriesViewModel()

        testSubject.event(Event.DeleteClicked)
        assertThat(testSubject.state.value.dialog).isEqualTo(Dialog.DELETE_SCOPE)
        assertThat(repository.calls).isEmpty()
        testSubject.event(Event.ScopeSelected(Scope.THIS))

        assertThat(repository.calls).containsExactly("delete 5 at $beginMillis")
    }

    @Test
    fun `deleting a single event needs a confirmation`() {
        repository.event = CalendarEvent(5, details, isException = false)
        val testSubject = createViewModel(EventArguments.Existing(5, beginMillis, beginMillis + HOUR_MILLIS))

        testSubject.event(Event.DeleteClicked)
        assertThat(testSubject.state.value.dialog).isEqualTo(Dialog.CONFIRM_DELETE)
        testSubject.event(Event.DialogDismissed)
        assertThat(repository.calls).isEmpty()

        testSubject.event(Event.DeleteClicked)
        testSubject.event(Event.DialogConfirmed)
        assertThat(repository.calls).containsExactly("delete 5")
    }

    @Test
    fun `going back asks before it discards changes`() {
        val testSubject = createSeriesViewModel()
        testSubject.event(Event.EditClicked)
        testSubject.event(Event.ScopeSelected(Scope.THIS))
        val draft = checkNotNull(testSubject.state.value.draft)

        testSubject.event(Event.DraftChanged(draft.copy(title = "Changed")))
        testSubject.event(Event.BackClicked)
        assertThat(testSubject.state.value.dialog).isEqualTo(Dialog.CONFIRM_DISCARD)
        testSubject.event(Event.DialogConfirmed)

        assertThat(testSubject.state.value.draft).isNull()
        assertThat(testSubject.state.value.occurrence).isNotNull()
        assertThat(repository.calls).isEmpty()
    }

    @Test
    fun `event in a read-only calendar can't be edited`() {
        repository.calendars = listOf(createCalendar(1, isWritable = false), createCalendar(2))

        assertThat(createSeriesViewModel().state.value.canEdit).isFalse()
    }

    @Test
    fun `failed change keeps the editor open`() = runTest {
        repository.error = IllegalStateException()
        val testSubject = createViewModel(EventArguments.New(DAY))

        testSubject.effect.test {
            testSubject.event(Event.SaveClicked)

            assertThat(awaitItem()).isEqualTo(Effect.ShowError)
        }
        assertThat(testSubject.state.value.canSave).isTrue()
    }

    private fun createSeriesViewModel(): EventViewModel {
        repository.event = series
        return createViewModel(EventArguments.Existing(5, beginMillis, beginMillis + HOUR_MILLIS))
    }

    private fun createViewModel(arguments: EventArguments) = EventViewModel(arguments, repository, { NOW })
}
