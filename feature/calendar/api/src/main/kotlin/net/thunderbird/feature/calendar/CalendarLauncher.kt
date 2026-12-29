package net.thunderbird.feature.calendar

import android.content.Context

/**
 * Opens the calendar. Only available in apps that include the calendar.
 */
fun interface CalendarLauncher {
    fun launch(context: Context)
}
