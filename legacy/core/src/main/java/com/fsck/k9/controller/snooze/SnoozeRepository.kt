package com.fsck.k9.controller.snooze

import android.content.Context
import androidx.core.content.edit
import app.k9mail.legacy.message.controller.MessageReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Remembers which messages the user doesn't want to see before a certain time.
 *
 * This is only stored on the device. On the server the message stays where it is.
 */
interface SnoozeRepository {
    val snoozedMessages: StateFlow<Map<MessageReference, Snooze>>

    fun update(transform: (Map<MessageReference, Snooze>) -> Map<MessageReference, Snooze>)
}

/**
 * @property until When the message is displayed again, in milliseconds since the epoch.
 * @property isReturned `true` once the user was told that the message is back. The entry is kept because the message is
 *   listed as if it had arrived at that time.
 */
data class Snooze(
    val until: Long,
    val isReturned: Boolean = false,
) {
    fun isHidden(now: Long): Boolean = !isReturned && now < until
}

internal class SharedPreferencesSnoozeRepository(context: Context) : SnoozeRepository {
    private val preferences = context.getSharedPreferences("snoozed_messages", Context.MODE_PRIVATE)
    private val mutableSnoozedMessages = MutableStateFlow(load())

    override val snoozedMessages = mutableSnoozedMessages.asStateFlow()

    @Synchronized
    override fun update(transform: (Map<MessageReference, Snooze>) -> Map<MessageReference, Snooze>) {
        mutableSnoozedMessages.update(transform)
        save(mutableSnoozedMessages.value)
    }

    private fun load(): Map<MessageReference, Snooze> {
        return preferences.all.mapNotNull { (key, value) ->
            val messageReference = MessageReference.parse(key)
            val time = value as? Long
            if (messageReference == null || time == null) {
                null
            } else {
                // A negative time is used for messages that have been returned
                messageReference to Snooze(until = if (time < 0) -time else time, isReturned = time < 0)
            }
        }.toMap()
    }

    private fun save(snoozedMessages: Map<MessageReference, Snooze>) {
        preferences.edit {
            clear()
            for ((messageReference, snooze) in snoozedMessages) {
                putLong(messageReference.toIdentityString(), if (snooze.isReturned) -snooze.until else snooze.until)
            }
        }
    }
}
