package net.thunderbird.core.common.mail

/**
 * Flags that can be applied to Messages.
 */
enum class Flag {
    DELETED,
    SEEN,
    ANSWERED,
    FLAGGED,
    DRAFT,
    RECENT,
    FORWARDED,

    // The five standard message tags of the desktop client. On the server they are the keywords `$label1` to `$label5`.
    // These names are stored in the database, so don't rename them.

    /** Important */
    LABEL_1,

    /** Work */
    LABEL_2,

    /** Personal */
    LABEL_3,

    /** To Do */
    LABEL_4,

    /** Later */
    LABEL_5,

    // The following flags are for internal library use only.

    /**
     * Delete and remove from the LocalStore immediately.
     */
    X_DESTROYED,

    /**
     * Sending of an unsent message failed. It will be retried. Used to show status.
     */
    X_SEND_FAILED,

    /**
     * Sending of an unsent message is in progress.
     */
    X_SEND_IN_PROGRESS,

    /**
     * Indicates that a message is fully downloaded from the server and can be viewed normally.
     * This does not include attachments, which are never downloaded fully.
     */
    X_DOWNLOADED_FULL,

    /**
     * Indicates that a message is partially downloaded from the server and can be viewed but
     * more content is available on the server.
     * This does not include attachments, which are never downloaded fully.
     */
    X_DOWNLOADED_PARTIAL,

    /**
     * Indicates that the copy of a message to the Sent folder has started.
     */
    X_REMOTE_COPY_STARTED,

    /**
     * Messages with this flag have been migrated from database version 50 or earlier.
     * This earlier database format did not preserve the original mime structure of a
     * mail, which means messages migrated to the newer database structure may be
     * incomplete or broken.
     * TODO Messages with this flag should be redownloaded, if possible.
     */
    X_MIGRATED_FROM_V50,

    /**
     * This flag is used for drafts where the message should be sent as PGP/INLINE.
     */
    X_DRAFT_OPENPGP_INLINE,

    /**
     * This flag is added to messages when their subject is overridden with a decrypted one in the database.
     */
    X_SUBJECT_DECRYPTED,
    ;

    companion object {
        /**
         * Message tags and the keywords that represent them on the server.
         */
        val LABEL_KEYWORDS: Map<Flag, String> = mapOf(
            LABEL_1 to $$"$label1",
            LABEL_2 to $$"$label2",
            LABEL_3 to $$"$label3",
            LABEL_4 to $$"$label4",
            LABEL_5 to $$"$label5",
        )

        /**
         * Returns the message tag for a server [keyword], or `null` if the keyword isn't a supported tag.
         */
        @JvmStatic
        fun fromLabelKeyword(keyword: String): Flag? {
            return LABEL_KEYWORDS.entries.firstOrNull { it.value.equals(keyword, ignoreCase = true) }?.key
        }

        /**
         * Parses a comma separated list of flag names. Empty and unknown names are ignored.
         */
        fun parseNames(names: String?): Set<Flag> {
            if (names.isNullOrBlank()) return emptySet()

            return names.split(',').mapNotNull { name -> entries.firstOrNull { it.name == name } }.toSet()
        }
    }
}
