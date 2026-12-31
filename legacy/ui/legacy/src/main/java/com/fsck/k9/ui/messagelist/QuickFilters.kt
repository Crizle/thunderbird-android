package com.fsck.k9.ui.messagelist

import androidx.annotation.StringRes
import app.k9mail.legacy.message.controller.MessageReference
import com.fsck.k9.controller.snooze.Snooze
import com.fsck.k9.ui.R
import com.fsck.k9.ui.tag.MessageTag

enum class QuickFilter(@param:StringRes val nameResId: Int) {
    UNREAD(R.string.quick_filter_unread),
    STARRED(R.string.quick_filter_starred),
    ATTACHMENTS(R.string.quick_filter_attachments),
    SNOOZED(R.string.quick_filter_snoozed),
}

/**
 * Narrows down the message list.
 *
 * A message has to match all of the [filters], and have at least one of the [tags] if there are any.
 */
data class QuickFilters(
    val filters: Set<QuickFilter> = emptySet(),
    val tags: Set<MessageTag> = emptySet(),
) {
    val isActive: Boolean
        get() = filters.isNotEmpty() || tags.isNotEmpty()

    fun toStringList(): List<String> = filters.map { it.name } + tags.map { it.name }

    companion object {
        fun fromStringList(names: List<String>): QuickFilters {
            return QuickFilters(
                filters = QuickFilter.entries.filterTo(mutableSetOf()) { it.name in names },
                tags = MessageTag.entries.filterTo(mutableSetOf()) { it.name in names },
            )
        }
    }
}

internal fun List<MessageListItem>.applyQuickFilters(config: MessageListConfig): List<MessageListItem> {
    val quickFilters = config.quickFilters
    if (!quickFilters.isActive) return this

    return filter { item ->
        // Don't remove the message that is being displayed after it was marked as read
        item.messageReference == config.activeMessage || quickFilters.matches(item, config)
    }
}

private fun QuickFilters.matches(item: MessageListItem, config: MessageListConfig): Boolean {
    val override = config.sortOverrides[item.messageReference]
    val matchesFilters = filters.all { filter ->
        when (filter) {
            QuickFilter.UNREAD -> !(override?.isRead ?: item.isRead)
            QuickFilter.STARRED -> override?.isStarred ?: item.isStarred
            QuickFilter.ATTACHMENTS -> item.hasAttachments
            // Handled by [applySnooze]
            QuickFilter.SNOOZED -> true
        }
    }

    return matchesFilters && (tags.isEmpty() || item.tags.any { it in tags })
}

/**
 * Hides snoozed messages, and lists messages that are back as if they had just arrived.
 *
 * If the user asked for snoozed messages, only these are included.
 */
internal fun List<MessageListItem>.applySnooze(
    snoozedMessages: Map<MessageReference, Snooze>,
    config: MessageListConfig,
    now: Long,
): List<MessageListItem> {
    val showSnoozedMessages = QuickFilter.SNOOZED in config.quickFilters.filters

    return mapNotNull { item ->
        val snooze = snoozedMessages[item.messageReference]
        val isHidden = snooze?.isHidden(now) == true
        when {
            showSnoozedMessages && !isHidden -> null
            !showSnoozedMessages && isHidden -> item.takeIf { config.search.isManualSearch }
            snooze == null -> item
            else -> item.copy(messageDate = snooze.until, internalDate = snooze.until)
        }
    }
}
