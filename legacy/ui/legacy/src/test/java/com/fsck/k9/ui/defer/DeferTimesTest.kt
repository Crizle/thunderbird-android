package com.fsck.k9.ui.defer

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.fsck.k9.ui.R
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import net.thunderbird.core.testing.TestClock
import org.junit.Test
import kotlin.time.Instant

private val TIME_ZONE = TimeZone.of("Europe/London")

class DeferTimesTest {
    @Test
    fun `all suggestions on a weekday morning`() {
        // A Wednesday
        val suggestions = getSuggestions("2026-07-01T09:40")

        assertThat(suggestions).containsExactly(
            R.string.defer_later_today to "2026-07-01T12:00",
            R.string.defer_this_evening to "2026-07-01T18:00",
            R.string.defer_tomorrow to "2026-07-02T08:00",
            R.string.defer_weekend to "2026-07-04T08:00",
            R.string.defer_next_week to "2026-07-06T08:00",
        )
    }

    @Test
    fun `no times that are over or listed twice on Friday evening`() {
        assertThat(getSuggestions("2026-07-03T22:10")).containsExactly(
            R.string.defer_tomorrow to "2026-07-04T08:00",
            R.string.defer_next_week to "2026-07-06T08:00",
        )
    }

    @Test
    fun `later today replaces this evening when both are the same`() {
        assertThat(getSuggestions("2026-07-05T15:30")).containsExactly(
            R.string.defer_later_today to "2026-07-05T18:00",
            R.string.defer_tomorrow to "2026-07-06T08:00",
        )
    }

    @Test
    fun `morning stays at the same local time when the clocks change`() {
        val suggestions = getSuggestions("2026-03-28T20:00")

        assertThat(suggestions.last()).isEqualTo(R.string.defer_next_week to "2026-03-30T08:00")
    }

    @Test
    fun `custom time that is over is rejected`() {
        val testSubject = createTestSubject("2026-07-01T09:40")

        assertThat(testSubject.getCustomTime(LocalDate(2026, 7, 1), hour = 9, minute = 40)).isNull()
        assertThat(testSubject.getCustomTime(LocalDate(2026, 7, 1), hour = 9, minute = 41))
            .isEqualTo(LocalDateTime.parse("2026-07-01T09:41").toInstant(TIME_ZONE).toEpochMilliseconds())
    }

    private fun getSuggestions(now: String): List<Pair<Int, String>> {
        return createTestSubject(now).getSuggestions().map {
            it.nameResId to Instant.fromEpochMilliseconds(it.time).toLocalDateTime(TIME_ZONE).toString()
        }
    }

    private fun createTestSubject(now: String): DeferTimes {
        return DeferTimes(TestClock(LocalDateTime.parse(now).toInstant(TIME_ZONE))) { TIME_ZONE }
    }
}
