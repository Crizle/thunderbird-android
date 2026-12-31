package com.fsck.k9.ui.defer

import androidx.annotation.StringRes
import com.fsck.k9.ui.R
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

private val EVENING = LocalTime(hour = 18, minute = 0)
private val MORNING = LocalTime(hour = 8, minute = 0)
private val LATER_TODAY_DELAY = 3.hours
private const val LATEST_HOUR_TODAY = 21

/**
 * A suggestion for when to send a message or when to display it again.
 */
data class DeferTime(
    @param:StringRes val nameResId: Int,
    val time: Long,
)

/**
 * Finds times that are useful suggestions right now.
 */
class DeferTimes(
    private val clock: Clock,
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    fun getSuggestions(): List<DeferTime> {
        val timeZone = timeZone()
        val now = clock.now()
        val today = now.toLocalDateTime(timeZone).date

        val laterToday = (now + LATER_TODAY_DELAY).toLocalDateTime(timeZone).startOfHour()
            .takeIf { it.date == today && it.hour <= LATEST_HOUR_TODAY }
        val thisEvening = LocalDateTime(today, EVENING)
            .takeIf { it.toInstant(timeZone) - now >= 1.hours && it != laterToday }
        val tomorrow = today.plus(1, DateTimeUnit.DAY)
        val saturday = today.next(DayOfWeek.SATURDAY)
            .takeIf { it != tomorrow && today.dayOfWeek != DayOfWeek.SATURDAY && today.dayOfWeek != DayOfWeek.SUNDAY }
        val monday = today.next(DayOfWeek.MONDAY).takeIf { it != tomorrow }

        return listOfNotNull(
            laterToday?.let { R.string.defer_later_today to it },
            thisEvening?.let { R.string.defer_this_evening to it },
            R.string.defer_tomorrow to LocalDateTime(tomorrow, MORNING),
            saturday?.let { R.string.defer_weekend to LocalDateTime(it, MORNING) },
            monday?.let { R.string.defer_next_week to LocalDateTime(it, MORNING) },
        )
            .map { (nameResId, dateTime) -> DeferTime(nameResId, dateTime.toMillis(timeZone)) }
            .sortedBy { it.time }
    }

    /**
     * @return The picked time, or `null` if it has already passed.
     */
    fun getCustomTime(date: LocalDate, hour: Int, minute: Int): Long? {
        return LocalDateTime(date, LocalTime(hour, minute)).toMillis(timeZone())
            .takeIf { Instant.fromEpochMilliseconds(it) > clock.now() }
    }

    fun getToday(): LocalDate = clock.now().toLocalDateTime(timeZone()).date

    private fun LocalDateTime.startOfHour() = LocalDateTime(date, LocalTime(hour, 0))

    private fun LocalDate.next(dayOfWeek: DayOfWeek): LocalDate {
        val daysUntil = (dayOfWeek.isoDayNumber - this.dayOfWeek.isoDayNumber + DAYS_PER_WEEK) % DAYS_PER_WEEK
        return plus(if (daysUntil == 0) DAYS_PER_WEEK else daysUntil, DateTimeUnit.DAY)
    }

    private fun LocalDateTime.toMillis(timeZone: TimeZone) = toInstant(timeZone).toEpochMilliseconds()

    private companion object {
        const val DAYS_PER_WEEK = 7
    }
}
