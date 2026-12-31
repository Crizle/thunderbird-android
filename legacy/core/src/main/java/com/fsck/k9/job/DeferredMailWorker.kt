package com.fsck.k9.job

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.fsck.k9.controller.deferred.DelayedSendManager
import com.fsck.k9.controller.snooze.SnoozeManager

// IMPORTANT: Update K9WorkerFactory when moving this class and the FQCN no longer starts with "com.fsck.k9".
class DeferredMailWorker(
    private val delayedSendManager: DelayedSendManager,
    private val snoozeManager: SnoozeManager,
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        when (inputData.getString(KEY_WORK)) {
            DeferredWork.SEND_MESSAGES.name -> delayedSendManager.sendDueMessages()
            DeferredWork.RETURN_SNOOZED_MESSAGES.name -> snoozeManager.returnDueMessages()
        }

        return Result.success()
    }

    companion object {
        const val KEY_WORK = "work"
    }
}
