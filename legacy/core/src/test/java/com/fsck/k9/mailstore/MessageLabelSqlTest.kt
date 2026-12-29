package com.fsck.k9.mailstore

import android.database.sqlite.SQLiteDatabase
import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import net.thunderbird.core.android.testing.RobolectricTest
import net.thunderbird.core.common.mail.Flag
import org.junit.Test

class MessageLabelSqlTest : RobolectricTest() {
    @Test
    fun `add label`() {
        assertThat(update(flags = null, Flag.LABEL_1, newState = true)).isEqualTo("LABEL_1")
        assertThat(update(flags = "", Flag.LABEL_1, newState = true)).isEqualTo("LABEL_1")
        assertThat(update(flags = "LABEL_2", Flag.LABEL_1, newState = true)).isEqualTo("LABEL_2,LABEL_1")
    }

    @Test
    fun `add label that is already set`() {
        assertThat(update(flags = "LABEL_1", Flag.LABEL_1, newState = true)).isEqualTo("LABEL_1")
    }

    @Test
    fun `remove label`() {
        assertThat(update(flags = null, Flag.LABEL_1, newState = false)).isEqualTo("")
        assertThat(update(flags = "LABEL_1", Flag.LABEL_1, newState = false)).isEqualTo("")
        assertThat(update(flags = "X_DOWNLOADED_FULL,LABEL_1,LABEL_2", Flag.LABEL_1, newState = false))
            .isEqualTo("X_DOWNLOADED_FULL,LABEL_2")
    }

    @Test
    fun `flag that is not a label`() {
        assertFailure { MessageLabelSql.createAssignment(Flag.SEEN, newState = true) }
            .isInstanceOf<IllegalArgumentException>()
    }

    private fun update(flags: String?, flag: Flag, newState: Boolean): String {
        return SQLiteDatabase.create(null).use { database ->
            database.execSQL("CREATE TABLE messages (flags TEXT)")
            database.execSQL("INSERT INTO messages (flags) VALUES (?)", arrayOf(flags))

            database.execSQL("UPDATE messages SET " + MessageLabelSql.createAssignment(flag, newState))

            database.rawQuery("SELECT flags FROM messages", null).use { cursor ->
                cursor.moveToFirst()
                cursor.getString(0)
            }
        }
    }
}
