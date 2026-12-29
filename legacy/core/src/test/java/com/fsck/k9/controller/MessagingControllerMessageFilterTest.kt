package com.fsck.k9.controller

import app.k9mail.legacy.mailstore.FolderDetailsAccessor
import app.k9mail.legacy.mailstore.FolderMapper
import app.k9mail.legacy.mailstore.ListenableMessageStore
import app.k9mail.legacy.mailstore.MessageStoreFactory
import app.k9mail.legacy.mailstore.MessageStoreManager
import app.k9mail.legacy.message.controller.MessageReference
import com.fsck.k9.FakeLegacyAccount
import com.fsck.k9.K9RobolectricTest
import com.fsck.k9.backend.BackendManager
import com.fsck.k9.backend.api.Backend
import com.fsck.k9.backend.api.SyncListener
import com.fsck.k9.mail.Address
import com.fsck.k9.mailstore.LocalFolder
import com.fsck.k9.mailstore.LocalMessage
import com.fsck.k9.mailstore.LocalStore
import com.fsck.k9.mailstore.LocalStoreProvider
import com.fsck.k9.notification.NotificationController
import com.fsck.k9.notification.NotificationStrategy
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.android.account.fake.FakeLegacyAccountManager
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.core.featureflag.FeatureFlagResult
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.mail.message.filter.FilterActions
import net.thunderbird.feature.mail.message.filter.FilterCondition
import net.thunderbird.feature.mail.message.filter.FilterDestination
import net.thunderbird.feature.mail.message.filter.MessageFilter
import net.thunderbird.feature.mail.message.filter.MessageFilterRepository
import net.thunderbird.feature.notification.testing.fake.FakeNotificationManager
import net.thunderbird.legacy.core.StubLocalDeleteOperationDecider
import net.thunderbird.legacy.core.mailstore.folder.FakeLocalMessageUidPrefixProvider
import net.thunderbird.legacy.core.mailstore.folder.FakeOutboxFolderManager
import org.junit.After
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.robolectric.RuntimeEnvironment

class MessagingControllerMessageFilterTest : K9RobolectricTest() {
    private val inboxFolderId = FolderIdFactory.create()
    private val account = FakeLegacyAccount.ACCOUNT.copy(inboxFolderId = inboxFolderId)
    private val accountManager = FakeLegacyAccountManager(listOf(account))

    private var lastChecked: Long? = null
    private var isOldMessage = false
    private var actions = FilterActions(addStar = true)

    private val localFolder = mock<LocalFolder> {
        on { folderId } doReturn inboxFolderId
        on { serverId } doReturn FOLDER_SERVER_ID
        on { getMessage(MESSAGE_SERVER_ID) } doAnswer { message }
    }
    private val message: LocalMessage = mock<LocalMessage> {
        on { folder } doReturn localFolder
        on { uid } doReturn MESSAGE_SERVER_ID
        on { subject } doReturn "Subject"
        on { from } doReturn arrayOf(Address("sender@domain.example"))
        on { makeMessageReference() } doReturn MessageReference(account.id, inboxFolderId, MESSAGE_SERVER_ID)
    }
    private val localStore = mock<LocalStore> {
        on { getFolder(inboxFolderId) } doReturn localFolder
        on { getFolder(FOLDER_SERVER_ID) } doReturn localFolder
    }
    private val localStoreProvider = mock<LocalStoreProvider> {
        on { getInstance(account.id) } doReturn localStore
    }
    private val folderDetails = mock<FolderDetailsAccessor> {
        on { lastChecked } doAnswer { this@MessagingControllerMessageFilterTest.lastChecked }
    }
    private val messageStore = mock<ListenableMessageStore> {
        on { getFolderId(FOLDER_SERVER_ID) } doReturn inboxFolderId
        on { getFolder(eq(inboxFolderId), any<FolderMapper<Any?>>()) } doAnswer {
            it.getArgument<FolderMapper<Any?>>(1).map(folderDetails)
        }
    }
    private val backend = mock<Backend> {
        on { sync(any(), any(), any()) } doAnswer {
            it.getArgument<SyncListener>(2).syncNewMessage(FOLDER_SERVER_ID, MESSAGE_SERVER_ID, isOldMessage)
        }
    }
    private val backendManager = mock<BackendManager> {
        on { getBackend(account.id) } doReturn backend
    }
    private val notificationController = mock<NotificationController>()
    private val notificationStrategy = mock<NotificationStrategy> {
        on { shouldNotifyForMessage(any(), any(), any(), any()) } doReturn true
    }

    private val testSubject = MessagingController(
        RuntimeEnvironment.getApplication(),
        notificationController,
        notificationStrategy,
        localStoreProvider,
        backendManager,
        MessageStoreManager(
            object : MessageStoreFactory {
                override fun create(accountId: AccountId): ListenableMessageStore = messageStore
            },
        ),
        mock(),
        StubLocalDeleteOperationDecider(),
        FakeLocalMessageUidPrefixProvider(),
        emptyList(),
        { FeatureFlagResult.Disabled },
        TestLogger(),
        TestLogger(),
        FakeNotificationManager(
            emitOnSend = { error("Unexpected notification") },
            emitOnDismissNotification = { error("Unexpected notification dismissal") },
            emitOnDismissId = { error("Unexpected notification dismissal") },
        ),
        FakeOutboxFolderManager(FolderIdFactory.create()),
        accountManager,
        object : MessageFilterRepository {
            override fun getFilters(accountId: AccountId) = listOf(
                MessageFilter(
                    id = "id",
                    name = "name",
                    conditions = listOf(FilterCondition(value = "sender@domain.example")),
                    actions = actions,
                ),
            )

            override fun saveFilters(accountId: AccountId, filters: List<MessageFilter>) = error("not implemented")

            override fun removeFilters(accountId: AccountId) = error("not implemented")
        },
    )

    @After
    fun tearDown() {
        testSubject.stop()
    }

    @Test
    fun `new message should be filtered and still notify when it stays in the inbox`() {
        lastChecked = 1L

        testSubject.synchronizeMailboxBlocking(account.id, FOLDER_SERVER_ID)

        verify(localFolder).setFlags(listOf(message), setOf(Flag.FLAGGED), true)
        verify(notificationController).addNewMailNotification(eq(account.id), eq(message), any())
    }

    @Test
    fun `new message that a filter deletes should not notify`() {
        lastChecked = 1L
        actions = FilterActions(destination = FilterDestination.Trash)

        testSubject.synchronizeMailboxBlocking(account.id, FOLDER_SERVER_ID)

        verify(notificationController, never()).addNewMailNotification(any(), any(), any())
    }

    @Test
    fun `existing mail should not be filtered during the first sync`() {
        lastChecked = null

        testSubject.synchronizeMailboxBlocking(account.id, FOLDER_SERVER_ID)

        verify(localFolder).getMessage(MESSAGE_SERVER_ID)
        verify(localFolder, never()).setFlags(anyOrNull(), anyOrNull(), any())
    }

    @Test
    fun `old message should not be filtered`() {
        lastChecked = 1L
        isOldMessage = true

        testSubject.synchronizeMailboxBlocking(account.id, FOLDER_SERVER_ID)

        verify(localFolder).getMessage(MESSAGE_SERVER_ID)
        verify(localFolder, never()).setFlags(anyOrNull(), anyOrNull(), any())
    }

    private companion object {
        const val FOLDER_SERVER_ID = "INBOX"
        const val MESSAGE_SERVER_ID = "42"
    }
}
