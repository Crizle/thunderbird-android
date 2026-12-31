package com.fsck.k9.controller.snooze

import app.k9mail.legacy.message.controller.MessageReference
import com.fsck.k9.controller.MessagingController
import com.fsck.k9.notification.NotificationController
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.common.mail.Flag

/**
 * Changes to messages that are snoozed.
 */
interface SnoozedMessageOperations {
    fun markAsRead(messageReferences: List<MessageReference>)

    /**
     * Mark the message as unread and show a notification.
     *
     * @return `false` if the message no longer exists.
     */
    suspend fun returnMessage(messageReference: MessageReference): Boolean
}

private const val TAG = "SnoozedMessageOperations"

internal class DefaultSnoozedMessageOperations(
    private val messagingController: MessagingController,
    private val notificationController: NotificationController,
    private val logger: Logger,
) : SnoozedMessageOperations {

    override fun markAsRead(messageReferences: List<MessageReference>) {
        messagingController.putBackground("markSnoozedMessagesAsRead", null) {
            for (messageReference in messageReferences) {
                val (accountId, folderId, uid) = messageReference
                messagingController.setFlag(accountId, folderId, uid, Flag.SEEN, true)
                messagingController.cancelNotificationForMessage(accountId, messageReference)
            }
        }
    }

    override suspend fun returnMessage(messageReference: MessageReference): Boolean {
        return suspendCancellableCoroutine { continuation ->
            messagingController.putBackground("returnSnoozedMessage", null) {
                val result = runCatching { returnMessageBlocking(messageReference) }
                    .onFailure { logger.debug(tag = TAG, throwable = it) { "Snoozed message is gone" } }
                continuation.resume(result.isSuccess)
            }
        }
    }

    private fun returnMessageBlocking(messageReference: MessageReference) {
        val (accountId, folderId, uid) = messageReference
        val message = messagingController.loadMessageMetadata(accountId, folderId, uid)

        messagingController.setFlag(accountId, folderId, uid, Flag.SEEN, false)
        notificationController.addNewMailNotification(accountId, message, silent = false)
    }
}
