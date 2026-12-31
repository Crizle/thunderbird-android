package com.fsck.k9.controller.deferred

import app.k9mail.legacy.message.controller.MessageReference
import com.fsck.k9.job.DeferredWork
import com.fsck.k9.job.DeferredWorkScheduler
import com.fsck.k9.mail.Message
import java.util.Date
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.core.preference.GeneralSettingsManager
import net.thunderbird.feature.account.AccountId

private const val MILLIS_PER_SECOND = 1000L

/**
 * Sends messages later: either at a time picked by the user, or after a short period in which sending can be undone.
 */
class DelayedSendManager(
    private val outbox: Outbox,
    private val deferredWorkScheduler: DeferredWorkScheduler,
    private val undoSendSettings: UndoSendSettings,
    private val accountManager: LegacyAccountManager,
    private val generalSettingsManager: GeneralSettingsManager,
    private val clock: Clock,
    private val coroutineScope: CoroutineScope,
) {
    private val mutableUndoableMessage = MutableStateFlow<UndoableMessage?>(null)

    /**
     * The message that was written last, as long as sending it can be undone.
     */
    val undoableMessage: StateFlow<UndoableMessage?> = mutableUndoableMessage.asStateFlow()

    /**
     * Send a message as soon as the time to undo that is over.
     *
     * @param plaintextSubject The subject if this is an OpenPGP message. These are sent right away, because they can't
     *   be turned back into an editable draft.
     */
    fun send(accountId: AccountId, message: Message, plaintextSubject: String?) {
        val undoSeconds = undoSendSettings.delaySeconds
        val canUndo = undoSeconds > 0 && plaintextSubject == null &&
            accountManager.findById(accountId)?.draftsFolderId != null

        if (!canUndo) {
            outbox.add(accountId, message, plaintextSubject, sendAt = null)
            return
        }

        val sendAt = clock.now().toEpochMilliseconds() + undoSeconds * MILLIS_PER_SECOND
        val messageReference = outbox.add(accountId, message, plaintextSubject = null, sendAt = sendAt) ?: return
        deferredWorkScheduler.schedule(DeferredWork.SEND_MESSAGES, sendAt)

        val undoableMessage = UndoableMessage(messageReference, sendAt)
        mutableUndoableMessage.value = undoableMessage

        coroutineScope.launch {
            delay(undoSeconds * MILLIS_PER_SECOND)
            mutableUndoableMessage.compareAndSet(undoableMessage, null)
            outbox.sendDueMessages(accountId)
        }
    }

    /**
     * Send a message at the time that was picked by the user.
     */
    fun sendAt(accountId: AccountId, message: Message, plaintextSubject: String?, time: Long) {
        // Recipients should see when the message was sent, not when it was written
        message.setSentDate(Date(time), generalSettingsManager.getConfig().privacy.isHideTimeZone)

        outbox.add(accountId, message, plaintextSubject, sendAt = time)
        deferredWorkScheduler.schedule(DeferredWork.SEND_MESSAGES, time)
    }

    /**
     * Stop sending a message.
     *
     * @return The draft that contains the message, or `null` if it was too late.
     */
    suspend fun undo(message: UndoableMessage): MessageReference? {
        mutableUndoableMessage.compareAndSet(message, null)
        return outbox.moveToDrafts(message.messageReference)
    }

    suspend fun sendDueMessages() {
        for (accountId in accountManager.findAll().map { it.id }) {
            outbox.sendDueMessages(accountId)
        }
    }
}

data class UndoableMessage(
    val messageReference: MessageReference,
    val sendAt: Long,
)
