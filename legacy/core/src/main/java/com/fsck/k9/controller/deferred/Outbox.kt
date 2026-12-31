package com.fsck.k9.controller.deferred

import app.k9mail.legacy.message.controller.MessageReference
import com.fsck.k9.mail.Message
import net.thunderbird.feature.account.AccountId

/**
 * The parts of the Outbox that are needed to send messages at a later time.
 */
interface Outbox {
    /**
     * @param sendAt The time at which to send the message, or `null` to start sending it right away.
     */
    fun add(accountId: AccountId, message: Message, plaintextSubject: String?, sendAt: Long?): MessageReference?

    /**
     * Send all messages whose time has come, and wait until that's done.
     */
    suspend fun sendDueMessages(accountId: AccountId)

    /**
     * Turn a message in the Outbox back into a draft.
     *
     * @return The draft, or `null` if the message could no longer be stopped.
     */
    suspend fun moveToDrafts(messageReference: MessageReference): MessageReference?
}
