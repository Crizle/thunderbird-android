package net.thunderbird.feature.calendar.internal.ui.event

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import net.thunderbird.components.ui.bolt.atom.Surface
import net.thunderbird.components.ui.bolt.atom.button.ButtonIcon
import net.thunderbird.components.ui.bolt.atom.button.ButtonText
import net.thunderbird.components.ui.bolt.atom.icon.Icons
import net.thunderbird.components.ui.bolt.atom.text.TextBodyLarge
import net.thunderbird.components.ui.bolt.atom.text.TextLabelMedium
import net.thunderbird.components.ui.bolt.atom.text.TextTitleLarge
import net.thunderbird.components.ui.bolt.organism.AlertDialog
import net.thunderbird.components.ui.bolt.organism.BasicDialog
import net.thunderbird.components.ui.bolt.organism.TopAppBarWithBackButton
import net.thunderbird.components.ui.bolt.template.Scaffold
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.calendar.internal.R
import net.thunderbird.feature.calendar.internal.domain.CalendarInfo
import net.thunderbird.feature.calendar.internal.domain.EventDraft
import net.thunderbird.feature.calendar.internal.domain.Recurrence
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.Dialog
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.Event
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.Scope
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.State
import net.thunderbird.feature.calendar.internal.ui.month.currentLocale
import net.thunderbird.feature.calendar.internal.ui.month.formatTime

@Composable
internal fun EventScreen(state: State, onEvent: (Event) -> Unit, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = { EventTopBar(state, onEvent) },
    ) { innerPadding ->
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            if (state.draft != null) {
                EventEditor(state = state, draft = state.draft, onEvent = onEvent)
            } else if (state.occurrence != null) {
                EventDetails(
                    details = state.occurrence,
                    calendar = state.calendars.firstOrNull { it.id == state.occurrence.calendarId },
                )
            }
        }
    }

    state.dialog?.let { EventDialog(it, onEvent) }
}

@Composable
private fun EventTopBar(state: State, onEvent: (Event) -> Unit) {
    val titleResId = when {
        state.draft == null -> R.string.calendar_event_title
        state.event == null -> R.string.calendar_new_event_title
        else -> R.string.calendar_edit_event_title
    }

    TopAppBarWithBackButton(
        title = stringResource(titleResId),
        onBackClick = { onEvent(Event.BackClicked) },
        actions = {
            if (state.draft != null) {
                ButtonText(
                    text = stringResource(R.string.calendar_save),
                    onClick = { onEvent(Event.SaveClicked) },
                    enabled = state.canSave,
                )
            } else if (state.canEdit) {
                ButtonIcon(
                    onClick = { onEvent(Event.DeleteClicked) },
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.calendar_delete),
                )
                ButtonText(
                    text = stringResource(R.string.calendar_edit),
                    onClick = { onEvent(Event.EditClicked) },
                )
            }
        },
    )
}

@Composable
private fun EventDetails(details: EventDraft, calendar: CalendarInfo?) {
    SelectionContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(BoltTheme.spacings.double),
            verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.double),
        ) {
            TextTitleLarge(text = details.title.ifBlank { stringResource(R.string.calendar_untitled) })
            TextBodyLarge(text = details.formatPeriod())

            val recurrence = Recurrence.fromRule(details.recurrenceRule, details.start.toLocalDate())
            if (recurrence != Recurrence.NONE) {
                Detail(R.string.calendar_repeat) { TextBodyLarge(text = stringResource(recurrence.nameResId)) }
            }
            if (details.location.isNotBlank()) {
                Detail(R.string.calendar_location) { TextBodyLarge(text = details.location) }
            }
            if (details.description.isNotBlank()) {
                Detail(R.string.calendar_description) { TextBodyLarge(text = details.description) }
            }
            if (details.reminderMinutes != null) {
                Detail(R.string.calendar_reminder) { TextBodyLarge(text = formatReminder(details.reminderMinutes)) }
            }
            if (calendar != null) {
                Detail(R.string.calendar_calendar) { CalendarName(calendar) }
            }
        }
    }
}

@Composable
private fun Detail(labelResId: Int, content: @Composable () -> Unit) {
    Column {
        TextLabelMedium(text = stringResource(labelResId), color = BoltTheme.colors.onSurfaceVariant)
        content()
    }
}

@Composable
private fun CalendarName(calendar: CalendarInfo) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(BoltTheme.spacings.double)
                .clip(BoltTheme.shapes.extraSmall)
                .background(Color(calendar.color)),
        )
        TextBodyLarge(text = calendar.name)
    }
}

@Composable
private fun EventDraft.formatPeriod(): String {
    val startDay = start.toLocalDate()
    val endDay = end.toLocalDate()

    return when {
        isAllDay && startDay == endDay -> formatDate(startDay)
        isAllDay -> "${formatDate(startDay)} – ${formatDate(endDay)}"
        startDay == endDay -> "${formatDate(startDay)}\n${formatTime(start)} – ${formatTime(end)}"
        else -> "${formatDate(startDay)}, ${formatTime(start)} –\n${formatDate(endDay)}, ${formatTime(end)}"
    }
}

@Composable
internal fun formatDate(day: LocalDate, style: FormatStyle = FormatStyle.FULL): String {
    return DateTimeFormatter.ofLocalizedDate(style).withLocale(currentLocale()).format(day)
}

@Composable
private fun EventDialog(dialog: Dialog, onEvent: (Event) -> Unit) {
    when (dialog) {
        Dialog.EDIT_SCOPE -> ScopeDialog(R.string.calendar_edit_scope_title, onEvent)

        Dialog.DELETE_SCOPE -> ScopeDialog(R.string.calendar_delete_scope_title, onEvent)

        Dialog.CONFIRM_DELETE -> ConfirmDialog(
            titleResId = R.string.calendar_delete_title,
            textResId = R.string.calendar_delete_text,
            confirmResId = R.string.calendar_delete,
            onEvent = onEvent,
        )

        Dialog.CONFIRM_DISCARD -> ConfirmDialog(
            titleResId = R.string.calendar_discard_title,
            textResId = R.string.calendar_discard_text,
            confirmResId = R.string.calendar_discard,
            onEvent = onEvent,
        )
    }
}

@Composable
private fun ScopeDialog(titleResId: Int, onEvent: (Event) -> Unit) {
    BasicDialog(
        headlineText = stringResource(titleResId),
        supportingText = stringResource(R.string.calendar_scope_text),
        onDismissRequest = { onEvent(Event.DialogDismissed) },
        content = null,
        buttons = {
            ButtonText(
                text = stringResource(R.string.calendar_scope_all),
                onClick = { onEvent(Event.ScopeSelected(Scope.ALL)) },
            )
            ButtonText(
                text = stringResource(R.string.calendar_scope_this),
                onClick = { onEvent(Event.ScopeSelected(Scope.THIS)) },
            )
        },
    )
}

@Composable
private fun ConfirmDialog(titleResId: Int, textResId: Int, confirmResId: Int, onEvent: (Event) -> Unit) {
    AlertDialog(
        title = stringResource(titleResId),
        text = stringResource(textResId),
        confirmText = stringResource(confirmResId),
        onConfirmClick = { onEvent(Event.DialogConfirmed) },
        dismissText = stringResource(R.string.calendar_cancel),
        onDismissClick = { onEvent(Event.DialogDismissed) },
        onDismissRequest = { onEvent(Event.DialogDismissed) },
    )
}
