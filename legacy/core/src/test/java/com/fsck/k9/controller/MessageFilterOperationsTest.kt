package com.fsck.k9.controller

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.fsck.k9.FakeLegacyAccount
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.android.account.fake.FakeLegacyAccountManager
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.mail.message.filter.FilterActions
import net.thunderbird.feature.mail.message.filter.FilterCondition
import net.thunderbird.feature.mail.message.filter.FilterDestination
import net.thunderbird.feature.mail.message.filter.FilterField
import net.thunderbird.feature.mail.message.filter.FilterOperator
import net.thunderbird.feature.mail.message.filter.FilterableAddress
import net.thunderbird.feature.mail.message.filter.FilterableMessage
import net.thunderbird.feature.mail.message.filter.MessageFilter
import net.thunderbird.feature.mail.message.filter.MessageFilterRepository
import org.junit.Test

class MessageFilterOperationsTest {
    private val inboxFolderId = FolderIdFactory.create()
    private val otherFolderId = FolderIdFactory.create()
    private val account = FakeLegacyAccount.ACCOUNT.copy(inboxFolderId = inboxFolderId)
    private val accountId = account.id
    private val filterRepository = FakeMessageFilterRepository()

    private val testSubject = MessageFilterOperations(
        accountManager = FakeLegacyAccountManager(listOf(account)),
        filterRepository = filterRepository,
        logger = TestLogger(),
    )

    @Test
    fun `flags should be set before the message is moved`() {
        val message = FakeIncomingMessage()
        addFilter(
            FilterActions(
                tag = Flag.LABEL_2,
                addStar = true,
                markAsRead = true,
                destination = FilterDestination.Folder(otherFolderId),
            ),
        )

        val result = testSubject.applyFilters(accountId, message)

        assertThat(result).isTrue()
        assertThat(message.changes).containsExactly(Flag.LABEL_2, Flag.FLAGGED, Flag.SEEN, otherFolderId)
    }

    @Test
    fun `trash should delete the message`() {
        val message = FakeIncomingMessage()
        addFilter(FilterActions(destination = FilterDestination.Trash))

        val result = testSubject.applyFilters(accountId, message)

        assertThat(result).isTrue()
        assertThat(message.changes).containsExactly("deleted")
    }

    @Test
    fun `message should stay in the inbox when the filter only adds a tag`() {
        val message = FakeIncomingMessage()
        addFilter(FilterActions(tag = Flag.LABEL_1))

        val result = testSubject.applyFilters(accountId, message)

        assertThat(result).isFalse()
        assertThat(message.changes).containsExactly(Flag.LABEL_1)
    }

    @Test
    fun `message should stay in the inbox when it can't be moved`() {
        val message = FakeIncomingMessage(canMove = false)
        addFilter(FilterActions(destination = FilterDestination.Folder(otherFolderId)))

        val result = testSubject.applyFilters(accountId, message)

        assertThat(result).isFalse()
        assertThat(message.changes).isEmpty()
    }

    @Test
    fun `messages that are read, elsewhere, or don't match should be left alone`() {
        val messages = listOf(
            FakeIncomingMessage(isRead = true),
            FakeIncomingMessage(folderId = otherFolderId),
            FakeIncomingMessage(subject = "Other"),
        )
        addFilter(FilterActions(destination = FilterDestination.Trash))

        messages.forEach { testSubject.applyFilters(accountId, it) }

        assertThat(messages.flatMap { it.changes }).isEmpty()
    }

    @Test
    fun `failure should not reach the caller`() {
        addFilter(FilterActions(addStar = true))

        val result = testSubject.applyFilters(accountId, FakeIncomingMessage(isFailing = true))

        assertThat(result).isFalse()
    }

    private fun addFilter(actions: FilterActions) {
        filterRepository.filters += MessageFilter(
            id = "id",
            name = "name",
            conditions = listOf(FilterCondition(FilterField.SUBJECT, FilterOperator.CONTAINS, "report")),
            actions = actions,
        )
    }

    private inner class FakeIncomingMessage(
        private val subject: String = "Weekly report",
        override val folderId: FolderId = inboxFolderId,
        override val isRead: Boolean = false,
        private val canMove: Boolean = true,
        private val isFailing: Boolean = false,
    ) : IncomingMessage {
        val changes = mutableListOf<Any>()

        override fun toFilterableMessage() = FilterableMessage(
            from = listOf(FilterableAddress(email = "sender@domain.example", name = null)),
            to = emptyList(),
            cc = emptyList(),
            subject = subject,
        )

        override fun setFlag(flag: Flag) {
            check(!isFailing)
            changes += flag
        }

        override fun delete() {
            changes += "deleted"
        }

        override fun canMoveTo(folderId: FolderId) = canMove

        override fun moveTo(folderId: FolderId) {
            changes += folderId
        }
    }
}

private class FakeMessageFilterRepository : MessageFilterRepository {
    val filters = mutableListOf<MessageFilter>()

    override fun getFilters(accountId: AccountId): List<MessageFilter> = filters

    override fun saveFilters(accountId: AccountId, filters: List<MessageFilter>) = error("not implemented")

    override fun removeFilters(accountId: AccountId) = error("not implemented")
}
