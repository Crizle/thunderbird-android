package net.thunderbird.feature.calendar.internal.data

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import net.thunderbird.feature.calendar.internal.domain.EventDraft

private val NEW_YORK = ZoneId.of("America/New_York")

internal class EventTimeTest {
    @Test
    fun `all-day event keeps its days in every time zone`() {
        val day = LocalDate.of(2026, 7, 1)
        val draft = EventDraft(
            calendarId = 1,
            isAllDay = true,
            start = day.atTime(9, 0),
            end = day.plusDays(1).atTime(8, 0),
            zone = NEW_YORK,
        )

        val time = draft.toEventTime(NEW_YORK)

        assertThat(Instant.ofEpochMilli(time.beginMillis)).isEqualTo(Instant.parse("2026-07-01T00:00:00Z"))
        assertThat(Instant.ofEpochMilli(time.endMillis)).isEqualTo(Instant.parse("2026-07-03T00:00:00Z"))
        assertThat(time.duration).isEqualTo("P2D")
        assertThat(time.start(NEW_YORK)).isEqualTo(day.atStartOfDay())
        assertThat(time.end(NEW_YORK)).isEqualTo(day.plusDays(1).atStartOfDay())
    }

    @Test
    fun `timed event uses the time zone`() {
        val start = LocalDate.of(2026, 7, 1).atTime(9, 0)
        val draft = EventDraft(calendarId = 1, start = start, end = start.plusMinutes(90), zone = NEW_YORK)

        val time = draft.toEventTime(NEW_YORK)

        assertThat(Instant.ofEpochMilli(time.beginMillis)).isEqualTo(Instant.parse("2026-07-01T13:00:00Z"))
        assertThat(time.duration).isEqualTo("P5400S")
        assertThat(time.end(NEW_YORK)).isEqualTo(start.plusMinutes(90))
    }

    @Test
    fun `durations of other apps are understood`() {
        assertThat(parseDuration("P3600S")).isEqualTo(Duration.ofHours(1))
        assertThat(parseDuration("PT1H30M")).isEqualTo(Duration.ofMinutes(90))
        assertThat(parseDuration("P1DT2H")).isEqualTo(Duration.ofHours(26))
        assertThat(parseDuration("P1W")).isEqualTo(Duration.ofDays(7))
        assertThat(parseDuration("tomorrow")).isNull()
        assertThat(parseDuration(null)).isNull()
    }
}
