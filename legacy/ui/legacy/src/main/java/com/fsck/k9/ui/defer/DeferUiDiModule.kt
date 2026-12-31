package com.fsck.k9.ui.defer

import com.fsck.k9.activity.UndoSendSnackbar
import org.koin.dsl.module

internal val deferUiDiModule = module {
    single { DeferTimes(clock = get()) }
    single { DeferTimeFormatter(context = get()) }
    factory { UndoSendSnackbar(delayedSendManager = get()) }
}
