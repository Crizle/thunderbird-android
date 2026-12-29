package net.thunderbird.feature.calendar.internal.ui.event

import androidx.lifecycle.viewModelScope
import java.time.Duration
import java.time.LocalDate
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import net.thunderbird.core.ui.contract.mvi.BaseViewModel
import net.thunderbird.feature.calendar.internal.data.EventTime
import net.thunderbird.feature.calendar.internal.domain.CalendarRepository
import net.thunderbird.feature.calendar.internal.domain.CurrentTime
import net.thunderbird.feature.calendar.internal.domain.EventDraft
import net.thunderbird.feature.calendar.internal.domain.moveRecurrenceRule
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.Dialog
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.Effect
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.Event
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.Scope
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.State

private const val DEFAULT_REMINDER_MINUTES = 15
private const val LAST_HOUR = 23

@Suppress("TooManyFunctions")
internal class EventViewModel(
    private val arguments: EventArguments,
    private val repository: CalendarRepository,
    private val currentTime: CurrentTime,
) : BaseViewModel<State, Event, Effect>(initialState = State()) {
    init {
        viewModelScope.launch {
            val calendars = repository.getCalendars().toImmutableList()
            updateState { it.copy(calendars = calendars) }

            when (arguments) {
                is EventArguments.New -> openNewEvent(arguments.day)
                is EventArguments.Existing -> loadEvent(arguments)
            }
        }
    }

    override fun event(event: Event) {
        when (event) {
            Event.BackClicked -> goBack()
            Event.EditClicked -> onEditClicked()
            Event.DeleteClicked -> onDeleteClicked()
            Event.SaveClicked -> save()
            is Event.DraftChanged -> changeDraft(event.draft)
            is Event.ScopeSelected -> onScopeSelected(event.scope)
            Event.DialogConfirmed -> onDialogConfirmed()
            Event.DialogDismissed -> updateState { it.copy(dialog = null) }
        }
    }

    private fun openNewEvent(day: LocalDate) {
        val calendars = state.value.writableCalendars
        val calendar = calendars.firstOrNull { it.isVisible } ?: calendars.firstOrNull()
        if (calendar == null) {
            emitEffect(Effect.Close)
            return
        }

        val now = currentTime.now()
        val start = day.atTime(minOf(now.hour + 1, LAST_HOUR), 0)
        val draft = EventDraft(
            calendarId = calendar.id,
            start = start,
            end = start.plusHours(1),
            zone = now.zone,
            reminderMinutes = DEFAULT_REMINDER_MINUTES,
        )
        openEditor(draft, Scope.ALL)
    }

    private suspend fun loadEvent(arguments: EventArguments.Existing) {
        val event = repository.getEvent(arguments.eventId)
        if (event == null) {
            // Another app or a sync has deleted it
            emitEffect(Effect.Close)
            return
        }

        val time = EventTime(arguments.beginMillis, arguments.endMillis, event.details.isAllDay)
        val zone = currentTime.now().zone
        val occurrence = event.details.copy(start = time.start(zone), end = time.end(zone))
        updateState { it.copy(event = event, occurrence = occurrence) }
    }

    private fun openEditor(draft: EventDraft, scope: Scope) {
        updateState { it.copy(draft = draft, originalDraft = draft, scope = scope, dialog = null) }
    }

    private fun goBack() {
        val currentState = state.value
        when {
            currentState.draft != currentState.originalDraft -> {
                updateState { it.copy(dialog = Dialog.CONFIRM_DISCARD) }
            }

            else -> closeEditor()
        }
    }

    private fun closeEditor() {
        if (state.value.draft == null || state.value.event == null) {
            emitEffect(Effect.Close)
        } else {
            updateState { it.copy(draft = null, originalDraft = null, dialog = null) }
        }
    }

    private fun onEditClicked() {
        val event = state.value.event ?: return
        if (event.isRecurring) {
            updateState { it.copy(dialog = Dialog.EDIT_SCOPE) }
        } else {
            openEditor(event.details, Scope.ALL)
        }
    }

    private fun onDeleteClicked() {
        val event = state.value.event ?: return
        updateState { it.copy(dialog = if (event.isRecurring) Dialog.DELETE_SCOPE else Dialog.CONFIRM_DELETE) }
    }

    private fun onScopeSelected(scope: Scope) {
        val currentState = state.value
        val event = currentState.event ?: return
        val occurrence = currentState.occurrence ?: return

        when (currentState.dialog) {
            Dialog.EDIT_SCOPE -> openEditor(if (scope == Scope.THIS) occurrence else event.details, scope)
            Dialog.DELETE_SCOPE -> delete(scope)
            else -> Unit
        }
    }

    private fun onDialogConfirmed() {
        when (state.value.dialog) {
            Dialog.CONFIRM_DELETE -> delete(Scope.ALL)
            Dialog.CONFIRM_DISCARD -> closeEditor()
            else -> Unit
        }
    }

    private fun changeDraft(draft: EventDraft) {
        val oldDraft = state.value.draft ?: return
        // Moving the start moves the whole event
        val newDraft = if (draft.start != oldDraft.start && draft.end == oldDraft.end) {
            draft.copy(end = oldDraft.end + Duration.between(oldDraft.start, draft.start))
        } else {
            draft
        }
        updateState { it.copy(draft = newDraft) }
    }

    private fun save() {
        val currentState = state.value
        val draft = currentState.draft?.takeIf { currentState.canSave } ?: return
        val originalDraft = currentState.originalDraft ?: return

        val event = currentState.event
        changeAndClose {
            when {
                event == null -> repository.createEvent(draft)
                currentState.scope == Scope.THIS -> repository.updateOccurrence(event, occurrenceMillis(), draft)
                else -> repository.updateEvent(event, draft.withMovedRecurrence(originalDraft))
            }
        }
    }

    private fun EventDraft.withMovedRecurrence(originalDraft: EventDraft): EventDraft {
        val rule = recurrenceRule
        return if (rule == null || rule != originalDraft.recurrenceRule) {
            this
        } else {
            copy(
                recurrenceRule = moveRecurrenceRule(
                    rule = rule,
                    oldDay = originalDraft.start.toLocalDate(),
                    newDay = start.toLocalDate(),
                ),
            )
        }
    }

    private fun delete(scope: Scope) {
        val event = state.value.event ?: return
        updateState { it.copy(dialog = null) }
        changeAndClose {
            when (scope) {
                Scope.THIS -> repository.deleteOccurrence(event, occurrenceMillis())
                Scope.ALL -> repository.deleteEvent(event)
            }
        }
    }

    private fun occurrenceMillis(): Long = (arguments as EventArguments.Existing).beginMillis

    @Suppress("TooGenericExceptionCaught")
    private fun changeAndClose(change: suspend () -> Unit) {
        updateState { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                change()
                emitEffect(Effect.Close)
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                // The calendar storage is another app and reports all kinds of problems this way
                updateState { it.copy(isSaving = false) }
                emitEffect(Effect.ShowError)
            }
        }
    }
}
