package net.thunderbird.feature.mail.message.filter.internal.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.collections.immutable.ImmutableList
import net.thunderbird.components.ui.bolt.atom.DividerHorizontal
import net.thunderbird.components.ui.bolt.atom.Surface
import net.thunderbird.components.ui.bolt.atom.Switch
import net.thunderbird.components.ui.bolt.atom.button.ButtonIcon
import net.thunderbird.components.ui.bolt.atom.button.ButtonText
import net.thunderbird.components.ui.bolt.atom.icon.Icons
import net.thunderbird.components.ui.bolt.atom.text.TextBodyLarge
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.organism.AlertDialog
import net.thunderbird.components.ui.bolt.organism.TopAppBar
import net.thunderbird.components.ui.bolt.template.Scaffold
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.message.filter.MessageFilter
import net.thunderbird.feature.mail.message.filter.internal.R
import net.thunderbird.feature.mail.message.filter.internal.ui.MessageFiltersContract.Event
import net.thunderbird.feature.mail.message.filter.internal.ui.MessageFiltersContract.State

@Composable
internal fun MessageFiltersScreen(
    state: State,
    onEvent: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { MessageFiltersTopBar(state, onEvent) },
    ) { innerPadding ->
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            if (state.editedFilter == null) {
                MessageFilterList(state.filters, state.canRun, onEvent)
            } else {
                MessageFilterEditor(
                    filter = state.editedFilter,
                    folders = state.folders,
                    onFilterChange = { onEvent(Event.EditedFilterChanged(it)) },
                )
            }
        }
    }

    if (state.isConfirmingDelete) {
        AlertDialog(
            title = stringResource(R.string.message_filter_delete_title),
            text = stringResource(R.string.message_filter_delete_text),
            confirmText = stringResource(R.string.message_filter_delete),
            onConfirmClick = { onEvent(Event.DeleteConfirmed) },
            dismissText = stringResource(R.string.message_filter_cancel),
            onDismissClick = { onEvent(Event.DeleteDismissed) },
            onDismissRequest = { onEvent(Event.DeleteDismissed) },
        )
    }

    if (state.isConfirmingRun) {
        AlertDialog(
            title = stringResource(R.string.message_filter_run_title),
            text = stringResource(R.string.message_filter_run_text),
            confirmText = stringResource(R.string.message_filter_run_confirm),
            onConfirmClick = { onEvent(Event.RunConfirmed) },
            dismissText = stringResource(R.string.message_filter_cancel),
            onDismissClick = { onEvent(Event.RunDismissed) },
            onDismissRequest = { onEvent(Event.RunDismissed) },
        )
    }
}

@Composable
private fun MessageFiltersTopBar(
    state: State,
    onEvent: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isEditing = state.editedFilter != null
    val titleResId = when {
        !isEditing -> R.string.message_filter_title
        state.isNewFilter -> R.string.message_filter_new_title
        else -> R.string.message_filter_edit_title
    }

    TopAppBar(
        title = stringResource(titleResId),
        modifier = modifier,
        navigationIcon = {
            ButtonIcon(
                onClick = { onEvent(Event.BackClicked) },
                imageVector = Icons.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.message_filter_back),
            )
        },
        actions = {
            if (isEditing) {
                if (!state.isNewFilter) {
                    ButtonIcon(
                        onClick = { onEvent(Event.DeleteClicked) },
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = stringResource(R.string.message_filter_delete),
                    )
                }
                ButtonText(
                    text = stringResource(R.string.message_filter_save),
                    onClick = { onEvent(Event.SaveClicked) },
                    enabled = state.canSave,
                )
            } else {
                ButtonIcon(
                    onClick = { onEvent(Event.AddClicked) },
                    imageVector = Icons.Outlined.Add,
                    contentDescription = stringResource(R.string.message_filter_add),
                )
            }
        },
    )
}

@Composable
private fun MessageFilterList(
    filters: ImmutableList<MessageFilter>,
    canRun: Boolean,
    onEvent: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = BoltTheme.spacings.quadruple),
    ) {
        item {
            Column(modifier = Modifier.padding(BoltTheme.spacings.double)) {
                TextBodyMedium(
                    text = stringResource(R.string.message_filter_description),
                    color = BoltTheme.colors.onSurfaceVariant,
                )
                if (filters.isEmpty()) {
                    ButtonText(
                        text = stringResource(R.string.message_filter_add),
                        onClick = { onEvent(Event.AddClicked) },
                    )
                } else {
                    ButtonText(
                        text = stringResource(R.string.message_filter_run),
                        onClick = { onEvent(Event.RunClicked) },
                        enabled = canRun,
                    )
                }
            }
        }
        itemsIndexed(filters, key = { _, filter -> filter.id }) { index, filter ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEvent(Event.FilterClicked(filter)) }
                    .padding(horizontal = BoltTheme.spacings.double, vertical = BoltTheme.spacings.default),
                horizontalArrangement = Arrangement.spacedBy(BoltTheme.spacings.double),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextBodyLarge(
                    text = filter.name,
                    modifier = Modifier.weight(1f),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 2,
                )
                if (index > 0) {
                    ButtonIcon(
                        onClick = { onEvent(Event.MoveUpClicked(filter)) },
                        imageVector = Icons.Outlined.ExpandLess,
                        contentDescription = stringResource(R.string.message_filter_move_up),
                    )
                }
                Switch(
                    checked = filter.isEnabled,
                    onCheckedChange = { onEvent(Event.FilterEnabledChanged(filter, it)) },
                )
            }
            DividerHorizontal()
        }
    }
}
