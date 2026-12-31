package net.thunderbird.feature.mail.message.filter.internal.ui

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.message.filter.MessageFilter

internal interface MessageFiltersContract {
    /**
     * @property editedFilter The filter that is open in the editor, or `null` if the list of filters is shown.
     */
    data class State(
        val filters: ImmutableList<MessageFilter> = persistentListOf(),
        val folders: ImmutableList<FilterFolder> = persistentListOf(),
        val editedFilter: MessageFilter? = null,
        val isConfirmingDelete: Boolean = false,
        val isConfirmingRun: Boolean = false,
        val isRunning: Boolean = false,
    ) {
        val canRun: Boolean
            get() = !isRunning && filters.any { it.isEnabled }

        val isNewFilter: Boolean
            get() = editedFilter != null && filters.none { it.id == editedFilter.id }

        val canSave: Boolean
            get() = editedFilter != null &&
                editedFilter.conditions.isNotEmpty() &&
                editedFilter.conditions.all { it.isComplete } &&
                !editedFilter.actions.isEmpty
    }

    data class FilterFolder(val id: FolderId, val name: String)

    sealed interface Event {
        data object BackClicked : Event
        data object AddClicked : Event
        data class FilterClicked(val filter: MessageFilter) : Event
        data class FilterEnabledChanged(val filter: MessageFilter, val isEnabled: Boolean) : Event
        data class EditedFilterChanged(val filter: MessageFilter) : Event
        data object SaveClicked : Event
        data object DeleteClicked : Event
        data object DeleteConfirmed : Event
        data object DeleteDismissed : Event
        data class MoveUpClicked(val filter: MessageFilter) : Event
        data object RunClicked : Event
        data object RunConfirmed : Event
        data object RunDismissed : Event
    }

    sealed interface Effect {
        data object Close : Effect
        data class ShowRunResult(val matchCount: Int) : Effect
    }
}
