package net.thunderbird.feature.mail.message.filter

import net.thunderbird.feature.account.AccountId

/**
 * Stores the message filters of each account.
 */
interface MessageFilterRepository {
    /**
     * Returns the filters in the order in which they are applied.
     */
    fun getFilters(accountId: AccountId): List<MessageFilter>

    fun saveFilters(accountId: AccountId, filters: List<MessageFilter>)

    fun removeFilters(accountId: AccountId)
}
