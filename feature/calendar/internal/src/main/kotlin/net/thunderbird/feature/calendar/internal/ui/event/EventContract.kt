package net.thunderbird.feature.calendar.internal.ui.event

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import net.thunderbird.feature.calendar.internal.domain.CalendarInfo
import net.thunderbird.feature.calendar.internal.domain.EventDraft
import net.thunderbird.feature.calendar.internal.domain.Event as CalendarEvent

internal interface EventContract {
    /**
     * @property event The existing event, or `null` for a new one.
     * @property occurrence The details of the occurrence that was opened.
     * @property draft The details in the editor, or `null` if the editor isn't open.
     * @property originalDraft What [draft] was when the editor was opened.
     */
    data class State(
        val calendars: ImmutableList<CalendarInfo> = persistentListOf(),
        val event: CalendarEvent? = null,
        val occurrence: EventDraft? = null,
        val draft: EventDraft? = null,
        val originalDraft: EventDraft? = null,
        val scope: Scope = Scope.ALL,
        val dialog: Dialog? = null,
        val isSaving: Boolean = false,
    ) {
        val writableCalendars: List<CalendarInfo>
            get() = calendars.filter { it.isWritable }

        val canEdit: Boolean
            get() = writableCalendars.any { it.id == occurrence?.calendarId }

        val isEndBeforeStart: Boolean
            get() = draft != null && if (draft.isAllDay) {
                draft.end.toLocalDate() < draft.start.toLocalDate()
            } else {
                draft.end < draft.start
            }

        val canSave: Boolean
            get() = draft != null && !isEndBeforeStart && !isSaving
    }

    /**
     * Whether a change is for one occurrence or for all of them.
     */
    enum class Scope {
        THIS,
        ALL,
    }

    enum class Dialog {
        EDIT_SCOPE,
        DELETE_SCOPE,
        CONFIRM_DELETE,
        CONFIRM_DISCARD,
    }

    sealed interface Event {
        data object BackClicked : Event
        data object EditClicked : Event
        data object DeleteClicked : Event
        data object SaveClicked : Event
        data class DraftChanged(val draft: EventDraft) : Event
        data class ScopeSelected(val scope: Scope) : Event
        data object DialogConfirmed : Event
        data object DialogDismissed : Event
    }

    sealed interface Effect {
        data object Close : Effect
        data object ShowError : Effect
    }
}
