package net.thunderbird.feature.calendar.internal.data

import android.content.Context
import androidx.core.content.edit

private const val PREFERENCES_NAME = "calendar_visibility"

/**
 * Remembers which calendars to show in this app. Other calendar apps are not affected.
 */
internal class CalendarVisibilityStore(context: Context) {
    private val preferences by lazy { context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE) }

    fun isVisible(calendarId: Long, default: Boolean): Boolean = preferences.getBoolean(calendarId.toString(), default)

    fun setVisible(calendarId: Long, isVisible: Boolean) {
        preferences.edit { putBoolean(calendarId.toString(), isVisible) }
    }
}
