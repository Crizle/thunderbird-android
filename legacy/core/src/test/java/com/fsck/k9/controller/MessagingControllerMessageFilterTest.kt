package com.fsck.k9.controller

import app.k9mail.legacy.mailstore.MessageStoreManager
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.fsck.k9.K9RobolectricTest
import com.fsck.k9.backend.BackendManager
import com.fsck.k9.backend.api.FolderInfo
import com.fsck.k9.backend.api.updateFolders
import com.fsck.k9.mail.Address
import com.fsck.k9.mail.FolderType
import com.fsck.k9.mail.MessageDownloadState
import com.fsck.k9.mail.internet.MimeMessage
import com.fsck.k9.mail.internet.MimeMessageHelper
import com.fsck.k9.mail.internet.TextBody
import com.fsck.k9.mailstore.K9BackendFolder
import com.fsck.k9.mailstore.K9BackendStorage
import com.fsck.k9.mailstore.LocalFolder
import com.fsck.k9.mailstore.LocalMessage
import com.fsck.k9.mailstore.LocalStoreProvider
import com.fsck.k9.mailstore.SaveMessageDataCreator
import com.fsck.k9.mailstore.createFolderSettingsProvider
import com.fsck.k9.notification.NotificationController
import com.fsck.k9.notification.NotificationStrategy
import kotlinx.coroutines.runBlocking
import net.thunderbird.backend.api.BackendFactory
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.core.android.account.fake.FakeLegacyAccountManager
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.core.featureflag.FeatureFlagResult
import net.thunderbird.feature.account.AccountId
import com.fsck.k9.FakeLegacyAccount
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
import org.junit.Before
import org.junit.Test
import org.koin.core.component.inject
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import org.robolectric.RuntimeEnvironment

private const val FOLDER_SERVER_ID = "INBOX"
private const val MESSAGE_SERVER_ID = "42"

/**
 * Synchronizes a message into a real database.
 */
class MessagingControllerMessageFilterTest : K9RobolectricTest() {
    private val localStoreProvider: LocalStoreProvider by inject()
    private val messageStoreManager: MessageStoreManager by inject()
    private val saveMessageDataCreator: SaveMessageDataCreator by inject()
    private val notificationController: NotificationController by inject()

    private val account = FakeLegacyAccount.ACCOUNT
    private val messageStore by lazy { messageStoreManager.getMessageStore(account.id) }
    private val inboxFolderId by lazy { checkNotNull(messageStore.getFolderId(FOLDER_SERVER_ID)) }
    private val notificationStrategy = RecordingNotificationStrategy()
    private val filterRepository = SingleMessageFilterRepository()
    private var isOldMessage = false

    private lateinit var testSubject: MessagingController

    @Before
    fun setUp() {
        loadKoinModules(module { single<LegacyAccountManager> { FakeLegacyAccountManager(listOf(account)) } })
        createInbox()

        val accountManager = FakeLegacyAccountManager(listOf(account.copy(inboxFolderId = inboxFolderId)))
        testSubject = createMessagingController(accountManager)
    }

    @After
    fun tearDown() {
        testSubject.stop()
    }

    @Test
    fun `new message should be filtered and still notify when it stays in the inbox`() {
        messageStore.setLastChecked(inboxFolderId, 1L)

        testSubject.synchronizeMailboxBlocking(account.id, FOLDER_SERVER_ID)

        assertThat(loadMessage().isSet(Flag.FLAGGED)).isTrue()
        assertThat(notificationStrategy.messageServerIds).containsExactly(MESSAGE_SERVER_ID)
    }

    @Test
    fun `new message that a filter deletes should not notify`() {
        messageStore.setLastChecked(inboxFolderId, 1L)
        filterRepository.actions = FilterActions(destination = FilterDestination.Trash)

        testSubject.synchronizeMailboxBlocking(account.id, FOLDER_SERVER_ID)

        assertThat(notificationStrategy.messageServerIds).isEmpty()
    }

    @Test
    fun `existing mail should not be filtered during the first sync`() {
        testSubject.synchronizeMailboxBlocking(account.id, FOLDER_SERVER_ID)

        assertThat(loadMessage().isSet(Flag.FLAGGED)).isFalse()
    }

    @Test
    fun `old message should not be filtered`() {
        messageStore.setLastChecked(inboxFolderId, 1L)
        isOldMessage = true

        testSubject.synchronizeMailboxBlocking(account.id, FOLDER_SERVER_ID)

        assertThat(loadMessage().isSet(Flag.FLAGGED)).isFalse()
        assertThat(notificationStrategy.messageServerIds).containsExactly(MESSAGE_SERVER_ID)
    }

    private fun createInbox() {
        val backendStorage = K9BackendStorage(
            messageStore,
            createFolderSettingsProvider(),
            saveMessageDataCreator,
            emptyList(),
        )
        backendStorage.updateFolders {
            createFolders(listOf(FolderInfo(FOLDER_SERVER_ID, FOLDER_SERVER_ID, FolderType.INBOX)))
        }
    }

    private fun createMessagingController(accountManager: LegacyAccountManager): MessagingController {
        val backend = FakeBackend(
            onSync = { folderServerId, listener ->
                saveMessage(folderServerId)
                listener.syncNewMessage(folderServerId, MESSAGE_SERVER_ID, isOldMessage)
            },
        )
        val backendFactory = object : BackendFactory {
            override fun createBackend(accountId: AccountId) = backend
        }

        return MessagingController(
            RuntimeEnvironment.getApplication(),
            notificationController,
            notificationStrategy,
            localStoreProvider,
            BackendManager(mapOf(account.incomingServerSettings.type to backendFactory), accountManager),
            messageStoreManager,
            saveMessageDataCreator,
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
            filterRepository,
        )
    }

    private fun saveMessage(folderServerId: String) {
        val message = MimeMessage().apply {
            subject = "Subject"
            setFrom(Address("sender@domain.example"))
            MimeMessageHelper.setBody(this, TextBody("Text"))
            uid = MESSAGE_SERVER_ID
        }
        val backendFolder = K9BackendFolder(messageStore, saveMessageDataCreator, folderServerId)
        runBlocking { backendFolder.saveMessage(message, MessageDownloadState.FULL) }
    }

    private fun loadMessage(): LocalMessage {
        val folder = localStoreProvider.getInstance(account.id).getFolder(inboxFolderId)
        folder.open()
        return checkNotNull(folder.getMessage(MESSAGE_SERVER_ID))
    }
}

private class RecordingNotificationStrategy : NotificationStrategy {
    val messageServerIds = mutableListOf<String>()

    override fun shouldNotifyForMessage(
        accountId: AccountId,
        localFolder: LocalFolder,
        message: LocalMessage,
        isOldMessage: Boolean,
    ): Boolean {
        messageServerIds += message.uid
        return false
    }
}

private class SingleMessageFilterRepository : MessageFilterRepository {
    var actions = FilterActions(addStar = true)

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
}
