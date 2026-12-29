package net.thunderbird.feature.calendar.internal.ui.month

import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import net.thunderbird.core.ui.contract.mvi.BaseViewModel
import net.thunderbird.feature.calendar.internal.domain.CalendarRepository
import net.thunderbird.feature.calendar.internal.domain.CurrentTime
import net.thunderbird.feature.calendar.internal.domain.Occurrence
import net.thunderbird.feature.calendar.internal.ui.month.CalendarContract.Effect
import net.thunderbird.feature.calendar.internal.ui.month.CalendarContract.Event
import net.thunderbird.feature.calendar.internal.ui.month.CalendarContract.State

/** A month grid can start up to six days before and end up to 13 days after the month. */
private const val DAYS_AROUND_MONTH = 14L

internal class CalendarViewModel(
    private val repository: CalendarRepository,
    private val currentTime: CurrentTime,
) : BaseViewModel<State, Event, Effect>(
    initialState = State(today = currentTime.now().toLocalDate()),
) {
    private var observeJob: Job? = null
    private var loadJob: Job? = null

    override fun event(event: Event) {
        when (event) {
            is Event.Resumed -> onResumed(event.hasPermission)

            Event.BackClicked -> emitEffect(Effect.Close)

            Event.TodayClicked -> selectDay(state.value.today)

            Event.AddClicked -> addEvent()

            is Event.MonthChanged -> showMonth(event.month)

            is Event.DayClicked -> selectDay(event.day)

            is Event.OccurrenceClicked -> emitEffect(Effect.OpenEvent(event.occurrence))

            Event.CalendarsClicked -> updateState { it.copy(isCalendarListShown = true) }

            Event.CalendarsDismissed -> updateState { it.copy(isCalendarListShown = false) }

            is Event.CalendarVisibilityChanged -> changeAndReload {
                repository.setCalendarVisible(event.calendar.id, event.isVisible)
            }

            is Event.CreateCalendarClicked -> changeAndReload { repository.createLocalCalendar(event.name) }
        }
    }

    private fun onResumed(hasPermission: Boolean) {
        updateState { it.copy(hasPermission = hasPermission, today = currentTime.now().toLocalDate()) }

        if (hasPermission) {
            if (observeJob == null) {
                observeJob = repository.observeChanges().onEach { load() }.launchIn(viewModelScope)
            }
            load()
        }
    }

    private fun addEvent() {
        if (state.value.hasWritableCalendar) {
            emitEffect(Effect.AddEvent(state.value.selectedDay))
        } else {
            // The list of calendars offers to create one
            updateState { it.copy(isCalendarListShown = true) }
        }
    }

    private fun showMonth(month: YearMonth) {
        val currentState = state.value
        if (month == currentState.month) return

        val today = currentState.today
        selectDay(if (YearMonth.from(today) == month) today else month.atDay(1))
    }

    private fun selectDay(day: LocalDate) {
        val oldMonth = state.value.month
        updateState { it.copy(selectedDay = day) }
        if (state.value.month != oldMonth) load()
    }

    private fun changeAndReload(change: suspend () -> Unit) {
        viewModelScope.launch {
            change()
            load()
        }
    }

    private fun load() {
        if (state.value.hasPermission != true) return

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            // Includes the neighboring months, so that they are there while swiping
            val month = state.value.month
            val firstDay = month.minusMonths(1).atDay(1).minusDays(DAYS_AROUND_MONTH)
            val lastDay = month.plusMonths(1).atEndOfMonth().plusDays(DAYS_AROUND_MONTH)

            val calendars = repository.getCalendars().toImmutableList()
            val occurrences = repository.getOccurrences(firstDay, lastDay).groupByDay(firstDay, lastDay)
            updateState { it.copy(calendars = calendars, occurrences = occurrences) }
        }
    }

    private fun List<Occurrence>.groupByDay(
        firstDay: LocalDate,
        lastDay: LocalDate,
    ): ImmutableMap<LocalDate, ImmutableList<Occurrence>> {
        val days = mutableMapOf<LocalDate, MutableList<Occurrence>>()
        for (occurrence in this) {
            var day = maxOf(occurrence.firstDay, firstDay)
            while (day <= minOf(occurrence.lastDay, lastDay)) {
                days.getOrPut(day) { mutableListOf() }.add(occurrence)
                day = day.plusDays(1)
            }
        }
        return days.mapValues { (_, occurrences) -> occurrences.toImmutableList() }.toImmutableMap()
    }
}
