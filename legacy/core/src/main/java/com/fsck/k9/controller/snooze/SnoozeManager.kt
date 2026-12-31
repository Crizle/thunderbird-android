package com.fsck.k9.controller.snooze

import app.k9mail.legacy.message.controller.MessageReference
import com.fsck.k9.job.DeferredWork
import com.fsck.k9.job.DeferredWorkScheduler
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Hides messages and brings them back at a later time.
 */
class SnoozeManager(
    private val repository: SnoozeRepository,
    private val snoozedMessageOperations: SnoozedMessageOperations,
    private val deferredWorkScheduler: DeferredWorkScheduler,
    private val clock: Clock,
) {
    private val mutex = Mutex()

    fun snooze(messageReferences: List<MessageReference>, until: Long) {
        repository.update { snoozedMessages -> snoozedMessages + messageReferences.associateWith { Snooze(until) } }

        // Hidden messages shouldn't be included in the number of unread messages
        snoozedMessageOperations.markAsRead(messageReferences)
        deferredWorkScheduler.schedule(DeferredWork.RETURN_SNOOZED_MESSAGES, until)
    }

    /**
     * Display messages again without waiting for the time that was picked.
     */
    fun cancelSnooze(messageReferences: List<MessageReference>) {
        repository.update { snoozedMessages -> snoozedMessages - messageReferences.toSet() }
    }

    /**
     * Mark messages as unread and notify the user about them if it's time to show them again.
     */
    suspend fun returnDueMessages() = mutex.withLock {
        val now = clock.now().toEpochMilliseconds()
        val dueMessages = repository.snoozedMessages.value
            .filterValues { !it.isReturned && it.until <= now }

        for ((messageReference, snooze) in dueMessages) {
            val messageExists = snoozedMessageOperations.returnMessage(messageReference)

            repository.update { snoozedMessages ->
                when {
                    // The user picked a new time in the meantime
                    snoozedMessages[messageReference] != snooze -> snoozedMessages
                    messageExists -> snoozedMessages + (messageReference to snooze.copy(isReturned = true))
                    else -> snoozedMessages - messageReference
                }
            }
        }

        removeOldEntries(now)
    }

    private fun removeOldEntries(now: Long) {
        repository.update { snoozedMessages ->
            snoozedMessages.filterValues { !it.isReturned || it.until > now - RETURNED_MESSAGE_LIFETIME }
        }
    }

    private companion object {
        val RETURNED_MESSAGE_LIFETIME = 30.days.inWholeMilliseconds
    }
}
