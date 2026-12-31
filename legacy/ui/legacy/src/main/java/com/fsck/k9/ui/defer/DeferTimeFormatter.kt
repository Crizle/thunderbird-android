package com.fsck.k9.ui.defer

import android.content.Context
import android.text.format.DateUtils

/**
 * Describes a time in the future, e.g. "Mon, 4 Jan, 08:00".
 */
class DeferTimeFormatter(private val context: Context) {
    fun format(time: Long): String {
        return DateUtils.formatDateTime(
            context,
            time,
            DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or
                DateUtils.FORMAT_ABBREV_ALL,
        )
    }
}
