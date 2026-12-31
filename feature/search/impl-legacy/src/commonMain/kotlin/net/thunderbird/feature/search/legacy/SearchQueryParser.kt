package net.thunderbird.feature.search.legacy

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import net.thunderbird.feature.search.legacy.api.MessageSearchField
import net.thunderbird.feature.search.legacy.api.SearchAttribute
import net.thunderbird.feature.search.legacy.api.SearchCondition

/**
 * Turns the text entered by the user into a search.
 *
 * A message has to contain all of the words. Text in quotes is matched as a whole, and a word that starts with `-` must
 * not be contained in the message. The following operators are supported:
 *
 * - `from:`, `to:`, `cc:`, `bcc:` and `subject:` followed by a word or text in quotes
 * - `tag:` followed by the name of a tag
 * - `has:attachment`
 * - `is:unread`, `is:read`, `is:starred` and `is:unstarred`
 * - `before:` and `after:` followed by a date like `2026-12-31`, `2026-12` or `2026`
 *
 * Everything that looks like an operator but isn't one of the above is searched for as it is.
 *
 * @param tags Maps the lowercase name of a tag to the name of the flag that is stored in the database.
 */
@Suppress("TooManyFunctions")
class SearchQueryParser(
    private val tags: Map<String, String> = emptyMap(),
    private val timeZone: TimeZone = TimeZone.currentSystemDefault(),
) {
    fun parse(query: String): LocalMessageSearch {
        val search = LocalMessageSearch()
        search.isManualSearch = true

        val terms = TERM_REGEX.findAll(query).map { it.toTerm() }.toList()
        for (term in terms) {
            search.and(term.toConditions())
        }

        search.remoteSearchQuery = getRemoteSearchQuery(terms)

        return search
    }

    @Suppress("DestructuringDeclarationWithTooManyEntries")
    private fun MatchResult.toTerm(): Term {
        val (exclude, operator, quotedValue, value) = destructured
        val term = Term(
            isExcluded = exclude.isNotEmpty(),
            operator = operator.lowercase().ifEmpty { null },
            value = quotedValue.ifEmpty { value.replace("\"", "") },
        )

        return if (term.operator == null || term.toOperatorConditions() != null) {
            term
        } else {
            term.copy(operator = null, value = "$operator:${term.value}")
        }
    }

    private fun Term.toConditions(): SearchConditionTreeNode = toOperatorConditions() ?: textCondition()

    /**
     * @return `null` if this isn't a valid operator.
     */
    @Suppress("CyclomaticComplexMethod")
    private fun Term.toOperatorConditions(): SearchConditionTreeNode? = when (operator) {
        "from" -> contains(MessageSearchField.SENDER)
        "to" -> contains(MessageSearchField.TO, MessageSearchField.CC, MessageSearchField.BCC)
        "cc" -> contains(MessageSearchField.CC)
        "bcc" -> contains(MessageSearchField.BCC)
        "subject" -> contains(MessageSearchField.SUBJECT)
        "tag" -> tags[value.lowercase()]?.let { flag -> copy(value = flag).contains(MessageSearchField.FLAG) }
        "has" -> if (value.lowercase() in ATTACHMENT_NAMES) hasAttachments(!isExcluded) else null
        "is" -> stateCondition()
        "before" -> parseDate()?.let { date(isBefore = !isExcluded, date = it) }
        "after" -> parseDate()?.let { date(isBefore = isExcluded, date = it) }
        else -> null
    }

    private fun Term.stateCondition(): SearchConditionTreeNode? = when (value.lowercase()) {
        "unread" -> flag(MessageSearchField.READ, isExcluded)
        "read" -> flag(MessageSearchField.READ, !isExcluded)
        "starred" -> flag(MessageSearchField.FLAGGED, !isExcluded)
        "unstarred" -> flag(MessageSearchField.FLAGGED, isExcluded)
        else -> null
    }

    private fun flag(field: MessageSearchField, isSet: Boolean): SearchConditionTreeNode {
        return node(field, SearchAttribute.EQUALS, if (isSet) "1" else "0")
    }

    private fun hasAttachments(hasAttachments: Boolean): SearchConditionTreeNode {
        val attribute = if (hasAttachments) SearchAttribute.GREATER_OR_EQUAL else SearchAttribute.LESS
        return node(MessageSearchField.ATTACHMENT_COUNT, attribute, "1")
    }

    private fun date(isBefore: Boolean, date: LocalDate): SearchConditionTreeNode {
        val attribute = if (isBefore) SearchAttribute.LESS else SearchAttribute.GREATER_OR_EQUAL
        val timestamp = date.atStartOfDayIn(timeZone).toEpochMilliseconds()
        return node(MessageSearchField.DATE, attribute, timestamp.toString())
    }

    /**
     * Reads the first day from a date that may lack the day or month.
     */
    private fun Term.parseDate(): LocalDate? {
        val match = DATE_REGEX.matchEntire(value) ?: return null
        val (year, month, day) = match.destructured
        return runCatching {
            LocalDate(year.toInt(), month.ifEmpty { "1" }.toInt(), day.ifEmpty { "1" }.toInt())
        }.getOrNull()
    }

    private fun Term.contains(vararg fields: MessageSearchField): SearchConditionTreeNode? {
        if (value.isBlank()) return null

        val attribute = if (isExcluded) SearchAttribute.NOT_CONTAINS else SearchAttribute.CONTAINS
        return combine(fields.map { node(it, attribute, value) })
    }

    private fun Term.textCondition(): SearchConditionTreeNode {
        val attribute = if (isExcluded) SearchAttribute.NOT_CONTAINS else SearchAttribute.CONTAINS
        val headerConditions = TEXT_FIELDS.map { node(it, attribute, value) }
        val contentsCondition = toFullTextQuery(value)?.let { query ->
            val builder = SearchConditionTreeNode.Builder(
                SearchCondition(MessageSearchField.MESSAGE_CONTENTS, SearchAttribute.CONTAINS, query),
            )
            if (isExcluded) builder.not().build() else builder.build()
        }

        return combine(headerConditions + listOfNotNull(contentsCondition))
    }

    /**
     * One of the fields has to contain the value. If it's excluded, none of them may contain it.
     */
    private fun Term.combine(nodes: List<SearchConditionTreeNode>): SearchConditionTreeNode {
        return nodes.reduce { left, right ->
            val builder = SearchConditionTreeNode.Builder(left)
            if (isExcluded) builder.and(right).build() else builder.or(right).build()
        }
    }

    private fun node(field: MessageSearchField, attribute: SearchAttribute, value: String): SearchConditionTreeNode {
        return SearchConditionTreeNode.Builder(SearchCondition(field, attribute, value)).build()
    }

    /**
     * Creates a query that finds the words of [text] next to each other, the last one can be incomplete.
     *
     * Characters that have a meaning in the query language of the full text index are removed. Otherwise some input
     * would change the meaning of the query, or make it invalid.
     */
    private fun toFullTextQuery(text: String): String? {
        val words = text
            .map { character -> if (character.isPartOfWord()) character else ' ' }
            .joinToString(separator = "")
            .split(' ')
            .filter { it.isNotEmpty() }

        return if (words.isEmpty()) null else words.joinToString(separator = " ", prefix = "\"", postfix = "*\"")
    }

    private fun Char.isPartOfWord() = code > LAST_ASCII_CHARACTER || isLetterOrDigit()

    private fun getRemoteSearchQuery(terms: List<Term>): String? {
        val includedTerms = terms.filterNot { it.isExcluded }
        val words = includedTerms.filter { it.operator == null }.joinToString(separator = " ") { it.value }

        return words.ifEmpty { includedTerms.firstOrNull { it.operator in REMOTE_SEARCH_OPERATORS }?.value }
    }

    private data class Term(
        val isExcluded: Boolean,
        val operator: String?,
        val value: String,
    )

    private companion object {
        const val LAST_ASCII_CHARACTER = 0x7F

        val TERM_REGEX = """(-(?=[^\s-]))?(?:([A-Za-z]+):(?=\S))?(?:"([^"]+)"|(\S+))""".toRegex()
        val DATE_REGEX = """(\d{4})(?:-(\d{1,2})(?:-(\d{1,2}))?)?""".toRegex()

        val ATTACHMENT_NAMES = setOf("attachment", "attachments")
        val REMOTE_SEARCH_OPERATORS = setOf("from", "subject", "to")
        val TEXT_FIELDS = listOf(
            MessageSearchField.SENDER,
            MessageSearchField.TO,
            MessageSearchField.CC,
            MessageSearchField.BCC,
            MessageSearchField.SUBJECT,
        )
    }
}
