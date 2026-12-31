package com.fsck.k9.ui.messagelist

import android.database.sqlite.SQLiteDatabase
import androidx.core.content.contentValuesOf
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import net.thunderbird.core.android.testing.RobolectricTest
import kotlinx.datetime.TimeZone
import net.thunderbird.feature.search.legacy.SearchQueryParser
import net.thunderbird.feature.search.legacy.sql.SqlWhereClause
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Runs the queries created by [SearchQueryParser] against a real database.
 */
class SearchQueryDatabaseTest : RobolectricTest() {
    private val database = SQLiteDatabase.create(null)
    private val parser = SearchQueryParser(tags = mapOf("work" to "LABEL_2"), timeZone = TimeZone.UTC)

    @Before
    fun setUp() {
        database.execSQL(
            "CREATE TABLE messages (id INTEGER PRIMARY KEY, sender_list TEXT, to_list TEXT, cc_list TEXT, " +
                "bcc_list TEXT, subject TEXT, flags TEXT, date INTEGER, read INTEGER, flagged INTEGER, " +
                "attachment_count INTEGER)",
        )
        database.execSQL("CREATE VIRTUAL TABLE messages_fulltext USING fts4 (fulltext)")

        addMessage(1, sender = "anna@domain.example", subject = "Invoice", contents = "Please pay by Friday")
        addMessage(2, sender = "bob@domain.example", subject = "Lunch", contents = "Pay attention, not an invoice")
        addMessage(
            id = 3,
            sender = "anna@domain.example",
            subject = "Photos",
            contents = "Party pictures",
            values = arrayOf("flags" to "LABEL_2", "attachment_count" to 2, "read" to 1, "date" to 1_800_000_000_000),
        )
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun `words can be in different places and incomplete`() {
        assertThat(search("anna pay")).containsExactly(1L)
        assertThat(search("invo")).containsExactly(1L, 2L)
        assertThat(search("\"pay by fri\"")).containsExactly(1L)
        assertThat(search("\"pay friday\"")).isEmpty()
    }

    @Test
    fun `operators and exclusions`() {
        assertThat(search("from:anna is:unread")).containsExactly(1L)
        assertThat(search("has:attachment tag:work after:2026")).containsExactly(3L)
        assertThat(search("-has:attachment")).containsExactly(1L, 2L)
        assertThat(search("-cc:someone before:2026")).containsExactly(1L, 2L)
        assertThat(search("-invoice")).containsExactly(3L)
    }

    @Test
    fun `characters with a special meaning don't cause errors`() {
        for (query in listOf("\"", "*", "'", "NOT", "(", "a OR", "\"a", "^-", "col:", "%", "-", "")) {
            search(query)
        }
    }

    private fun search(query: String): List<Long> {
        val whereClause = SqlWhereClause.Builder().withConditions(parser.parse(query).conditions).build()
        val sql = "SELECT id FROM messages WHERE ${whereClause.selection} ORDER BY id"
        return database.rawQuery(sql, whereClause.selectionArgs.toTypedArray()).use { cursor ->
            generateSequence { if (cursor.moveToNext()) cursor.getLong(0) else null }.toList()
        }
    }

    private fun addMessage(
        id: Long,
        sender: String,
        subject: String,
        contents: String,
        vararg values: Pair<String, Any>,
    ) {
        val defaults = arrayOf<Pair<String, Any>>(
            "id" to id,
            "sender_list" to sender,
            "subject" to subject,
            "read" to 0,
            "flagged" to 0,
            "attachment_count" to 0,
            "date" to 1_000_000_000_000,
        )
        database.insertOrThrow("messages", null, contentValuesOf(*(defaults.toMap() + values).toList().toTypedArray()))
        database.insertOrThrow("messages_fulltext", null, contentValuesOf("docid" to id, "fulltext" to contents))
    }
}
