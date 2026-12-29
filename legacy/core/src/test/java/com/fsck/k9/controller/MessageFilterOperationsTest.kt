package com.fsck.k9.controller

import app.k9mail.legacy.mailstore.FolderDetailsAccessor
import app.k9mail.legacy.mailstore.FolderMapper
import app.k9mail.legacy.mailstore.ListenableMessageStore
import app.k9mail.legacy.mailstore.MessageStoreFactory
import app.k9mail.legacy.mailstore.MessageStoreManager
import app.k9mail.legacy.message.controller.MessageReference
import assertk.assertThat
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.fsck.k9.FakeLegacyAccount
import com.fsck.k9.mail.Address
import com.fsck.k9.mail.Message.RecipientType
import com.fsck.k9.mailstore.LocalFolder
import com.fsck.k9.mailstore.LocalMessage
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
import net.thunderbird.feature.mail.message.filter.MessageFilter
import net.thunderbird.feature.mail.message.filter.MessageFilterRepository
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions

class MessageFilterOperationsTest {
    private val inboxFolderId = FolderIdFactory.create()
    private val otherFolderId = FolderIdFactory.create()
    private val missingFolderId = FolderIdFactory.create()
    private val account = FakeLegacyAccount.ACCOUNT.copy(inboxFolderId = inboxFolderId)
    private val accountId = account.id

    private var isMoveCapable = true
    private val messagingController = mock<MessagingController> {
        on { isMoveCapable(eq(accountId)) } doAnswer { isMoveCapable }
    }
    private val messageStore = mock<ListenableMessageStore> {
        on { getFolder(eq(otherFolderId), any<FolderMapper<Boolean>>()) } doAnswer {
            it.getArgument<FolderMapper<Boolean>>(1).map(mock<FolderDetailsAccessor>())
        }
        on { getFolder(eq(missingFolderId), any<FolderMapper<Boolean>>()) } doReturn null
    }
    private val messageStoreFactory = object : MessageStoreFactory {
        override fun create(accountId: AccountId): ListenableMessageStore = messageStore
    }
    private val filterRepository = FakeMessageFilterRepository()

    private val testSubject = MessageFilterOperations(
        messagingController = messagingController,
        messageStoreManager = MessageStoreManager(messageStoreFactory),
        accountManager = FakeLegacyAccountManager(listOf(account)),
        filterRepository = filterRepository,
        logger = TestLogger(),
    )

    @Test
    fun `flags should be set before the message is moved`() {
        val message = createMessage()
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
        inOrder(messagingController) {
            for (flag in listOf(Flag.LABEL_2, Flag.FLAGGED, Flag.SEEN)) {
                verify(messagingController).setFlag(accountId, inboxFolderId, listOf(message), flag, true)
            }
            verify(messagingController)
                .moveMessages(accountId, inboxFolderId, listOf(message.makeMessageReference()), otherFolderId)
        }
    }

    @Test
    fun `trash should delete the message`() {
        val message = createMessage()
        addFilter(FilterActions(destination = FilterDestination.Trash))

        val result = testSubject.applyFilters(accountId, message)

        assertThat(result).isTrue()
        verify(messagingController).deleteMessages(listOf(message.makeMessageReference()))
    }

    @Test
    fun `message should stay in the inbox when the filter only adds a tag`() {
        addFilter(FilterActions(tag = Flag.LABEL_1))

        val result = testSubject.applyFilters(accountId, createMessage())

        assertThat(result).isFalse()
    }

    @Test
    fun `message should stay in the inbox when it can't be moved`() {
        addFilter(FilterActions(destination = FilterDestination.Folder(missingFolderId)))

        val missingFolderResult = testSubject.applyFilters(accountId, createMessage())
        filterRepository.filters.clear()
        addFilter(FilterActions(destination = FilterDestination.Folder(otherFolderId)))
        isMoveCapable = false
        val notMoveCapableResult = testSubject.applyFilters(accountId, createMessage())

        assertThat(missingFolderResult).isFalse()
        assertThat(notMoveCapableResult).isFalse()
        verify(messagingController, never()).moveMessages(any(), any(), any(), any())
    }

    @Test
    fun `messages that are read, elsewhere, or don't match should be left alone`() {
        addFilter(FilterActions(destination = FilterDestination.Trash))

        testSubject.applyFilters(accountId, createMessage(isRead = true))
        testSubject.applyFilters(accountId, createMessage(folderId = otherFolderId))
        testSubject.applyFilters(accountId, createMessage(subject = "Other"))

        verifyNoInteractions(messagingController)
    }

    @Test
    fun `failure should not reach the caller`() {
        addFilter(FilterActions(addStar = true))
        val failingController = mock<MessagingController> {
            on { setFlag(any(), any(), any<List<LocalMessage>>(), any(), any()) } doThrow IllegalStateException()
        }
        val testSubject = MessageFilterOperations(
            messagingController = failingController,
            messageStoreManager = MessageStoreManager(messageStoreFactory),
            accountManager = FakeLegacyAccountManager(listOf(account)),
            filterRepository = filterRepository,
            logger = TestLogger(),
        )

        val result = testSubject.applyFilters(accountId, createMessage())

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

    private fun createMessage(
        subject: String = "Weekly report",
        folderId: FolderId = inboxFolderId,
        isRead: Boolean = false,
    ): LocalMessage {
        val localFolder = mock<LocalFolder> {
            on { this.folderId } doReturn folderId
        }
        return mock {
            on { folder } doReturn localFolder
            on { this.subject } doReturn subject
            on { from } doReturn arrayOf(Address("sender@domain.example"))
            on { getRecipients(RecipientType.TO) } doReturn emptyArray()
            on { getRecipients(RecipientType.CC) } doReturn emptyArray()
            on { isSet(Flag.SEEN) } doReturn isRead
            on { makeMessageReference() } doReturn MessageReference(accountId, folderId, "uid")
        }
    }
}

private class FakeMessageFilterRepository : MessageFilterRepository {
    val filters = mutableListOf<MessageFilter>()

    override fun getFilters(accountId: AccountId): List<MessageFilter> = filters

    override fun saveFilters(accountId: AccountId, filters: List<MessageFilter>) = error("not implemented")

    override fun removeFilters(accountId: AccountId) = error("not implemented")
}
