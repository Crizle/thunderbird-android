package net.thunderbird.feature.mail.message.filter

/**
 * Finds out which filters apply to a message.
 */
class MessageFilterMatcher {
    /**
     * Returns the actions of all enabled filters that match [message], in the order of [filters].
     *
     * Filters after one that takes the message out of the inbox are ignored.
     */
    fun findActions(filters: List<MessageFilter>, message: FilterableMessage): List<FilterActions> {
        val matching = filters.filter { it.isEnabled && it.matches(message) }.map { it.actions }
        val lastIndex = matching.indexOfFirst { it.destination != FilterDestination.Inbox }

        return if (lastIndex == -1) matching else matching.take(lastIndex + 1)
    }

    private fun MessageFilter.matches(message: FilterableMessage): Boolean {
        // An incomplete condition must not make the filter apply to every message
        if (conditions.isEmpty() || conditions.any { !it.isComplete }) return false

        return when (matchType) {
            MatchType.ALL -> conditions.all { it.matches(message) }
            MatchType.ANY -> conditions.any { it.matches(message) }
        }
    }

    private fun FilterCondition.matches(message: FilterableMessage): Boolean {
        val candidates = when (field) {
            FilterField.FROM -> message.from.toCandidates()
            FilterField.SUBJECT -> listOf(message.subject)
            FilterField.TO -> message.to.toCandidates()
            FilterField.CC -> message.cc.toCandidates()
            FilterField.TO_OR_CC -> (message.to + message.cc).toCandidates()
        }
        val value = value.trim()

        return when (operator) {
            FilterOperator.CONTAINS -> candidates.any { it.contains(value, ignoreCase = true) }

            FilterOperator.DOES_NOT_CONTAIN -> candidates.none { it.contains(value, ignoreCase = true) }

            FilterOperator.IS -> candidates.any { it.equals(value, ignoreCase = true) }

            FilterOperator.IS_NOT -> candidates.none { it.equals(value, ignoreCase = true) }

            FilterOperator.BEGINS_WITH -> candidates.any { it.startsWith(value, ignoreCase = true) }

            FilterOperator.ENDS_WITH -> candidates.any { it.endsWith(value, ignoreCase = true) }

            FilterOperator.MATCHES_REGEX -> value.toFilterRegex()?.let { regex ->
                candidates.any { regex.containsMatchIn(it.take(MAX_REGEX_INPUT_LENGTH)) }
            } == true
        }
    }

    private fun List<FilterableAddress>.toCandidates(): List<String> {
        return flatMap { address -> listOfNotNull(address.email, address.name) }.map { it.trim() }
    }

    private companion object {
        // Limits the time spent on expressions that are slow for long input
        const val MAX_REGEX_INPUT_LENGTH = 500
    }
}
