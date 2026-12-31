package com.fsck.k9.controller

import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.message.filter.FilterActions
import net.thunderbird.feature.mail.message.filter.FilterDestination
import net.thunderbird.feature.mail.message.filter.MessageFilterMatcher
import net.thunderbird.feature.mail.message.filter.MessageFilterRepository

private const val TAG = "MessageFilterOperations"

/**
 * Applies the account's message filters to new messages.
 */
internal class MessageFilterOperations(
    private val accountManager: LegacyAccountManager,
    private val filterRepository: MessageFilterRepository,
    private val logger: Logger,
) {
    private val matcher = MessageFilterMatcher()

    /**
     * Applies all matching filters to [message].
     *
     * Only looks at unread messages in the inbox. This way a message that was read and then moved back to the inbox on
     * another device isn't filtered again.
     *
     * @return `true` if the message is about to leave the inbox.
     */
    @Suppress("TooGenericExceptionCaught")
    fun applyFilters(accountId: AccountId, message: IncomingMessage): Boolean {
        if (message.isRead || accountManager.findById(accountId)?.inboxFolderId != message.folderId) return false

        return try {
            findActions(accountId, message)
                .fold(false) { isLeaving, actions -> applyActions(message, actions) || isLeaving }
        } catch (e: Exception) {
            // A problem with a filter must not stop new messages from arriving
            logger.error(TAG, e) { "Couldn't apply message filters" }
            false
        }
    }

    /**
     * Applies all matching filters to a message that arrived earlier, whether it's read or not.
     *
     * @return `true` if at least one filter matched.
     */
    @Suppress("TooGenericExceptionCaught")
    fun applyFiltersToExistingMessage(accountId: AccountId, message: IncomingMessage): Boolean {
        return try {
            val actions = findActions(accountId, message)
            actions.forEach { applyActions(message, it) }
            actions.isNotEmpty()
        } catch (e: Exception) {
            logger.error(TAG, e) { "Couldn't apply message filters to existing message" }
            false
        }
    }

    private fun findActions(accountId: AccountId, message: IncomingMessage): List<FilterActions> {
        return matcher.findActions(filterRepository.getFilters(accountId), message.toFilterableMessage())
    }

    private fun applyActions(message: IncomingMessage, actions: FilterActions): Boolean {
        val flags = listOfNotNull(
            actions.tag,
            Flag.FLAGGED.takeIf { actions.addStar },
            Flag.SEEN.takeIf { actions.markAsRead },
        )
        flags.forEach(message::setFlag)

        return when (val destination = actions.destination) {
            FilterDestination.Inbox -> false

            FilterDestination.Trash -> {
                message.delete()
                true
            }

            is FilterDestination.Folder -> moveMessage(message, destination.folderId)
        }
    }

    private fun moveMessage(message: IncomingMessage, destinationFolderId: FolderId): Boolean {
        if (destinationFolderId == message.folderId || !message.canMoveTo(destinationFolderId)) {
            logger.warn(TAG) { "Message filter can't move message to the selected folder" }
            return false
        }

        message.moveTo(destinationFolderId)
        return true
    }
}
