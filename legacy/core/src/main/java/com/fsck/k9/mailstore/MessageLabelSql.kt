package com.fsck.k9.mailstore

import net.thunderbird.core.common.mail.Flag

/**
 * SQL to change message tags. They don't have a column of their own, but are part of the comma separated list in the
 * `flags` column.
 */
internal object MessageLabelSql {
    @JvmStatic
    fun isLabel(flag: Flag): Boolean = flag in Flag.LABEL_KEYWORDS

    /**
     * Creates the assignment for the `SET` clause of an `UPDATE messages` statement.
     */
    @JvmStatic
    fun createAssignment(flag: Flag, newState: Boolean): String {
        require(isLabel(flag)) { "Not a message tag: $flag" }

        // Remove the tag first, so adding it twice doesn't create a duplicate entry
        val otherFlags = "TRIM(REPLACE(',' || COALESCE(flags, '') || ',', ',${flag.name},', ','), ',')"

        return if (newState) {
            "flags = TRIM($otherFlags || ',${flag.name}', ',')"
        } else {
            "flags = $otherFlags"
        }
    }
}
