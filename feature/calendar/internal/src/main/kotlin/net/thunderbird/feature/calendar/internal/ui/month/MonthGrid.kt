package net.thunderbird.feature.calendar.internal.ui.month

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import net.thunderbird.components.ui.bolt.atom.text.TextLabelSmall
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.calendar.internal.R
import net.thunderbird.feature.calendar.internal.domain.Occurrence

private const val DAYS_PER_WEEK = 7
private const val WEEKS = 6
private const val LIGHT_COLOR_LUMINANCE = 0.4f
private val LINE_HEIGHT = 16.sp

/**
 * Returns the days of the six weeks that contain [month].
 */
internal fun daysOfMonthGrid(month: YearMonth, firstDayOfWeek: DayOfWeek): List<LocalDate> {
    val firstOfMonth = month.atDay(1)
    val daysBefore = (firstOfMonth.dayOfWeek.value - firstDayOfWeek.value + DAYS_PER_WEEK) % DAYS_PER_WEEK
    val firstDay = firstOfMonth.minusDays(daysBefore.toLong())
    return List(WEEKS * DAYS_PER_WEEK) { firstDay.plusDays(it.toLong()) }
}

/**
 * The language and region of the app, which can differ from those of the device.
 */
@Composable
internal fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

@Composable
internal fun WeekdayHeader(firstDayOfWeek: DayOfWeek, modifier: Modifier = Modifier) {
    val locale = currentLocale()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(BoltTheme.colors.surfaceContainer)
            .padding(vertical = BoltTheme.spacings.half)
            .clearAndSetSemantics {},
    ) {
        repeat(DAYS_PER_WEEK) { index ->
            TextLabelSmall(
                text = firstDayOfWeek.plus(index.toLong()).getDisplayName(TextStyle.SHORT_STANDALONE, locale),
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun MonthGrid(
    month: YearMonth,
    today: LocalDate,
    selectedDay: LocalDate,
    firstDayOfWeek: DayOfWeek,
    occurrences: ImmutableMap<LocalDate, ImmutableList<Occurrence>>,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val lineHeight = with(LocalDensity.current) { LINE_HEIGHT.toDp() }
        val lines = (maxHeight / WEEKS / lineHeight).toInt()

        Column {
            daysOfMonthGrid(month, firstDayOfWeek).chunked(DAYS_PER_WEEK).forEach { week ->
                Row(modifier = Modifier.weight(1f)) {
                    week.forEach { day ->
                        DayCell(
                            day = day,
                            isInMonth = YearMonth.from(day) == month,
                            isToday = day == today,
                            isSelected = day == selectedDay,
                            occurrences = occurrences[day] ?: persistentListOf(),
                            // One line is for the day number
                            maxLines = (lines - 1).coerceAtLeast(0),
                            onClick = { onDayClick(day) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: LocalDate,
    isInMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    occurrences: ImmutableList<Occurrence>,
    maxLines: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(currentLocale()).format(day)
    val eventCount = pluralStringResource(R.plurals.calendar_event_count, occurrences.size, occurrences.size)
    val backgroundColor = when {
        isToday -> BoltTheme.colors.primaryContainer
        isInMonth -> BoltTheme.colors.surface
        else -> BoltTheme.colors.surfaceContainer
    }
    val lineHeight = with(LocalDensity.current) { LINE_HEIGHT.toDp() }
    val visibleCount = if (occurrences.size <= maxLines) occurrences.size else (maxLines - 1).coerceAtLeast(0)
    val hiddenCount = occurrences.size - visibleCount

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(backgroundColor)
            .border(
                width = if (isSelected) 2.dp else 0.5.dp,
                color = if (isSelected) BoltTheme.colors.primary else BoltTheme.colors.outlineVariant,
            )
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = "$date, $eventCount"
                selected = isSelected
                onClick {
                    onClick()
                    true
                }
            }
            .padding(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(lineHeight),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextLabelSmall(
                text = if (hiddenCount > 0) "+$hiddenCount" else "",
                color = BoltTheme.colors.onSurfaceVariant,
            )
            TextLabelSmall(
                text = day.dayOfMonth.toString(),
                color = when {
                    isToday -> BoltTheme.colors.onPrimaryContainer
                    isInMonth -> BoltTheme.colors.onSurface
                    else -> BoltTheme.colors.onSurfaceVariant
                },
            )
        }
        occurrences.take(visibleCount).forEach { occurrence ->
            OccurrenceLabel(occurrence, Modifier.height(lineHeight))
        }
    }
}

@Composable
private fun OccurrenceLabel(occurrence: Occurrence, modifier: Modifier = Modifier) {
    val color = Color(occurrence.color)
    TextLabelSmall(
        text = occurrence.displayTitle(),
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 1.dp)
            .clip(BoltTheme.shapes.extraSmall)
            .background(color)
            .padding(horizontal = 2.dp),
        color = if (color.luminance() > LIGHT_COLOR_LUMINANCE) Color.Black else Color.White,
        maxLines = 1,
    )
}
