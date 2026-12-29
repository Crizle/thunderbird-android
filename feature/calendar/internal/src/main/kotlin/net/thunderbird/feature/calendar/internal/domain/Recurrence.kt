package net.thunderbird.feature.calendar.internal.domain

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * The ways to repeat an event that the event editor offers.
 */
internal enum class Recurrence(val rule: String?) {
    NONE(null),
    DAILY("FREQ=DAILY"),
    WEEKLY("FREQ=WEEKLY"),
    EVERY_TWO_WEEKS("FREQ=WEEKLY;INTERVAL=2"),
    MONTHLY("FREQ=MONTHLY"),
    YEARLY("FREQ=YEARLY"),

    /** A rule from elsewhere that is more complex. It can be kept but not edited. */
    CUSTOM(null),
    ;

    companion object {
        /**
         * @param firstDay The first day of the event. Many apps repeat it in the rule, although it's redundant.
         */
        fun fromRule(rule: String?, firstDay: LocalDate): Recurrence {
            if (rule == null) return NONE

            val significantParts = rule.parts()
                .filterNot { it.startsWith("WKST=") || it == "INTERVAL=1" }
                .filterNot { it in redundantParts(rule, firstDay) }
                .toSet()
            return entries.firstOrNull { it.rule?.parts()?.toSet() == significantParts } ?: CUSTOM
        }
    }
}

/**
 * Adapts a rule that names the day of the event after the event has moved to another day.
 */
internal fun moveRecurrenceRule(rule: String, oldDay: LocalDate, newDay: LocalDate): String {
    val oldParts = redundantParts(rule, oldDay)
    val newParts = redundantParts(rule, newDay)
    return rule.parts().joinToString(";") { part ->
        val index = oldParts.indexOf(part)
        if (index == -1) part else newParts[index]
    }
}

private fun redundantParts(rule: String, day: LocalDate): List<String> = when {
    "FREQ=WEEKLY" in rule.parts() -> listOf("BYDAY=${day.dayOfWeek.toRuleValue()}")
    "FREQ=MONTHLY" in rule.parts() -> listOf("BYMONTHDAY=${day.dayOfMonth}")
    "FREQ=YEARLY" in rule.parts() -> listOf("BYMONTHDAY=${day.dayOfMonth}", "BYMONTH=${day.monthValue}")
    else -> emptyList()
}

private fun String.parts(): List<String> = removePrefix("RRULE:").uppercase().split(';').filter { it.isNotBlank() }

private fun DayOfWeek.toRuleValue(): String = name.take(2)
