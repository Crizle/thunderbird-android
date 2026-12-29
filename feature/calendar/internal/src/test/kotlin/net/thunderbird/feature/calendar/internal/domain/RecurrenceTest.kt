package net.thunderbird.feature.calendar.internal.domain

import assertk.assertThat
import assertk.assertions.isEqualTo
import java.time.LocalDate
import kotlin.test.Test

private val TUESDAY = LocalDate.of(2026, 12, 29)

internal class RecurrenceTest {
    @Test
    fun `every offered rule is recognized`() {
        for (recurrence in Recurrence.entries - Recurrence.CUSTOM) {
            assertThat(Recurrence.fromRule(recurrence.rule, TUESDAY)).isEqualTo(recurrence)
        }
    }

    @Test
    fun `redundant parts are ignored`() {
        assertThat(Recurrence.fromRule("FREQ=WEEKLY;WKST=MO;BYDAY=TU", TUESDAY)).isEqualTo(Recurrence.WEEKLY)
        assertThat(Recurrence.fromRule("FREQ=WEEKLY;BYDAY=TU;INTERVAL=2", TUESDAY))
            .isEqualTo(Recurrence.EVERY_TWO_WEEKS)
        assertThat(Recurrence.fromRule("FREQ=MONTHLY;INTERVAL=1;BYMONTHDAY=29", TUESDAY)).isEqualTo(Recurrence.MONTHLY)
        assertThat(Recurrence.fromRule("FREQ=YEARLY;BYMONTH=12;BYMONTHDAY=29", TUESDAY)).isEqualTo(Recurrence.YEARLY)
    }

    @Test
    fun `rules that can't be shown are custom`() {
        assertThat(Recurrence.fromRule("FREQ=WEEKLY;BYDAY=MO,TU", TUESDAY)).isEqualTo(Recurrence.CUSTOM)
        assertThat(Recurrence.fromRule("FREQ=DAILY;COUNT=5", TUESDAY)).isEqualTo(Recurrence.CUSTOM)
        assertThat(Recurrence.fromRule("FREQ=MONTHLY;BYDAY=-1TU", TUESDAY)).isEqualTo(Recurrence.CUSTOM)
    }

    @Test
    fun `moving an event moves the day in its rule`() {
        val newDay = TUESDAY.plusDays(1)

        assertThat(moveRecurrenceRule("FREQ=WEEKLY;BYDAY=TU;COUNT=5", TUESDAY, newDay))
            .isEqualTo("FREQ=WEEKLY;BYDAY=WE;COUNT=5")
        assertThat(moveRecurrenceRule("FREQ=WEEKLY;BYDAY=MO,TU", TUESDAY, newDay)).isEqualTo("FREQ=WEEKLY;BYDAY=MO,TU")
        assertThat(moveRecurrenceRule("FREQ=YEARLY;BYMONTH=12;BYMONTHDAY=29", TUESDAY, TUESDAY.plusDays(7)))
            .isEqualTo("FREQ=YEARLY;BYMONTH=1;BYMONTHDAY=5")
    }
}
