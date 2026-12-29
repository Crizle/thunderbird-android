package net.thunderbird.feature.calendar.internal.domain

import java.time.ZonedDateTime

internal fun interface CurrentTime {
    /**
     * The current time in the time zone of the device.
     */
    fun now(): ZonedDateTime
}
