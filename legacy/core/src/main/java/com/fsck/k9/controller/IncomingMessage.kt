package com.fsck.k9.controller

import app.k9mail.legacy.mailstore.MessageStoreManager
import com.fsck.k9.mail.Address
import com.fsck.k9.mail.Message.RecipientType
import com.fsck.k9.mailstore.LocalMessage
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.message.filter.FilterableAddress
import net.thunderbird.feature.mail.message.filter.FilterableMessage

/**
 * A new message and what message filters can do with it.
 */
internal interface IncomingMessage {
    val folderId: FolderId
    val isRead: Boolean

    fun toFilterableMessage(): FilterableMessage
    fun setFlag(flag: Flag)
    fun delete()
    fun canMoveTo(folderId: FolderId): Boolean
    fun moveTo(folderId: FolderId)
}

internal class LocalIncomingMessage(
    private val messagingController: MessagingController,
    private val messageStoreManager: MessageStoreManager,
    private val accountId: AccountId,
    private val message: LocalMessage,
) : IncomingMessage {
    override val folderId: FolderId
        get() = message.folder.folderId

    override val isRead: Boolean
        get() = message.isSet(Flag.SEEN)

    override fun toFilterableMessage() = FilterableMessage(
        from = message.from.toFilterableAddresses(),
        to = message.getRecipients(RecipientType.TO).toFilterableAddresses(),
        cc = message.getRecipients(RecipientType.CC).toFilterableAddresses(),
        subject = message.subject.orEmpty(),
    )

    override fun setFlag(flag: Flag) {
        messagingController.setFlag(accountId, folderId, listOf(message), flag, true)
    }

    override fun delete() {
        messagingController.deleteMessages(listOf(message.makeMessageReference()))
    }

    override fun canMoveTo(folderId: FolderId): Boolean {
        return messagingController.isMoveCapable(accountId) &&
            messageStoreManager.getMessageStore(accountId).getFolder(folderId) { true } == true
    }

    override fun moveTo(folderId: FolderId) {
        messagingController.moveMessages(
            accountId,
            this.folderId,
            listOf(message.makeMessageReference()),
            folderId,
        )
    }

    private fun Array<Address>?.toFilterableAddresses(): List<FilterableAddress> {
        return orEmpty().map { FilterableAddress(email = it.address.orEmpty(), name = it.personal) }
    }
}
