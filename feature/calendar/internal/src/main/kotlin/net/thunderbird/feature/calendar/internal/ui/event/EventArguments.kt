package net.thunderbird.feature.calendar.internal.ui.event

import java.time.LocalDate

/**
 * What to open. This is only public for the dependency injection checks of the app.
 */
sealed interface EventArguments {
    data class New(val day: LocalDate) : EventArguments
    data class Existing(val eventId: Long, val beginMillis: Long, val endMillis: Long) : EventArguments
}
