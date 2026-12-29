package net.thunderbird.feature.calendar.internal.ui.month

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import kotlinx.collections.immutable.persistentListOf
import net.thunderbird.components.ui.bolt.atom.Checkbox
import net.thunderbird.components.ui.bolt.atom.button.ButtonText
import net.thunderbird.components.ui.bolt.atom.text.TextBodyLarge
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.atom.text.TextTitleMedium
import net.thunderbird.components.ui.bolt.organism.ModalBottomSheet
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.calendar.internal.R
import net.thunderbird.feature.calendar.internal.domain.CalendarInfo
import net.thunderbird.feature.calendar.internal.ui.month.CalendarContract.Event
import net.thunderbird.feature.calendar.internal.ui.month.CalendarContract.State

@Composable
internal fun CalendarListSheet(state: State, onEvent: (Event) -> Unit, modifier: Modifier = Modifier) {
    ModalBottomSheet(onDismissRequest = { onEvent(Event.CalendarsDismissed) }, modifier = modifier) {
        CalendarList(state, onEvent)
    }
}

@Composable
internal fun CalendarList(state: State, onEvent: (Event) -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(modifier = modifier) {
        item {
            TextTitleMedium(
                text = stringResource(R.string.calendar_list_title),
                modifier = Modifier.padding(BoltTheme.spacings.double),
            )
        }
        items(state.calendars ?: persistentListOf(), key = { it.id }) { calendar ->
            CalendarItem(
                calendar = calendar,
                onVisibilityChange = { onEvent(Event.CalendarVisibilityChanged(calendar, it)) },
            )
        }
        item {
            Column(modifier = Modifier.padding(BoltTheme.spacings.double)) {
                TextBodyMedium(
                    text = stringResource(R.string.calendar_list_sync_hint),
                    color = BoltTheme.colors.onSurfaceVariant,
                )
                if (state.calendars != null && !state.hasWritableCalendar) {
                    val name = stringResource(R.string.calendar_local_name)
                    ButtonText(
                        text = stringResource(R.string.calendar_create_local),
                        onClick = { onEvent(Event.CreateCalendarClicked(name)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarItem(calendar: CalendarInfo, onVisibilityChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = calendar.isVisible, role = Role.Checkbox, onValueChange = onVisibilityChange)
            .padding(horizontal = BoltTheme.spacings.double, vertical = BoltTheme.spacings.default),
        horizontalArrangement = Arrangement.spacedBy(BoltTheme.spacings.double),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(BoltTheme.spacings.double)
                .clip(BoltTheme.shapes.extraSmall)
                .background(Color(calendar.color)),
        )
        Column(modifier = Modifier.weight(1f)) {
            TextBodyLarge(text = calendar.name)
            TextBodyMedium(text = calendar.accountName, color = BoltTheme.colors.onSurfaceVariant)
        }
        Checkbox(checked = calendar.isVisible, onCheckedChange = null)
    }
}
