package com.fsck.k9.controller.deferred

import app.k9mail.legacy.mailstore.MessageStoreManager
import app.k9mail.legacy.message.controller.MessageReference
import com.fsck.k9.controller.MessagingController
import com.fsck.k9.controller.MessagingControllerCommands.PendingAppend
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.MessageDownloadState
import com.fsck.k9.mailstore.SaveMessageDataCreator
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.feature.account.AccountId

private const val TAG = "DefaultOutbox"
private val DRAFT_UPLOAD_DELAY = 5.seconds

/**
 * Everything that touches messages in the Outbox runs on the command queue of [MessagingController]. That way a message
 * can't be turned into a draft while it is being sent.
 */
internal class DefaultOutbox(
    private val messagingController: MessagingController,
    private val messageStoreManager: MessageStoreManager,
    private val saveMessageDataCreator: SaveMessageDataCreator,
    private val accountManager: LegacyAccountManager,
    private val coroutineScope: CoroutineScope,
    private val logger: Logger,
) : Outbox {

    override fun add(
        accountId: AccountId,
        message: Message,
        plaintextSubject: String?,
        sendAt: Long?,
    ): MessageReference? {
        return messagingController.sendMessage(accountId, message, plaintextSubject, listener = null, sendAt = sendAt)
    }

    override suspend fun sendDueMessages(accountId: AccountId) {
        messagingController.sendPendingMessages(accountId, listener = null)
        // Commands are processed in order, so when this one runs the messages have been sent
        runOnCommandQueue("awaitSendPendingMessages") { }
    }

    override suspend fun moveToDrafts(messageReference: MessageReference): MessageReference? {
        return runOnCommandQueue("undoSend") { moveToDraftsBlocking(messageReference) }
    }

    @Suppress("ReturnCount")
    private fun moveToDraftsBlocking(messageReference: MessageReference): MessageReference? {
        val (accountId, outboxFolderId, uid) = messageReference
        val draftsFolderId = accountManager.findById(accountId)?.draftsFolderId ?: return null

        val message = messagingController.loadMessage(accountId, outboxFolderId, uid)
        val messageStore = messageStoreManager.getMessageStore(accountId)
        val draftId = messageStore.saveLocalMessage(
            folderId = draftsFolderId,
            messageData = saveMessageDataCreator.createSaveMessageData(
                message,
                MessageDownloadState.FULL,
                message.subject,
            ),
        )
        val draftUid = messageStore.getMessageServerId(draftId) ?: return null
        message.destroy()

        if (messagingController.supportsUpload(accountId)) {
            messagingController.queuePendingCommand(accountId, PendingAppend.create(draftsFolderId, draftUid))

            // The upload changes the UID. Leave some time to open the draft first.
            coroutineScope.launch {
                delay(DRAFT_UPLOAD_DELAY)
                messagingController.processPendingCommands(accountId)
            }
        }

        return MessageReference(accountId, draftsFolderId, draftUid)
    }

    private suspend fun <T> runOnCommandQueue(description: String, block: () -> T): T? {
        return suspendCancellableCoroutine { continuation ->
            messagingController.putBackground(description, null) {
                val result = runCatching(block)
                    .onFailure { logger.error(tag = TAG, throwable = it) { "Command '$description' failed" } }
                    .getOrNull()
                continuation.resume(result)
            }
        }
    }
}
