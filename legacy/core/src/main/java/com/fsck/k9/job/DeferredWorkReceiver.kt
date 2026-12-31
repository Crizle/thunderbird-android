package com.fsck.k9.job

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Receives the alarms of [AndroidDeferredWorkScheduler].
 */
class DeferredWorkReceiver : BroadcastReceiver(), KoinComponent {
    private val scheduler: AndroidDeferredWorkScheduler by inject()

    override fun onReceive(context: Context, intent: Intent) {
        val workName = intent.getStringExtra(EXTRA_WORK)
        val work = DeferredWork.entries.firstOrNull { it.name == workName } ?: return
        scheduler.runNow(work)
    }

    companion object {
        const val EXTRA_WORK = "work"
    }
}
