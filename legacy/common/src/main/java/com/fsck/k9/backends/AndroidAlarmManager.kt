package com.fsck.k9.backends

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import androidx.core.app.AlarmManagerCompat
import androidx.core.app.PendingIntentCompat
import androidx.core.content.ContextCompat
import com.fsck.k9.backend.imap.SystemAlarmManager
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.thunderbird.components.core.logging.Logger

private const val TAG = "AndroidAlarmManager"

private const val ALARM_ACTION = "com.fsck.k9.backends.ALARM"
private const val REQUEST_CODE = 1

/**
 * Android may deliver an inexact alarm late by up to 75% of the time between setting it and its trigger time. So using
 * 1 / 1.75 = 4 / 7 of the requested delay makes sure the alarm goes off no later than requested.
 *
 * See `maxTriggerTime()` in Android's `AlarmManagerService`.
 */
private const val INEXACT_DELAY_NUMERATOR = 4
private const val INEXACT_DELAY_DENOMINATOR = 7

private typealias Callback = () -> Unit

class AndroidAlarmManager(
    private val context: Context,
    private val alarmManager: AlarmManager,
    private val logger: Logger,
    backgroundDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SystemAlarmManager {
    private val coroutineScope = CoroutineScope(backgroundDispatcher)

    private val pendingIntent: PendingIntent = run {
        val intent = Intent(ALARM_ACTION).apply {
            setPackage(context.packageName)
        }

        PendingIntentCompat.getBroadcast(context, REQUEST_CODE, intent, 0, false)!!
    }

    private val callback = AtomicReference<Callback?>(null)

    init {
        val intentFilter = IntentFilter(ALARM_ACTION)
        ContextCompat.registerReceiver(
            context,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    val callback = callback.getAndSet(null)
                    if (callback == null) {
                        logger.warn(tag = TAG) { "Alarm triggered but 'callback' was null" }
                    } else {
                        coroutineScope.launch {
                            callback.invoke()
                        }
                    }
                }
            },
            intentFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    /**
     * Set an alarm that goes off at [triggerTime], or earlier if the app isn't allowed to schedule exact alarms.
     *
     * Starting with Android 14 the permission to schedule exact alarms is denied by default. Callers use these alarms
     * to refresh connections before the server closes them. For that being early is fine, but being late is not.
     */
    override fun setAlarm(triggerTime: Long, callback: Callback) {
        this.callback.set(callback)

        if (AlarmManagerCompat.canScheduleExactAlarms(alarmManager)) {
            AlarmManagerCompat.setExactAndAllowWhileIdle(
                alarmManager,
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerTime,
                pendingIntent,
            )
        } else {
            AlarmManagerCompat.setAndAllowWhileIdle(
                alarmManager,
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                getInexactTriggerTime(triggerTime),
                pendingIntent,
            )
        }
    }

    private fun getInexactTriggerTime(triggerTime: Long): Long {
        val now = now()
        return now + (triggerTime - now) * INEXACT_DELAY_NUMERATOR / INEXACT_DELAY_DENOMINATOR
    }

    override fun cancelAlarm() {
        callback.set(null)
        alarmManager.cancel(pendingIntent)
    }

    override fun now(): Long = SystemClock.elapsedRealtime()
}
