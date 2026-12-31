package com.fsck.k9.job

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.AlarmManagerCompat
import androidx.core.app.PendingIntentCompat
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import kotlin.time.Clock

/**
 * Uses two mechanisms because each covers a weakness of the other:
 * - WorkManager survives a restart of the device and waits for a network connection, but it doesn't run while the
 *   device is in Doze mode.
 * - An alarm also goes off in Doze mode, but it's gone after a restart.
 */
internal class AndroidDeferredWorkScheduler(
    private val context: Context,
    private val workManager: WorkManager,
    private val alarmManager: AlarmManager,
    private val clock: Clock,
) : DeferredWorkScheduler {

    override fun schedule(work: DeferredWork, time: Long) {
        val delay = (time - clock.now().toEpochMilliseconds()).coerceAtLeast(0)
        enqueue(work, delay, uniqueName = "${work.name}:$time")

        if (delay >= MIN_ALARM_DELAY_MILLIS) {
            AlarmManagerCompat.setAndAllowWhileIdle(
                alarmManager,
                AlarmManager.RTC_WAKEUP,
                time,
                createPendingIntent(work, time),
            )
        }
    }

    fun runNow(work: DeferredWork) {
        enqueue(work, delay = 0, uniqueName = "${work.name}:now")
    }

    private fun enqueue(work: DeferredWork, delay: Long, uniqueName: String) {
        val networkType = if (work.requiresNetwork) NetworkType.CONNECTED else NetworkType.NOT_REQUIRED
        val request = OneTimeWorkRequestBuilder<DeferredMailWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(networkType).build())
            .setInputData(workDataOf(DeferredMailWorker.KEY_WORK to work.name))
            .build()

        workManager.enqueueUniqueWork(uniqueName, ExistingWorkPolicy.REPLACE, request)
    }

    private fun createPendingIntent(work: DeferredWork, time: Long): PendingIntent {
        val intent = Intent(context, DeferredWorkReceiver::class.java).apply {
            // Alarms with the same action replace each other
            action = "${work.name}:$time"
            putExtra(DeferredWorkReceiver.EXTRA_WORK, work.name)
        }

        return PendingIntentCompat.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT, false)!!
    }

    private companion object {
        const val MIN_ALARM_DELAY_MILLIS = 60_000L
    }
}
