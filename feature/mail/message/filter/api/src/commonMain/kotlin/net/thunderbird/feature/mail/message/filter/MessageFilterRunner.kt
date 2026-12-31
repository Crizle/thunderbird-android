package net.thunderbird.feature.mail.message.filter

import net.thunderbird.feature.account.AccountId

/**
 * Applies the filters of an account to messages that are already in the inbox.
 */
interface MessageFilterRunner {
    /**
     * @return The number of messages that matched a filter.
     */
    suspend fun runOnInbox(accountId: AccountId): Int
}
