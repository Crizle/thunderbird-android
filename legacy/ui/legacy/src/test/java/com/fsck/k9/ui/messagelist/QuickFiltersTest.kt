package com.fsck.k9.ui.messagelist

import app.k9mail.legacy.message.controller.MessageReference
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import com.fsck.k9.FakeLegacyAccount
import com.fsck.k9.controller.snooze.Snooze
import com.fsck.k9.ui.tag.MessageTag
import net.thunderbird.core.android.account.SortType
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.mail.message.MessageIdFactory
import net.thunderbird.feature.search.legacy.LocalMessageSearch
import org.junit.Test

private const val NOW = 1_000L

class QuickFiltersTest {
    private val account = FakeLegacyAccount.create()
    private val folderId = FolderIdFactory.create()

    @Test
    fun `message has to match all filters and one of the tags`() {
        val matching = createItem("1", isStarred = true, tags = listOf(MessageTag.WORK, MessageTag.LATER))
        val messages = listOf(
            matching,
            createItem("2", isStarred = false, tags = listOf(MessageTag.WORK)),
            createItem("3", isStarred = true, tags = listOf(MessageTag.LATER)),
            createItem("4", isStarred = true, isRead = true, tags = listOf(MessageTag.WORK)),
        )
        val quickFilters = QuickFilters(
            filters = setOf(QuickFilter.UNREAD, QuickFilter.STARRED),
            tags = setOf(MessageTag.WORK, MessageTag.PERSONAL),
        )

        assertThat(messages.applyQuickFilters(createConfig(quickFilters))).containsExactly(matching)
    }

    @Test
    fun `message that is open stays in the list after it was marked as read`() {
        val message = createItem("1", isRead = true)
        val config = createConfig(QuickFilters(setOf(QuickFilter.UNREAD)), activeMessage = message.messageReference)

        assertThat(listOf(message, createItem("2", isRead = true)).applyQuickFilters(config)).containsExactly(message)
    }

    @Test
    fun `snoozed message is hidden, and listed as new when it's back`() {
        val messages = listOf(createItem("1"), createItem("2"), createItem("3"), createItem("4"))
        val snoozedMessages = mapOf(
            messages[0].messageReference to Snooze(until = NOW + 1),
            messages[1].messageReference to Snooze(until = NOW - 1),
            messages[2].messageReference to Snooze(until = NOW - 2, isReturned = true),
        )

        val result = messages.applySnooze(snoozedMessages, createConfig(), NOW)

        assertThat(result.map { it.messageUid to it.messageDate }).containsExactly(
            "2" to NOW - 1,
            "3" to NOW - 2,
            "4" to 0L,
        )
    }

    @Test
    fun `snoozed filter only includes messages that are hidden otherwise`() {
        val messages = listOf(createItem("1"), createItem("2"), createItem("3"))
        val snoozedMessages = mapOf(
            messages[0].messageReference to Snooze(until = NOW + 1),
            messages[1].messageReference to Snooze(until = NOW - 1),
        )
        val config = createConfig(QuickFilters(setOf(QuickFilter.SNOOZED)))

        val result = messages.applySnooze(snoozedMessages, config, NOW).applyQuickFilters(config)

        assertThat(result.map { it.messageUid }).containsExactly("1")
    }

    @Test
    fun `search finds snoozed messages`() {
        val message = createItem("1")
        val config = createConfig(isManualSearch = true)

        val result = listOf(message).applySnooze(mapOf(message.messageReference to Snooze(NOW + 1)), config, NOW)

        assertThat(result).containsExactly(message)
    }

    @Test
    fun `filters can be stored as text`() {
        val quickFilters = QuickFilters(setOf(QuickFilter.ATTACHMENTS), setOf(MessageTag.LATER))

        assertThat(QuickFilters.fromStringList(quickFilters.toStringList())).isEqualTo(quickFilters)
    }

    private fun createConfig(
        quickFilters: QuickFilters = QuickFilters(),
        activeMessage: MessageReference? = null,
        isManualSearch: Boolean = false,
    ) = MessageListConfig(
        search = LocalMessageSearch().apply { this.isManualSearch = isManualSearch },
        showingThreadedList = false,
        sortType = SortType.SORT_DATE,
        sortAscending = false,
        sortDateAscending = false,
        activeMessage = activeMessage,
        sortOverrides = emptyMap(),
        quickFilters = quickFilters,
    )

    private fun createItem(
        uid: String,
        isRead: Boolean = false,
        isStarred: Boolean = false,
        tags: List<MessageTag> = emptyList(),
    ) = MessageListItem(
        account = account,
        subject = "Subject",
        threadCount = 0,
        messageDate = 0,
        internalDate = 0,
        displayName = "Sender",
        displayAddress = null,
        displayMessageDateTime = "",
        previewText = "",
        isMessageEncrypted = false,
        isRead = isRead,
        isStarred = isStarred,
        isAnswered = false,
        isForwarded = false,
        hasAttachments = false,
        uniqueId = 0,
        folderId = folderId,
        messageUid = uid,
        messageId = MessageIdFactory.create(),
        threadRoot = 0,
        contactColor = 0,
        tags = tags,
    )
}
