package net.thunderbird.feature.calendar.internal.ui.month

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import net.thunderbird.components.ui.bolt.atom.DividerHorizontal
import net.thunderbird.components.ui.bolt.atom.text.TextBodyLarge
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.atom.text.TextHeadlineMedium
import net.thunderbird.components.ui.bolt.atom.text.TextTitleSmall
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.calendar.internal.R
import net.thunderbird.feature.calendar.internal.domain.Occurrence
import net.thunderbird.feature.calendar.internal.ui.month.CalendarContract.Event
import net.thunderbird.feature.calendar.internal.ui.month.CalendarContract.State

/**
 * The events of the selected day, like the Today Pane of the desktop client.
 */
@Composable
internal fun DayPane(state: State, onEvent: (Event) -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(modifier = modifier) {
        item {
            DayHeader(state.selectedDay)
            DividerHorizontal()
        }
        if (state.selectedDayOccurrences.isEmpty() && state.calendars != null) {
            item {
                TextBodyMedium(
                    text = stringResource(R.string.calendar_no_events),
                    modifier = Modifier.padding(BoltTheme.spacings.double),
                    color = BoltTheme.colors.onSurfaceVariant,
                )
            }
        }
        items(state.selectedDayOccurrences, key = { "${it.eventId}:${it.beginMillis}" }) { occurrence ->
            OccurrenceItem(
                occurrence = occurrence,
                day = state.selectedDay,
                onClick = { onEvent(Event.OccurrenceClicked(occurrence)) },
            )
            DividerHorizontal()
        }
    }
}

@Composable
private fun DayHeader(day: LocalDate) {
    val locale = currentLocale()
    val week = day.get(WeekFields.of(locale).weekOfWeekBasedYear())

    Row(
        modifier = Modifier.padding(horizontal = BoltTheme.spacings.double, vertical = BoltTheme.spacings.default),
        horizontalArrangement = Arrangement.spacedBy(BoltTheme.spacings.double),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextHeadlineMedium(text = day.dayOfMonth.toString())
        Column(modifier = Modifier.weight(1f)) {
            TextTitleSmall(text = day.format(DateTimeFormatter.ofPattern("EEEE", locale)))
            TextBodyMedium(
                text = day.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)),
                color = BoltTheme.colors.onSurfaceVariant,
            )
        }
        TextBodyMedium(
            text = stringResource(R.string.calendar_week_number, week),
            color = BoltTheme.colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun OccurrenceItem(occurrence: Occurrence, day: LocalDate, onClick: () -> Unit) {
    val time = occurrence.timeOn(day)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.fillMaxHeight().width(6.dp).background(Color(occurrence.color)))
        Column(
            modifier = Modifier.padding(horizontal = BoltTheme.spacings.double, vertical = BoltTheme.spacings.default),
        ) {
            TextBodyLarge(text = occurrence.displayTitle(), overflow = TextOverflow.Ellipsis, maxLines = 2)
            TextBodyMedium(
                text = if (occurrence.location.isBlank()) time else "$time · ${occurrence.location}",
                color = BoltTheme.colors.onSurfaceVariant,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun Occurrence.displayTitle(): String = title.ifBlank { stringResource(R.string.calendar_untitled) }

/**
 * The part of the occurrence that takes place on [day].
 */
@Composable
private fun Occurrence.timeOn(day: LocalDate): String {
    val startsBefore = firstDay < day
    val endsAfter = lastDay > day

    return when {
        isAllDay || (startsBefore && endsAfter) -> stringResource(R.string.calendar_all_day)
        startsBefore -> stringResource(R.string.calendar_until, formatTime(end))
        endsAfter -> stringResource(R.string.calendar_from, formatTime(start))
        start == end -> formatTime(start)
        else -> "${formatTime(start)} – ${formatTime(end)}"
    }
}

/**
 * Formats the time as 12 or 24 hours, depending on the setting of the device.
 */
@Composable
internal fun formatTime(time: LocalDateTime): String {
    val locale = currentLocale()
    val skeleton = if (DateFormat.is24HourFormat(LocalContext.current)) "Hm" else "hma"
    return time.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale))
}
