package net.thunderbird.feature.calendar.internal.ui.event

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.FormatStyle
import kotlinx.collections.immutable.toImmutableList
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.atom.textfield.TextFieldOutlinedFakeSelect
import net.thunderbird.components.ui.bolt.molecule.input.SelectInput
import net.thunderbird.components.ui.bolt.molecule.input.SwitchInput
import net.thunderbird.components.ui.bolt.molecule.input.TextInput
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.calendar.internal.R
import net.thunderbird.feature.calendar.internal.domain.EventDraft
import net.thunderbird.feature.calendar.internal.domain.Recurrence
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.Event
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.Scope
import net.thunderbird.feature.calendar.internal.ui.event.EventContract.State
import net.thunderbird.feature.calendar.internal.ui.month.formatTime

private const val MINUTES_PER_HOUR = 60
private const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR
private const val DATE_WEIGHT = 3f
private const val TIME_WEIGHT = 2f

@Suppress("MagicNumber")
private val REMINDER_OPTIONS = listOf(0, 5, 10, 15, 30, MINUTES_PER_HOUR, 2 * MINUTES_PER_HOUR, MINUTES_PER_DAY)

@Composable
internal fun EventEditor(state: State, draft: EventDraft, onEvent: (Event) -> Unit, modifier: Modifier = Modifier) {
    val onDraftChange = { newDraft: EventDraft -> onEvent(Event.DraftChanged(newDraft)) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(vertical = BoltTheme.spacings.default),
    ) {
        if (state.event?.isRecurring == true && state.scope == Scope.ALL) {
            TextBodyMedium(
                text = stringResource(R.string.calendar_edit_all_hint),
                modifier = Modifier.padding(horizontal = BoltTheme.spacings.double),
                color = BoltTheme.colors.onSurfaceVariant,
            )
        }
        TextInput(
            text = draft.title,
            onTextChange = { onDraftChange(draft.copy(title = it)) },
            label = stringResource(R.string.calendar_event_name),
        )
        TextInput(
            text = draft.location,
            onTextChange = { onDraftChange(draft.copy(location = it)) },
            label = stringResource(R.string.calendar_location),
        )
        PeriodInput(draft, state.isEndBeforeStart, onDraftChange)
        if (state.scope == Scope.ALL) {
            RecurrenceInput(draft, onDraftChange)
        }
        ReminderInput(draft, onDraftChange)
        if (state.event == null) {
            CalendarInput(state, draft, onDraftChange)
        }
        TextInput(
            text = draft.description,
            onTextChange = { onDraftChange(draft.copy(description = it)) },
            label = stringResource(R.string.calendar_description),
            isSingleLine = false,
        )
    }
}

@Composable
private fun ColumnScope.PeriodInput(draft: EventDraft, isEndBeforeStart: Boolean, onDraftChange: (EventDraft) -> Unit) {
    SwitchInput(
        text = stringResource(R.string.calendar_all_day),
        checked = draft.isAllDay,
        onCheckedChange = { onDraftChange(draft.copy(isAllDay = it)) },
    )
    DateTimeInput(
        dateLabel = stringResource(R.string.calendar_start),
        value = draft.start,
        showTime = !draft.isAllDay,
        onValueChange = { onDraftChange(draft.copy(start = it)) },
    )
    DateTimeInput(
        dateLabel = stringResource(R.string.calendar_end),
        value = draft.end,
        showTime = !draft.isAllDay,
        onValueChange = { onDraftChange(draft.copy(end = it)) },
    )
    if (isEndBeforeStart) {
        TextBodyMedium(
            text = stringResource(R.string.calendar_end_before_start),
            modifier = Modifier.padding(horizontal = BoltTheme.spacings.double),
            color = BoltTheme.colors.error,
        )
    }
}

@Composable
private fun DateTimeInput(
    dateLabel: String,
    value: LocalDateTime,
    showTime: Boolean,
    onValueChange: (LocalDateTime) -> Unit,
) {
    val context = LocalContext.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = BoltTheme.spacings.double, vertical = BoltTheme.spacings.default),
        horizontalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default),
    ) {
        TextFieldOutlinedFakeSelect(
            text = formatDate(value.toLocalDate(), FormatStyle.MEDIUM),
            onClick = {
                context.pickDate(value.toLocalDate()) { onValueChange(LocalDateTime.of(it, value.toLocalTime())) }
            },
            modifier = Modifier.weight(DATE_WEIGHT),
            label = dateLabel,
        )
        if (showTime) {
            TextFieldOutlinedFakeSelect(
                text = formatTime(value),
                onClick = {
                    context.pickTime(value.toLocalTime()) { onValueChange(LocalDateTime.of(value.toLocalDate(), it)) }
                },
                modifier = Modifier.weight(TIME_WEIGHT),
                label = stringResource(R.string.calendar_time),
            )
        }
    }
}

private fun Context.pickDate(value: LocalDate, onPick: (LocalDate) -> Unit) {
    // DatePickerDialog counts months from 0
    DatePickerDialog(
        this,
        { _, year, month, day -> onPick(LocalDate.of(year, month + 1, day)) },
        value.year,
        value.monthValue - 1,
        value.dayOfMonth,
    ).show()
}

private fun Context.pickTime(value: LocalTime, onPick: (LocalTime) -> Unit) {
    TimePickerDialog(
        this,
        { _, hour, minute -> onPick(LocalTime.of(hour, minute)) },
        value.hour,
        value.minute,
        DateFormat.is24HourFormat(this),
    ).show()
}

@Composable
private fun RecurrenceInput(draft: EventDraft, onDraftChange: (EventDraft) -> Unit) {
    val selected = Recurrence.fromRule(draft.recurrenceRule, draft.start.toLocalDate())
    val names = Recurrence.entries.associateWith { stringResource(it.nameResId) }

    SelectInput(
        options = Recurrence.entries.filter { it != Recurrence.CUSTOM || it == selected }.toImmutableList(),
        selectedOption = selected,
        onOptionChange = { if (it != selected) onDraftChange(draft.copy(recurrenceRule = it.rule)) },
        optionToStringTransformation = { names.getValue(it) },
        label = stringResource(R.string.calendar_repeat),
    )
}

@Composable
private fun ReminderInput(draft: EventDraft, onDraftChange: (EventDraft) -> Unit) {
    val options = listOf(null) + (REMINDER_OPTIONS + listOfNotNull(draft.reminderMinutes)).distinct().sorted()
    val names = options.associateWith { formatReminder(it) }

    SelectInput(
        options = options.toImmutableList(),
        selectedOption = draft.reminderMinutes,
        onOptionChange = { onDraftChange(draft.copy(reminderMinutes = it)) },
        optionToStringTransformation = { names.getValue(it) },
        label = stringResource(R.string.calendar_reminder),
    )
}

@Composable
private fun CalendarInput(state: State, draft: EventDraft, onDraftChange: (EventDraft) -> Unit) {
    val calendars = state.writableCalendars

    SelectInput(
        options = calendars.toImmutableList(),
        selectedOption = calendars.first { it.id == draft.calendarId },
        onOptionChange = { onDraftChange(draft.copy(calendarId = it.id)) },
        optionToStringTransformation = { "${it.name} (${it.accountName})" },
        label = stringResource(R.string.calendar_calendar),
    )
}

@Composable
internal fun formatReminder(minutes: Int?): String = when {
    minutes == null -> stringResource(R.string.calendar_reminder_none)

    minutes <= 0 -> stringResource(R.string.calendar_reminder_at_start)

    minutes % MINUTES_PER_DAY == 0 -> (minutes / MINUTES_PER_DAY).let {
        pluralStringResource(R.plurals.calendar_reminder_days, it, it)
    }

    minutes % MINUTES_PER_HOUR == 0 -> (minutes / MINUTES_PER_HOUR).let {
        pluralStringResource(R.plurals.calendar_reminder_hours, it, it)
    }

    else -> pluralStringResource(R.plurals.calendar_reminder_minutes, minutes, minutes)
}

internal val Recurrence.nameResId: Int
    get() = when (this) {
        Recurrence.NONE -> R.string.calendar_repeat_none
        Recurrence.DAILY -> R.string.calendar_repeat_daily
        Recurrence.WEEKLY -> R.string.calendar_repeat_weekly
        Recurrence.EVERY_TWO_WEEKS -> R.string.calendar_repeat_every_two_weeks
        Recurrence.MONTHLY -> R.string.calendar_repeat_monthly
        Recurrence.YEARLY -> R.string.calendar_repeat_yearly
        Recurrence.CUSTOM -> R.string.calendar_repeat_custom
    }
