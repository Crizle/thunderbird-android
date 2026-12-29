package com.fsck.k9.controller.push

import android.content.Context
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import com.fsck.k9.FakeLegacyAccount
import com.fsck.k9.backend.BackendManager
import com.fsck.k9.backend.api.Backend
import com.fsck.k9.backend.api.BackendPusher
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
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.core.android.account.fake.FakeLegacyAccountManager
import net.thunderbird.core.android.network.ConnectivityChangeListener
import net.thunderbird.core.android.network.ConnectivityManager
import net.thunderbird.core.android.testing.RobolectricTest
import net.thunderbird.core.preference.GeneralSettings
import net.thunderbird.core.preference.GeneralSettingsManager
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.api.data.FolderError
import net.thunderbird.feature.mail.folder.api.data.repository.PushFolderTrackingRepository
import org.junit.After
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

@Config(sdk = [34])
class PushControllerTest : RobolectricTest() {
    private val application = RuntimeEnvironment.getApplication()
    private val context: Context = application
    private val logger = TestLogger()
    private val account = FakeLegacyAccount.ACCOUNT
    private val accountManager = FakeLegacyAccountManager(listOf(account))
    private val generalSettingsManager = FakeGeneralSettingsManager()
    private val connectivityManager = FakeConnectivityManager()
    private val pushFolderTrackingRepository = FakePushFolderTrackingRepository()
    private val backendPusher = RecordingBackendPusher()
    private val backend = mock<Backend> {
        on { isPushCapable } doReturn true
        on { createPusher(any()) } doReturn backendPusher
    }
    private val backendManager = mock<BackendManager> {
        on { getBackend(account.id) } doReturn backend
    }
    private val pushNotificationManager = PushNotificationManager(
        context = context,
        resourceProvider = mock(),
        iconResourceProvider = mock(),
        notificationChannelManager = mock(),
        notificationManager = mock(),
        logger = logger,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val dispatcher = UnconfinedTestDispatcher()
    private val coroutineScope = CoroutineScope(dispatcher)

    @After
    fun tearDown() {
        coroutineScope.cancel()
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
            messagingController = mock(),
            pushFolderTrackingRepository = pushFolderTrackingRepository,
            pushFoldersQueryRepository = mock {
                on { observeAllByAccountId(account.id) } doReturn flowOf(Outcome.success(emptyList()))
            },
            logger = logger,
        ),
        pushFolderTrackingRepository = pushFolderTrackingRepository,
        logger = logger,
        coroutineScope = coroutineScope,
        coroutineDispatcher = dispatcher,
    )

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
