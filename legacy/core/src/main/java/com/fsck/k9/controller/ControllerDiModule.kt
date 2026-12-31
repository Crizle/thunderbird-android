package com.fsck.k9.controller

import android.content.Context
import app.k9mail.legacy.mailstore.MessageStoreManager
import app.k9mail.legacy.mailstore.domain.GetFolderIdsForTypeUseCase
import app.k9mail.legacy.mailstore.domain.SetPushForFolderUseCase
import app.k9mail.legacy.message.controller.MessageCountsProvider
import app.k9mail.legacy.message.controller.MessagingControllerRegistry
import com.fsck.k9.backend.BackendManager
import com.fsck.k9.controller.deferred.DefaultOutbox
import com.fsck.k9.controller.deferred.DelayedSendManager
import com.fsck.k9.controller.deferred.Outbox
import com.fsck.k9.controller.deferred.SharedPreferencesUndoSendSettings
import com.fsck.k9.controller.deferred.UndoSendSettings
import com.fsck.k9.controller.snooze.DefaultSnoozedMessageOperations
import com.fsck.k9.controller.snooze.SharedPreferencesSnoozeRepository
import com.fsck.k9.controller.snooze.SnoozeManager
import com.fsck.k9.controller.snooze.SnoozeRepository
import com.fsck.k9.controller.snooze.SnoozedMessageOperations
import com.fsck.k9.mailstore.LocalStoreProvider
import com.fsck.k9.mailstore.SaveMessageDataCreator
import com.fsck.k9.notification.NotificationController
import com.fsck.k9.notification.NotificationStrategy
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.core.featureflag.FeatureFlagProvider
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.feature.account.AccountCapabilities
import net.thunderbird.feature.mail.folder.api.OutboxFolderManager
import net.thunderbird.feature.mail.message.filter.MessageFilterRepository
import net.thunderbird.feature.mail.message.list.LocalDeleteOperationDecider
import net.thunderbird.feature.mail.message.list.LocalMessageUidPrefixProvider
import net.thunderbird.feature.notification.api.NotificationManager
import net.thunderbird.feature.mail.message.filter.MessageFilterRunner
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.binds
import org.koin.dsl.module

internal val controllerDiModule = module {
    single {
        MessagingController(
            get<Context>(),
            get<NotificationController>(),
            get<NotificationStrategy>(),
            get<LocalStoreProvider>(),
            get<BackendManager>(),
            get<MessageStoreManager>(),
            get<SaveMessageDataCreator>(),
            get<LocalDeleteOperationDecider>(),
            get<LocalMessageUidPrefixProvider>(),
            get(named("controllerExtensions")),
            get<FeatureFlagProvider>(),
            get<Logger>(named("syncDebug")),
            get<Logger>(),
            get<NotificationManager>(),
            get<OutboxFolderManager>(),
            get<LegacyAccountManager>(),
            get<MessageFilterRepository>(),
        )
    } binds arrayOf(MessagingControllerRegistry::class)

    single {
        MessagingControllerWrapper(
            messagingController = get(),
        )
    } bind FolderSynchronizer::class

    single {
        UnifiedFolderSynchronizer(
            accountManager = get(),
            outboxFolderManager = get(),
            folderSynchronizer = get(),
        )
    }

    single<Outbox> {
        DefaultOutbox(
            messagingController = get(),
            messageStoreManager = get(),
            saveMessageDataCreator = get(),
            accountManager = get(),
            coroutineScope = get(named("AppCoroutineScope")),
            logger = get(),
        )
    }

    single<UndoSendSettings> { SharedPreferencesUndoSendSettings(context = get()) }

    single {
        DelayedSendManager(
            outbox = get(),
            deferredWorkScheduler = get(),
            undoSendSettings = get(),
            accountManager = get(),
            generalSettingsManager = get(),
            clock = get(),
            coroutineScope = get(named("AppCoroutineScope")),
        )
    }

    single<SnoozeRepository> { SharedPreferencesSnoozeRepository(context = get()) }

    single<SnoozedMessageOperations> {
        DefaultSnoozedMessageOperations(
            messagingController = get(),
            notificationController = get(),
            logger = get(),
        )
    }

    single {
        SnoozeManager(
            repository = get(),
            snoozedMessageOperations = get(),
            deferredWorkScheduler = get(),
            clock = get(),
        )
    }

    single<MessageFilterRunner> { DefaultMessageFilterRunner(messagingController = get(), logger = get()) }

    single<AccountCapabilities> {
        RealAccountCapabilities(
            messagingController = get(),
            accountManager = get(),
        )
    }

    single<MessagingControllerRegistry> { get<MessagingController>() }

    single<MessageCountsProvider> {
        DefaultMessageCountsProvider(
            accountManager = get(),
            messageStoreManager = get(),
            messagingControllerRegistry = get(),
            outboxFolderManager = get(),
            logger = get(),
        )
    }

    single<GetFolderIdsForTypeUseCase> {
        GetFolderIdsForTypeUseCase(
            messageStoreManager = get(),
        )
    }

    single<SetPushForFolderUseCase> {
        SetPushForFolderUseCase(
            messageStoreManager = get(),
        )
    }
}
