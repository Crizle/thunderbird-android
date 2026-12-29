package com.fsck.k9.controller.push

import android.content.Context
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import com.fsck.k9.FakeLegacyAccount
import com.fsck.k9.K9RobolectricTest
import com.fsck.k9.backend.BackendManager
import com.fsck.k9.backend.api.Backend
import com.fsck.k9.backend.api.BackendPusher
import com.fsck.k9.backend.api.BackendPusherCallback
import com.fsck.k9.backend.api.SyncConfig
import com.fsck.k9.backend.api.SyncListener
import com.fsck.k9.controller.MessagingController
import com.fsck.k9.mail.BodyFactory
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.Part
import com.fsck.k9.notification.FakePlatformConfigProvider
import com.fsck.k9.notification.PushNotificationManager
import com.fsck.k9.notification.PushNotificationState
import kotlin.test.Test
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import net.thunderbird.legacy.core.StubLocalDeleteOperationDecider
import net.thunderbird.backend.api.BackendFactory
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.core.android.account.fake.FakeLegacyAccountManager
import net.thunderbird.core.android.network.ConnectivityChangeListener
import net.thunderbird.core.android.network.ConnectivityManager
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.core.preference.GeneralSettings
import net.thunderbird.core.preference.GeneralSettingsManager
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.api.FolderPathDelimiter
import net.thunderbird.feature.mail.folder.api.RemoteFolder
import net.thunderbird.feature.mail.folder.api.data.FolderError
import net.thunderbird.feature.mail.folder.api.data.repository.PushFolderTrackingRepository
import net.thunderbird.feature.mail.folder.api.data.repository.PushFoldersQueryRepository
import net.thunderbird.feature.mail.message.list.LocalDeleteOperationDecider
import net.thunderbird.core.featureflag.FeatureFlagProvider
import net.thunderbird.core.featureflag.FeatureFlagResult
import net.thunderbird.feature.notification.api.NotificationManager
import net.thunderbird.feature.notification.testing.fake.FakeNotificationManager
import net.thunderbird.feature.mail.message.filter.MessageFilterRepository
import net.thunderbird.feature.mail.message.filter.MessageFilter
import org.junit.After
import org.junit.Before
import org.koin.core.context.loadKoinModules
import org.koin.core.context.unloadKoinModules
import org.koin.dsl.module
import org.koin.test.inject
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

@Config(sdk = [34])
class PushControllerTest : K9RobolectricTest() {
    private val application = RuntimeEnvironment.getApplication()
    private val context: Context = application
    private val logger = TestLogger()
    private val account = FakeLegacyAccount.ACCOUNT
    private val accountManager = FakeLegacyAccountManager(listOf(account))
    private val generalSettingsManager = FakeGeneralSettingsManager()
    private val connectivityManager = FakeConnectivityManager()
    private val pushFolderTrackingRepository = FakePushFolderTrackingRepository()
    private val backendPusher = RecordingBackendPusher()
    private val backendManager = BackendManager(
        backendFactories = mapOf(account.incomingServerSettings.type to FakeBackendFactory(FakeBackend(backendPusher))),
        accountManager = accountManager,
    ).also { backendManager ->
        // Create the backend now, so that PushController isn't notified about a changed backend during the test.
        backendManager.getBackend(account.id)
    }
    private val messagingControllerDependencies = module {
        single<LocalDeleteOperationDecider> { StubLocalDeleteOperationDecider() }
        single<FeatureFlagProvider> { FeatureFlagProvider { FeatureFlagResult.Disabled } }
        single<NotificationManager> {
            FakeNotificationManager(
                emitOnSend = { error("Unexpected notification") },
                emitOnDismissNotification = { error("Unexpected notification dismissal") },
                emitOnDismissId = { error("Unexpected notification dismissal") },
            )
        }
        single<MessageFilterRepository> { FakeMessageFilterRepository() }
    }
    private val messagingController: MessagingController by inject()
    private val pushNotificationManager: PushNotificationManager by inject()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val dispatcher = UnconfinedTestDispatcher()
    private val coroutineScope = CoroutineScope(dispatcher)

    @Before
    fun setUp() {
        loadKoinModules(messagingControllerDependencies)
    }

    @After
    fun tearDown() {
        coroutineScope.cancel()
        messagingController.stop()
        unloadKoinModules(messagingControllerDependencies)
        ShadowAlarmManager.reset()
    }

    @Test
    fun `push should run when the app is not allowed to schedule exact alarms`() {
        // Arrange
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val testSubject = createPushController()

        // Act
        testSubject.init()

        // Assert
        assertThat(backendPusher.startCount).isEqualTo(1)
        assertThat(pushNotificationManager.notificationState).isEqualTo(PushNotificationState.LISTENING)
        assertThat(shadowOf(application).nextStartedService).isNotNull()
    }

    @Test
    fun `push should wait when there is no network`() {
        // Arrange
        connectivityManager.isAvailable = false
        val testSubject = createPushController()

        // Act
        testSubject.init()

        // Assert
        assertThat(backendPusher.startCount).isEqualTo(0)
        assertThat(pushNotificationManager.notificationState).isEqualTo(PushNotificationState.WAIT_NETWORK)
    }

    @Test
    fun `push should not run when no folder uses push`() {
        // Arrange
        pushFolderTrackingRepository.enabled = false
        val testSubject = createPushController()

        // Act
        testSubject.init()

        // Assert
        assertThat(backendPusher.startCount).isEqualTo(0)
        assertThat(shadowOf(application).nextStartedService).isNull()
    }

    private fun createPushController() = PushController(
        accountManager = accountManager,
        generalSettingsManager = generalSettingsManager,
        backendManager = backendManager,
        pushServiceManager = PushServiceManager(context, logger),
        bootCompleteManager = BootCompleteManager(context, logger),
        autoSyncManager = AutoSyncManager(context, generalSettingsManager, logger),
        pushNotificationManager = pushNotificationManager,
        connectivityManager = connectivityManager,
        accountPushControllerFactory = AccountPushControllerFactory(
            backendManager = backendManager,
            messagingController = messagingController,
            pushFolderTrackingRepository = pushFolderTrackingRepository,
            pushFoldersQueryRepository = FakePushFoldersQueryRepository(),
            logger = logger,
        ),
        pushFolderTrackingRepository = pushFolderTrackingRepository,
        logger = logger,
        coroutineScope = coroutineScope,
        coroutineDispatcher = dispatcher,
    )

    private class FakeBackendFactory(private val backend: Backend) : BackendFactory {
        override fun createBackend(accountId: AccountId) = backend
    }

    @Suppress("TooManyFunctions")
    private class FakeBackend(private val pusher: BackendPusher) : Backend {
        override val supportsFlags: Boolean = false
        override val supportsExpunge: Boolean = false
        override val supportsMove: Boolean = false
        override val supportsCopy: Boolean = false
        override val supportsUpload: Boolean = false
        override val supportsTrashFolder: Boolean = false
        override val supportsSearchByDate: Boolean = false
        override val supportsFolderSubscriptions: Boolean = false
        override val isPushCapable: Boolean = true

        override fun createPusher(callback: BackendPusherCallback): BackendPusher = pusher

        override fun refreshFolderList(): FolderPathDelimiter? = unsupported()

        override fun sync(folderServerId: String, syncConfig: SyncConfig, listener: SyncListener): Unit = unsupported()

        override fun downloadMessage(
            syncConfig: SyncConfig,
            folderServerId: String,
            messageServerId: String,
        ): Unit = unsupported()

        override fun downloadMessageStructure(folderServerId: String, messageServerId: String): Unit = unsupported()

        override suspend fun downloadCompleteMessage(
            folderServerId: String,
            messageServerId: String,
        ): Unit = unsupported()

        override fun setFlag(
            folderServerId: String,
            messageServerIds: List<String>,
            flag: Flag,
            newState: Boolean,
        ): Unit = unsupported()

        override fun markAllAsRead(folderServerId: String): Unit = unsupported()

        override fun expunge(folderServerId: String): Unit = unsupported()

        override fun deleteMessages(folderServerId: String, messageServerIds: List<String>): Unit = unsupported()

        override fun deleteAllMessages(folderServerId: String): Unit = unsupported()

        override fun moveMessages(
            sourceFolderServerId: String,
            targetFolderServerId: String,
            messageServerIds: List<String>,
        ): Map<String, String>? = unsupported()

        override fun moveMessagesAndMarkAsRead(
            sourceFolderServerId: String,
            targetFolderServerId: String,
            messageServerIds: List<String>,
        ): Map<String, String>? = unsupported()

        override fun copyMessages(
            sourceFolderServerId: String,
            targetFolderServerId: String,
            messageServerIds: List<String>,
        ): Map<String, String>? = unsupported()

        override fun search(
            folderServerId: String,
            query: String?,
            requiredFlags: Set<Flag>?,
            forbiddenFlags: Set<Flag>?,
            performFullTextSearch: Boolean,
        ): List<String> = unsupported()

        override fun fetchPart(
            folderServerId: String,
            messageServerId: String,
            part: Part,
            bodyFactory: BodyFactory,
        ): Unit = unsupported()

        override fun findByMessageId(folderServerId: String, messageId: String): String? = unsupported()

        override fun uploadMessage(folderServerId: String, message: Message): String? = unsupported()

        override fun sendMessage(message: Message): Unit = unsupported()

        private fun unsupported(): Nothing = throw UnsupportedOperationException()
    }

    private class FakeMessageFilterRepository : MessageFilterRepository {
        override fun getFilters(accountId: AccountId): List<MessageFilter> = error("Not implemented")

        override fun saveFilters(accountId: AccountId, filters: List<MessageFilter>): Unit = error("Not implemented")

        override fun removeFilters(accountId: AccountId): Unit = error("Not implemented")
    }

    private class FakePushFoldersQueryRepository : PushFoldersQueryRepository {
        override fun observeAllByAccountId(
            accountId: AccountId,
        ): Flow<Outcome<List<RemoteFolder>, FolderError>> = flowOf(Outcome.success(emptyList()))

        override suspend fun getAllByAccountId(accountId: AccountId): Outcome<List<RemoteFolder>, FolderError> =
            Outcome.success(emptyList())
    }

    private class RecordingBackendPusher : BackendPusher {
        var startCount = 0

        override fun start() {
            startCount++
        }

        override fun updateFolders(folderServerIds: Collection<String>) = Unit
        override fun stop() = Unit
        override fun reconnect() = Unit
    }

    private class FakeConnectivityManager : ConnectivityManager {
        var isAvailable = true

        override fun start() = Unit
        override fun stop() = Unit
        override fun isNetworkAvailable() = isAvailable
        override fun addListener(listener: ConnectivityChangeListener) = Unit
        override fun removeListener(listener: ConnectivityChangeListener) = Unit
    }

    private class FakePushFolderTrackingRepository : PushFolderTrackingRepository {
        var enabled = true

        override fun observeEnabled(accountId: AccountId): Flow<Outcome<Boolean, FolderError>> =
            flowOf(Outcome.success(enabled))

        override suspend fun isEnabled(accountId: AccountId): Outcome<Boolean, FolderError> = Outcome.success(enabled)

        override suspend fun disable(accountId: AccountId): Outcome<Unit, FolderError> {
            enabled = false
            return Outcome.success(Unit)
        }
    }

    private class FakeGeneralSettingsManager : GeneralSettingsManager {
        private val settings = MutableStateFlow(GeneralSettings(platformConfigProvider = FakePlatformConfigProvider()))

        @Deprecated("Use PreferenceManager<GeneralSettings>.getConfig() instead")
        override fun getSettings() = settings.value

        @Deprecated("Use PreferenceManager<GeneralSettings>.getConfigFlow() instead")
        override fun getSettingsFlow() = settings

        override fun save(config: GeneralSettings) {
            settings.value = config
        }

        override fun getConfig() = settings.value

        override fun getConfigFlow() = settings
    }
}
