package net.thunderbird.feature.mail.message.filter.internal.ui

import androidx.lifecycle.viewModelScope
import app.k9mail.legacy.ui.folder.DisplayFolderRepository
import app.k9mail.legacy.ui.folder.FolderNameFormatter
import java.util.UUID
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import net.thunderbird.core.ui.contract.mvi.BaseViewModel
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderType
import net.thunderbird.feature.mail.message.filter.FilterActions
import net.thunderbird.feature.mail.message.filter.FilterCondition
import net.thunderbird.feature.mail.message.filter.MessageFilter
import net.thunderbird.feature.mail.message.filter.MessageFilterRepository
import net.thunderbird.feature.mail.message.filter.MessageFilterRunner
import net.thunderbird.feature.mail.message.filter.internal.ui.MessageFiltersContract.Effect
import net.thunderbird.feature.mail.message.filter.internal.ui.MessageFiltersContract.Event
import net.thunderbird.feature.mail.message.filter.internal.ui.MessageFiltersContract.FilterFolder
import net.thunderbird.feature.mail.message.filter.internal.ui.MessageFiltersContract.State

internal class MessageFiltersViewModel(
    private val accountId: AccountId,
    private val repository: MessageFilterRepository,
    private val filterRunner: MessageFilterRunner,
    folderRepository: DisplayFolderRepository,
    private val folderNameFormatter: FolderNameFormatter,
) : BaseViewModel<State, Event, Effect>(
    initialState = State(filters = repository.getFilters(accountId).toImmutableList()),
) {
    init {
        folderRepository.getDisplayFoldersFlow(accountId, includeHiddenFolders = true)
            .onEach { displayFolders ->
                val folders = displayFolders
                    .filterNot { it.folder.isLocalOnly || it.folder.type == FolderType.INBOX }
                    .map { FilterFolder(id = it.folder.id, name = folderNameFormatter.displayName(it.folder)) }
                updateState { it.copy(folders = folders.toImmutableList()) }
            }
            .launchIn(viewModelScope)
    }

    override fun event(event: Event) {
        when (event) {
            Event.BackClicked -> goBack()
            Event.AddClicked -> updateState { it.copy(editedFilter = createFilter()) }
            is Event.FilterClicked -> updateState { it.copy(editedFilter = event.filter) }
            is Event.FilterEnabledChanged -> saveFilter(event.filter.copy(isEnabled = event.isEnabled))
            is Event.EditedFilterChanged -> updateState { it.copy(editedFilter = event.filter) }
            Event.SaveClicked -> saveEditedFilter()
            Event.DeleteClicked -> updateState { it.copy(isConfirmingDelete = true) }
            Event.DeleteConfirmed -> deleteEditedFilter()
            Event.DeleteDismissed -> updateState { it.copy(isConfirmingDelete = false) }
            is Event.MoveUpClicked -> moveUp(event.filter)
            Event.RunClicked -> updateState { it.copy(isConfirmingRun = true) }
            Event.RunConfirmed -> runFilters()
            Event.RunDismissed -> updateState { it.copy(isConfirmingRun = false) }
        }
    }

    private fun goBack() {
        if (state.value.editedFilter == null) {
            emitEffect(Effect.Close)
        } else {
            closeEditor()
        }
    }

    private fun closeEditor() {
        updateState { it.copy(editedFilter = null, isConfirmingDelete = false) }
    }

    private fun createFilter() = MessageFilter(
        id = UUID.randomUUID().toString(),
        name = "",
        conditions = listOf(FilterCondition()),
        actions = FilterActions(),
    )

    private fun saveEditedFilter() {
        val filter = state.value.editedFilter ?: return
        if (!state.value.canSave) return

        saveFilter(filter.copy(name = filter.name.trim().ifEmpty { filter.conditions.first().value.trim() }))
        closeEditor()
    }

    private fun saveFilter(filter: MessageFilter) {
        val filters = state.value.filters
        val newFilters = if (filters.any { it.id == filter.id }) {
            filters.map { if (it.id == filter.id) filter else it }
        } else {
            filters + filter
        }
        updateFilters(newFilters)
    }

    private fun deleteEditedFilter() {
        val filter = state.value.editedFilter ?: return
        updateFilters(state.value.filters.filterNot { it.id == filter.id })
        closeEditor()
    }

    private fun moveUp(filter: MessageFilter) {
        val filters = state.value.filters.toMutableList()
        val index = filters.indexOfFirst { it.id == filter.id }
        if (index < 1) return

        filters.add(index - 1, filters.removeAt(index))
        updateFilters(filters)
    }

    private fun runFilters() {
        updateState { it.copy(isConfirmingRun = false) }
        if (!state.value.canRun) return

        updateState { it.copy(isRunning = true) }
        viewModelScope.launch {
            val matchCount = filterRunner.runOnInbox(accountId)
            updateState { it.copy(isRunning = false) }
            emitEffect(Effect.ShowRunResult(matchCount))
        }
    }

    private fun updateFilters(filters: List<MessageFilter>) {
        repository.saveFilters(accountId, filters)
        updateState { it.copy(filters = filters.toImmutableList()) }
    }
}
