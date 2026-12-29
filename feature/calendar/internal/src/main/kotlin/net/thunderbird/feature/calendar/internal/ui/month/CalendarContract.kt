package net.thunderbird.feature.calendar.internal.ui.month

import java.time.LocalDate
import java.time.YearMonth
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import net.thunderbird.feature.calendar.internal.domain.CalendarInfo
import net.thunderbird.feature.calendar.internal.domain.Occurrence

internal interface CalendarContract {
    /**
     * @property hasPermission `null` until the permission has been checked.
     * @property calendars `null` until the calendars have been loaded.
     */
    data class State(
        val today: LocalDate,
        val selectedDay: LocalDate = today,
        val hasPermission: Boolean? = null,
        val calendars: ImmutableList<CalendarInfo>? = null,
        val occurrences: ImmutableMap<LocalDate, ImmutableList<Occurrence>> = persistentMapOf(),
        val isCalendarListShown: Boolean = false,
    ) {
        val month: YearMonth
            get() = YearMonth.from(selectedDay)

        val selectedDayOccurrences: ImmutableList<Occurrence>
            get() = occurrences[selectedDay] ?: persistentListOf()

        val hasWritableCalendar: Boolean
            get() = calendars.orEmpty().any { it.isWritable }
    }

    sealed interface Event {
        /** The screen became visible. */
        data class Resumed(val hasPermission: Boolean) : Event
        data object BackClicked : Event
        data object TodayClicked : Event
        data object AddClicked : Event
        data class MonthChanged(val month: YearMonth) : Event
        data class DayClicked(val day: LocalDate) : Event
        data class OccurrenceClicked(val occurrence: Occurrence) : Event
        data object CalendarsClicked : Event
        data object CalendarsDismissed : Event
        data class CalendarVisibilityChanged(val calendar: CalendarInfo, val isVisible: Boolean) : Event
        data class CreateCalendarClicked(val name: String) : Event
    }

    sealed interface Effect {
        data object Close : Effect
        data class AddEvent(val day: LocalDate) : Effect
        data class OpenEvent(val occurrence: Occurrence) : Effect
    }
}
