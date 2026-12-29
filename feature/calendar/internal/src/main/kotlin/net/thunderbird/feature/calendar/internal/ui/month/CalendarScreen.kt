package net.thunderbird.feature.calendar.internal.ui.month

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import kotlinx.coroutines.flow.drop
import net.thunderbird.components.ui.bolt.atom.DividerHorizontal
import net.thunderbird.components.ui.bolt.atom.DividerVertical
import net.thunderbird.components.ui.bolt.atom.Surface
import net.thunderbird.components.ui.bolt.atom.button.ButtonFilled
import net.thunderbird.components.ui.bolt.atom.button.ButtonIcon
import net.thunderbird.components.ui.bolt.atom.button.ButtonText
import net.thunderbird.components.ui.bolt.atom.icon.Icons
import net.thunderbird.components.ui.bolt.atom.text.TextBodyLarge
import net.thunderbird.components.ui.bolt.atom.text.TextTitleMedium
import net.thunderbird.components.ui.bolt.organism.TopAppBarWithBackButton
import net.thunderbird.components.ui.bolt.template.Scaffold
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.calendar.internal.R
import net.thunderbird.feature.calendar.internal.ui.month.CalendarContract.Event
import net.thunderbird.feature.calendar.internal.ui.month.CalendarContract.State

private const val ROTATION_PREVIOUS = 90f
private const val ROTATION_NEXT = -90f
private const val GRID_WEIGHT = 1.4f

private const val FIRST_YEAR = 1970
private val FIRST_MONTH: YearMonth = YearMonth.of(FIRST_YEAR, 1)
private const val MONTH_COUNT = 12 * 130

/**
 * @param canAskForPermission `false` if only the system settings can grant the permission.
 */
@Composable
internal fun CalendarScreen(
    state: State,
    canAskForPermission: Boolean,
    onPermissionClick: () -> Unit,
    onEvent: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBarWithBackButton(
                title = stringResource(R.string.calendar_title),
                onBackClick = { onEvent(Event.BackClicked) },
                actions = { if (state.hasPermission == true) CalendarActions(onEvent) },
            )
        },
    ) { innerPadding ->
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            when (state.hasPermission) {
                true -> CalendarContent(state, onEvent)
                false -> PermissionContent(canAskForPermission, onPermissionClick)
                null -> Unit
            }
        }
    }

    if (state.isCalendarListShown) {
        CalendarListSheet(state = state, onEvent = onEvent)
    }
}

@Composable
private fun CalendarActions(onEvent: (Event) -> Unit) {
    ButtonText(
        text = stringResource(R.string.calendar_today),
        onClick = { onEvent(Event.TodayClicked) },
    )
    ButtonIcon(
        onClick = { onEvent(Event.CalendarsClicked) },
        imageVector = Icons.Outlined.Visibility,
        contentDescription = stringResource(R.string.calendar_list_title),
    )
    ButtonIcon(
        onClick = { onEvent(Event.AddClicked) },
        imageVector = Icons.Outlined.Add,
        contentDescription = stringResource(R.string.calendar_add_event),
    )
}

@Composable
private fun PermissionContent(canAskForPermission: Boolean, onPermissionClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(BoltTheme.spacings.triple),
        verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.double),
    ) {
        TextBodyLarge(text = stringResource(R.string.calendar_permission_text))
        ButtonFilled(
            text = stringResource(
                if (canAskForPermission) R.string.calendar_permission_allow else R.string.calendar_permission_settings,
            ),
            onClick = onPermissionClick,
        )
    }
}

@Composable
private fun CalendarContent(state: State, onEvent: (Event) -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row {
                MonthPane(state, onEvent, Modifier.weight(GRID_WEIGHT).fillMaxHeight())
                DividerVertical()
                DayPane(state, onEvent, Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column {
                MonthPane(state, onEvent, Modifier.weight(GRID_WEIGHT).fillMaxWidth())
                DividerHorizontal()
                DayPane(state, onEvent, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun MonthPane(state: State, onEvent: (Event) -> Unit, modifier: Modifier = Modifier) {
    val firstDayOfWeek = WeekFields.of(currentLocale()).firstDayOfWeek
    val currentOnEvent by rememberUpdatedState(onEvent)
    val page = ChronoUnit.MONTHS.between(FIRST_MONTH, state.month).toInt().coerceIn(0, MONTH_COUNT - 1)
    val pagerState = rememberPagerState(initialPage = page) { MONTH_COUNT }

    LaunchedEffect(page) {
        if (pagerState.settledPage != page) pagerState.animateScrollToPage(page)
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .drop(1)
            .collect { currentOnEvent(Event.MonthChanged(FIRST_MONTH.plusMonths(it.toLong()))) }
    }

    Column(modifier = modifier) {
        MonthHeader(month = state.month, onMonthChange = { onEvent(Event.MonthChanged(it)) })
        WeekdayHeader(firstDayOfWeek)
        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { index ->
            MonthGrid(
                month = FIRST_MONTH.plusMonths(index.toLong()),
                today = state.today,
                selectedDay = state.selectedDay,
                firstDayOfWeek = firstDayOfWeek,
                occurrences = state.occurrences,
                onDayClick = { onEvent(Event.DayClicked(it)) },
            )
        }
    }
}

@Composable
private fun MonthHeader(month: YearMonth, onMonthChange: (YearMonth) -> Unit) {
    val formatter = DateTimeFormatter.ofPattern("LLLL yyyy", currentLocale())

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ButtonIcon(
            onClick = { onMonthChange(month.minusMonths(1)) },
            imageVector = Icons.Outlined.KeyboardArrowDown,
            modifier = Modifier.rotate(ROTATION_PREVIOUS),
            contentDescription = stringResource(R.string.calendar_previous_month),
        )
        TextTitleMedium(
            text = month.format(formatter),
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
        )
        ButtonIcon(
            onClick = { onMonthChange(month.plusMonths(1)) },
            imageVector = Icons.Outlined.KeyboardArrowDown,
            modifier = Modifier.rotate(ROTATION_NEXT),
            contentDescription = stringResource(R.string.calendar_next_month),
        )
    }
}
