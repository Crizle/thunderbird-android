package net.thunderbird.feature.mail.message.filter.internal

import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.message.filter.MessageFilterLauncher
import net.thunderbird.feature.mail.message.filter.MessageFilterRepository
import net.thunderbird.feature.mail.message.filter.internal.data.SharedPreferencesMessageFilterRepository
import net.thunderbird.feature.mail.message.filter.internal.ui.MessageFiltersActivity
import net.thunderbird.feature.mail.message.filter.internal.ui.MessageFiltersViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val messageFilterDiModule = module {
    single<MessageFilterRepository> {
        SharedPreferencesMessageFilterRepository(context = androidContext(), logger = get())
    }

    single<MessageFilterLauncher> { MessageFilterLauncher(MessageFiltersActivity::launch) }

    viewModel { (accountId: AccountId) ->
        MessageFiltersViewModel(
            accountId = accountId,
            repository = get(),
            filterRunner = get(),
            folderRepository = get(),
            folderNameFormatter = get(),
        )
    }
}
