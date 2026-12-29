package com.fsck.k9.controller

import app.k9mail.legacy.mailstore.MessageStoreManager
import com.fsck.k9.mail.Address
import com.fsck.k9.mail.Message.RecipientType
import com.fsck.k9.mailstore.LocalMessage
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.message.filter.FilterActions
import net.thunderbird.feature.mail.message.filter.FilterDestination
import net.thunderbird.feature.mail.message.filter.FilterableAddress
import net.thunderbird.feature.mail.message.filter.FilterableMessage
import net.thunderbird.feature.mail.message.filter.MessageFilterMatcher
import net.thunderbird.feature.mail.message.filter.MessageFilterRepository

private const val TAG = "MessageFilterOperations"

/**
 * Applies the account's message filters to new messages.
 */
internal class MessageFilterOperations(
    private val messagingController: MessagingController,
    private val messageStoreManager: MessageStoreManager,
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
    fun applyFilters(accountId: AccountId, message: LocalMessage): Boolean {
        val folderId = message.folder.folderId
        if (message.isSet(Flag.SEEN) || accountManager.findById(accountId)?.inboxFolderId != folderId) return false

        return try {
            matcher.findActions(filterRepository.getFilters(accountId), message.toFilterableMessage())
                .fold(false) { isLeaving, actions -> applyActions(accountId, folderId, message, actions) || isLeaving }
        } catch (e: Exception) {
            // A problem with a filter must not stop new messages from arriving
            logger.error(TAG, e) { "Couldn't apply message filters" }
            false
        }
    }

    private fun applyActions(
        accountId: AccountId,
        folderId: FolderId,
        message: LocalMessage,
        actions: FilterActions,
    ): Boolean {
        val flags = listOfNotNull(
            actions.tag,
            Flag.FLAGGED.takeIf { actions.addStar },
            Flag.SEEN.takeIf { actions.markAsRead },
        )
        for (flag in flags) {
            messagingController.setFlag(accountId, folderId, listOf(message), flag, true)
        }

        return when (val destination = actions.destination) {
            FilterDestination.Inbox -> false

            FilterDestination.Trash -> {
                messagingController.deleteMessages(listOf(message.makeMessageReference()))
                true
            }

            is FilterDestination.Folder -> moveMessage(accountId, folderId, message, destination.folderId)
        }
    }

    private fun moveMessage(
        accountId: AccountId,
        folderId: FolderId,
        message: LocalMessage,
        destinationFolderId: FolderId,
    ): Boolean {
        val canMove = destinationFolderId != folderId &&
            messagingController.isMoveCapable(accountId) &&
            messageStoreManager.getMessageStore(accountId).getFolder(destinationFolderId) { true } == true
        if (!canMove) {
            logger.warn(TAG) { "Message filter can't move message to the selected folder" }
            return false
        }

        messagingController.moveMessages(
            accountId,
            folderId,
            listOf(message.makeMessageReference()),
            destinationFolderId,
        )
        return true
    }

    private fun LocalMessage.toFilterableMessage() = FilterableMessage(
        from = from.toFilterableAddresses(),
        to = getRecipients(RecipientType.TO).toFilterableAddresses(),
        cc = getRecipients(RecipientType.CC).toFilterableAddresses(),
        subject = subject.orEmpty(),
    )

    private fun Array<Address>?.toFilterableAddresses(): List<FilterableAddress> {
        return orEmpty().map { FilterableAddress(email = it.address.orEmpty(), name = it.personal) }
    }
}
