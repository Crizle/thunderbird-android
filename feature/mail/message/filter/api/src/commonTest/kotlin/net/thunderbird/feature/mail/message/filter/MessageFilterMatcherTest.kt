package net.thunderbird.feature.mail.message.filter

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import kotlin.test.Test
import net.thunderbird.core.common.mail.Flag

class MessageFilterMatcherTest {
    private val testSubject = MessageFilterMatcher()

    @Test
    fun `contains should ignore case and look at name and email`() {
        assertThat(matches(FilterField.FROM, FilterOperator.CONTAINS, "PRIYA")).isEqualTo(true)
        assertThat(matches(FilterField.FROM, FilterOperator.CONTAINS, "work.example")).isEqualTo(true)
        assertThat(matches(FilterField.FROM, FilterOperator.CONTAINS, "tom")).isEqualTo(false)
    }

    @Test
    fun `negative operators should only match when no address matches`() {
        assertThat(matches(FilterField.TO, FilterOperator.DOES_NOT_CONTAIN, "tom")).isEqualTo(false)
        assertThat(matches(FilterField.TO, FilterOperator.DOES_NOT_CONTAIN, "nobody")).isEqualTo(true)
        assertThat(matches(FilterField.TO, FilterOperator.IS_NOT, "me@home.example")).isEqualTo(false)
        assertThat(matches(FilterField.TO, FilterOperator.IS_NOT, "home.example")).isEqualTo(true)
    }

    @Test
    fun `operators for the whole text and its start and end`() {
        assertThat(matches(FilterField.SUBJECT, FilterOperator.IS, "[team] weekly report")).isEqualTo(true)
        assertThat(matches(FilterField.SUBJECT, FilterOperator.IS, "[team]")).isEqualTo(false)
        assertThat(matches(FilterField.SUBJECT, FilterOperator.BEGINS_WITH, "[Team]")).isEqualTo(true)
        assertThat(matches(FilterField.SUBJECT, FilterOperator.ENDS_WITH, "report")).isEqualTo(true)
        assertThat(matches(FilterField.SUBJECT, FilterOperator.ENDS_WITH, "[Team]")).isEqualTo(false)
    }

    @Test
    fun `pattern should match a part of the text, and nothing if it's invalid`() {
        assertThat(matches(FilterField.SUBJECT, FilterOperator.MATCHES_REGEX, "^\\[(team|club)\\]")).isEqualTo(true)
        assertThat(matches(FilterField.SUBJECT, FilterOperator.MATCHES_REGEX, "\\d+")).isEqualTo(false)
        assertThat(matches(FilterField.SUBJECT, FilterOperator.MATCHES_REGEX, "(")).isEqualTo(false)
    }

    @Test
    fun `to or cc should look at both`() {
        assertThat(matches(FilterField.TO_OR_CC, FilterOperator.CONTAINS, "dana")).isEqualTo(true)
        assertThat(matches(FilterField.TO_OR_CC, FilterOperator.CONTAINS, "tom")).isEqualTo(true)
        assertThat(matches(FilterField.TO, FilterOperator.CONTAINS, "dana")).isEqualTo(false)
        assertThat(matches(FilterField.CC, FilterOperator.CONTAINS, "dana")).isEqualTo(true)
    }

    @Test
    fun `match type should decide whether all conditions are needed`() {
        val conditions = listOf(
            FilterCondition(FilterField.FROM, FilterOperator.CONTAINS, "priya"),
            FilterCondition(FilterField.SUBJECT, FilterOperator.CONTAINS, "invoice"),
        )

        val all = testSubject.findActions(listOf(createFilter(conditions, matchType = MatchType.ALL)), MESSAGE)
        val any = testSubject.findActions(listOf(createFilter(conditions, matchType = MatchType.ANY)), MESSAGE)

        assertThat(all).isEmpty()
        assertThat(any).containsExactly(STAR)
    }

    @Test
    fun `filters that are disabled or incomplete should not match`() {
        val filters = listOf(
            createFilter(listOf(MATCHING_CONDITION), isEnabled = false),
            createFilter(emptyList()),
            createFilter(listOf(FilterCondition(FilterField.SUBJECT, FilterOperator.CONTAINS, " "))),
            createFilter(listOf(FilterCondition(FilterField.SUBJECT, FilterOperator.DOES_NOT_CONTAIN, ""))),
        )

        val result = testSubject.findActions(filters, MESSAGE)

        assertThat(result).isEmpty()
    }

    @Test
    fun `filters after one that removes the message from the inbox should be ignored`() {
        val tag = FilterActions(tag = Flag.LABEL_2)
        val trash = FilterActions(destination = FilterDestination.Trash)
        val filters = listOf(tag, trash, STAR).map { createFilter(listOf(MATCHING_CONDITION), actions = it) }

        val result = testSubject.findActions(filters, MESSAGE)

        assertThat(result).containsExactly(tag, trash)
    }

    private fun matches(field: FilterField, operator: FilterOperator, value: String): Boolean {
        val filter = createFilter(listOf(FilterCondition(field, operator, value)))
        return testSubject.findActions(listOf(filter), MESSAGE).isNotEmpty()
    }

    private fun createFilter(
        conditions: List<FilterCondition>,
        matchType: MatchType = MatchType.ALL,
        isEnabled: Boolean = true,
        actions: FilterActions = STAR,
    ) = MessageFilter(
        id = "id",
        name = "name",
        isEnabled = isEnabled,
        matchType = matchType,
        conditions = conditions,
        actions = actions,
    )

    private companion object {
        val STAR = FilterActions(addStar = true)
        val MATCHING_CONDITION = FilterCondition(FilterField.FROM, FilterOperator.CONTAINS, "priya")
        val MESSAGE = FilterableMessage(
            from = listOf(FilterableAddress("p.shah@work.example", "Priya Shah")),
            to = listOf(FilterableAddress("me@home.example", null), FilterableAddress("tom@home.example", "Tom")),
            cc = listOf(FilterableAddress("dana@work.example", "Dana")),
            subject = "[Team] Weekly report",
        )
    }
}
