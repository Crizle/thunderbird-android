package net.thunderbird.feature.mail.message.filter.internal.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.fsck.k9.ui.tag.MessageTag
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import net.thunderbird.components.ui.bolt.atom.DividerHorizontal
import net.thunderbird.components.ui.bolt.atom.button.ButtonIcon
import net.thunderbird.components.ui.bolt.atom.button.ButtonText
import net.thunderbird.components.ui.bolt.atom.icon.Icons
import net.thunderbird.components.ui.bolt.atom.text.TextTitleSmall
import net.thunderbird.components.ui.bolt.molecule.input.CheckboxInput
import net.thunderbird.components.ui.bolt.molecule.input.SelectInput
import net.thunderbird.components.ui.bolt.molecule.input.TextInput
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.message.filter.FilterActions
import net.thunderbird.feature.mail.message.filter.FilterCondition
import net.thunderbird.feature.mail.message.filter.FilterDestination
import net.thunderbird.feature.mail.message.filter.FilterField
import net.thunderbird.feature.mail.message.filter.FilterOperator
import net.thunderbird.feature.mail.message.filter.MatchType
import net.thunderbird.feature.mail.message.filter.MessageFilter
import net.thunderbird.feature.mail.message.filter.internal.R
import net.thunderbird.feature.mail.message.filter.internal.ui.MessageFiltersContract.FilterFolder

// Leaves enough space for the longest operator
private const val FIELD_WEIGHT = 3f
private const val OPERATOR_WEIGHT = 4f

@Composable
internal fun MessageFilterEditor(
    filter: MessageFilter,
    folders: ImmutableList<FilterFolder>,
    onFilterChange: (MessageFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(bottom = BoltTheme.spacings.quadruple),
    ) {
        TextInput(
            text = filter.name,
            onTextChange = { onFilterChange(filter.copy(name = it)) },
            label = stringResource(R.string.message_filter_name),
        )

        SectionTitle(R.string.message_filter_section_conditions)
        EnumInput(
            options = MatchType.entries.toImmutableList(),
            selectedOption = filter.matchType,
            onOptionChange = { onFilterChange(filter.copy(matchType = it)) },
            nameResId = { it.nameResId },
        )
        filter.conditions.forEachIndexed { index, condition ->
            ConditionInput(
                condition = condition,
                canRemove = filter.conditions.size > 1,
                onConditionChange = { newCondition ->
                    val conditions = filter.conditions.mapIndexed { i, old -> if (i == index) newCondition else old }
                    onFilterChange(filter.copy(conditions = conditions))
                },
                onRemoveClick = {
                    val conditions = filter.conditions.filterIndexed { i, _ -> i != index }
                    onFilterChange(filter.copy(conditions = conditions))
                },
            )
        }
        ButtonText(
            text = stringResource(R.string.message_filter_add_condition),
            onClick = { onFilterChange(filter.copy(conditions = filter.conditions + FilterCondition())) },
            modifier = Modifier.padding(horizontal = BoltTheme.spacings.default),
        )

        SectionTitle(R.string.message_filter_section_actions)
        ActionsInput(
            actions = filter.actions,
            folders = folders,
            onActionsChange = { onFilterChange(filter.copy(actions = it)) },
        )
    }
}

@Composable
private fun SectionTitle(@StringRes titleResId: Int, modifier: Modifier = Modifier) {
    TextTitleSmall(
        text = stringResource(titleResId),
        modifier = modifier.padding(
            start = BoltTheme.spacings.double,
            end = BoltTheme.spacings.double,
            top = BoltTheme.spacings.triple,
            bottom = BoltTheme.spacings.default,
        ),
        color = BoltTheme.colors.primary,
    )
}

@Composable
private fun ConditionInput(
    condition: FilterCondition,
    canRemove: Boolean,
    onConditionChange: (FilterCondition) -> Unit,
    onRemoveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row {
            EnumInput(
                options = FilterField.entries.toImmutableList(),
                selectedOption = condition.field,
                onOptionChange = { onConditionChange(condition.copy(field = it)) },
                nameResId = { it.nameResId },
                modifier = Modifier.weight(FIELD_WEIGHT),
            )
            EnumInput(
                options = FilterOperator.entries.toImmutableList(),
                selectedOption = condition.operator,
                onOptionChange = { onConditionChange(condition.copy(operator = it)) },
                nameResId = { it.nameResId },
                modifier = Modifier.weight(OPERATOR_WEIGHT),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextInput(
                text = condition.value,
                onTextChange = { onConditionChange(condition.copy(value = it)) },
                label = stringResource(R.string.message_filter_condition_value),
                errorMessage = if (condition.value.isNotBlank() && !condition.isComplete) {
                    stringResource(R.string.message_filter_invalid_pattern)
                } else {
                    null
                },
                modifier = Modifier.weight(1f),
            )
            if (canRemove) {
                ButtonIcon(
                    onClick = onRemoveClick,
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.message_filter_remove_condition),
                )
            }
        }
        DividerHorizontal(
            modifier = Modifier.padding(
                horizontal = BoltTheme.spacings.double,
                vertical = BoltTheme.spacings.default,
            ),
        )
    }
}

@Composable
private fun ActionsInput(
    actions: FilterActions,
    folders: ImmutableList<FilterFolder>,
    onActionsChange: (FilterActions) -> Unit,
    modifier: Modifier = Modifier,
) {
    val noTag = stringResource(R.string.message_filter_tag_none)
    val tagNames = MessageTag.entries.associateWith { stringResource(it.nameResId) }

    Column(modifier = modifier) {
        SelectInput(
            options = (listOf(null) + MessageTag.entries).toImmutableList(),
            selectedOption = MessageTag.entries.firstOrNull { it.flag == actions.tag },
            onOptionChange = { onActionsChange(actions.copy(tag = it?.flag)) },
            optionToStringTransformation = { tag -> tagNames[tag] ?: noTag },
            label = stringResource(R.string.message_filter_tag),
        )
        CheckboxInput(
            text = stringResource(R.string.message_filter_add_star),
            checked = actions.addStar,
            onCheckedChange = { onActionsChange(actions.copy(addStar = it)) },
        )
        CheckboxInput(
            text = stringResource(R.string.message_filter_mark_as_read),
            checked = actions.markAsRead,
            onCheckedChange = { onActionsChange(actions.copy(markAsRead = it)) },
        )
        DestinationInput(
            destination = actions.destination,
            folders = folders,
            onDestinationChange = { onActionsChange(actions.copy(destination = it)) },
        )
    }
}

@Composable
private fun DestinationInput(
    destination: FilterDestination,
    folders: ImmutableList<FilterFolder>,
    onDestinationChange: (FilterDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val inbox = stringResource(R.string.message_filter_destination_inbox)
    val trash = stringResource(R.string.message_filter_destination_trash)
    val missingFolder = stringResource(R.string.message_filter_destination_missing)
    val options = listOf(FilterDestination.Inbox, FilterDestination.Trash) +
        folders.map { FilterDestination.Folder(it.id) }

    SelectInput(
        options = options.toImmutableList(),
        selectedOption = destination,
        onOptionChange = onDestinationChange,
        optionToStringTransformation = { option ->
            when (option) {
                FilterDestination.Inbox -> inbox
                FilterDestination.Trash -> trash
                is FilterDestination.Folder -> folders.firstOrNull { it.id == option.folderId }?.name ?: missingFolder
            }
        },
        label = stringResource(R.string.message_filter_destination),
        modifier = modifier,
    )
}

@Composable
private fun <T : Enum<T>> EnumInput(
    options: ImmutableList<T>,
    selectedOption: T,
    onOptionChange: (T) -> Unit,
    nameResId: (T) -> Int,
    modifier: Modifier = Modifier,
) {
    val names = options.associateWith { stringResource(nameResId(it)) }

    SelectInput(
        options = options,
        selectedOption = selectedOption,
        onOptionChange = onOptionChange,
        optionToStringTransformation = { names.getValue(it) },
        modifier = modifier,
    )
}

private val MatchType.nameResId: Int
    get() = when (this) {
        MatchType.ALL -> R.string.message_filter_match_all
        MatchType.ANY -> R.string.message_filter_match_any
    }

private val FilterField.nameResId: Int
    get() = when (this) {
        FilterField.FROM -> R.string.message_filter_field_from
        FilterField.SUBJECT -> R.string.message_filter_field_subject
        FilterField.TO -> R.string.message_filter_field_to
        FilterField.CC -> R.string.message_filter_field_cc
        FilterField.TO_OR_CC -> R.string.message_filter_field_to_or_cc
    }

private val FilterOperator.nameResId: Int
    get() = when (this) {
        FilterOperator.CONTAINS -> R.string.message_filter_operator_contains
        FilterOperator.DOES_NOT_CONTAIN -> R.string.message_filter_operator_does_not_contain
        FilterOperator.IS -> R.string.message_filter_operator_is
        FilterOperator.IS_NOT -> R.string.message_filter_operator_is_not
        FilterOperator.BEGINS_WITH -> R.string.message_filter_operator_begins_with
        FilterOperator.ENDS_WITH -> R.string.message_filter_operator_ends_with
        FilterOperator.MATCHES_REGEX -> R.string.message_filter_operator_matches_regex
    }
