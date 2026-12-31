package net.thunderbird.feature.search.legacy

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlin.test.Test
import kotlinx.datetime.TimeZone
import net.thunderbird.feature.search.legacy.serialization.LocalMessageSearchSerializer
import net.thunderbird.feature.search.legacy.sql.SqlWhereClause

private const val CONTENTS = "messages.id IN (SELECT docid FROM messages_fulltext WHERE fulltext MATCH ?)"

class SearchQueryParserTest {
    private val testSubject = SearchQueryParser(tags = mapOf("work" to "LABEL_2"), timeZone = TimeZone.UTC)

    @Test
    fun `word is searched for everywhere`() {
        val search = testSubject.parse(" Invoice ")

        assertThat(search.isManualSearch).isTrue()
        assertThat(search.toSql().selection).isEqualTo(
            "(((((sender_list LIKE ?) OR (to_list LIKE ?)) OR (cc_list LIKE ?)) OR (bcc_list LIKE ?)) " +
                "OR (subject LIKE ?)) OR ($CONTENTS)",
        )
        assertThat(search.toSql().selectionArgs.last()).isEqualTo("\"Invoice*\"")
        assertThat(search.remoteSearchArguments).isEqualTo("Invoice")
    }

    @Test
    fun `operators are combined`() {
        val sql = testSubject.parse("""from:"Anna Smith" subject:invoice has:attachment is:unread tag:Work""").toSql()

        assertThat(sql.selection).isEqualTo(
            "((((sender_list LIKE ?) AND (subject LIKE ?)) AND (attachment_count >= CAST(? AS INTEGER))) " +
                "AND (read = ?)) AND (flags LIKE ?)",
        )
        assertThat(sql.selectionArgs).containsExactly("%Anna Smith%", "%invoice%", "1", "0", "%LABEL_2%")
    }

    @Test
    fun `dates can be shortened`() {
        val sql = testSubject.parse("after:2026 before:2026-02 -after:2026-01-31").toSql()

        assertThat(sql.selection).isEqualTo(
            "((date >= CAST(? AS INTEGER)) AND (date < CAST(? AS INTEGER))) AND (date < CAST(? AS INTEGER))",
        )
        assertThat(sql.selectionArgs).containsExactly("1767225600000", "1769904000000", "1769817600000")
    }

    @Test
    fun `excluded operator also accepts messages without the field`() {
        val sql = testSubject.parse("-cc:anna -is:starred").toSql()

        assertThat(sql.selection).isEqualTo("((cc_list IS NULL OR cc_list NOT LIKE ?)) AND (flagged = ?)")
        assertThat(sql.selectionArgs).containsExactly("%anna%", "0")
    }

    @Test
    fun `excluded word must not be found anywhere`() {
        val sql = testSubject.parse("-newsletter").toSql()

        assertThat(sql.selection.contains(" OR (")).isEqualTo(false)
        assertThat(sql.selection.endsWith("AND (NOT ($CONTENTS))")).isTrue()
    }

    @Test
    fun `text that isn't an operator is searched for as it is`() {
        for (query in listOf("https://domain.example", "is:nice", "before:tomorrow", "after:2026-13", "tag:unknown")) {
            assertThat(testSubject.parse(query).toSql().selectionArgs.first()).isEqualTo("%$query%")
        }
    }

    @Test
    fun `special characters can't change the full text query`() {
        val sql = testSubject.parse("""a"b* OR* (NEAR/2)""").toSql()

        assertThat(sql.selectionArgs.filter { it.startsWith("\"") })
            .containsExactly("\"ab*\"", "\"OR*\"", "\"NEAR 2*\"")
    }

    @Test
    fun `contents aren't searched when there is no word`() {
        assertThat(testSubject.parse("***").toSql().selection.contains("MATCH")).isEqualTo(false)
    }

    @Test
    fun `server search uses words, or else an operator that contains text`() {
        assertThat(testSubject.parse("from:anna summer party -old").remoteSearchArguments).isEqualTo("summer party")
        assertThat(testSubject.parse("is:unread from:anna").remoteSearchArguments).isEqualTo("anna")
        assertThat(testSubject.parse("is:unread").remoteSearchArguments).isNull()
    }

    @Test
    fun `search can be serialized`() {
        val search = testSubject.parse("-from:anna party")

        val result = LocalMessageSearchSerializer.deserialize(LocalMessageSearchSerializer.serialize(search))

        assertThat(result.toSql().selection).isEqualTo(search.toSql().selection)
        assertThat(result.remoteSearchArguments).isEqualTo("party")
    }

    private fun LocalMessageSearch.toSql() = SqlWhereClause.Builder().withConditions(conditions).build()
}
