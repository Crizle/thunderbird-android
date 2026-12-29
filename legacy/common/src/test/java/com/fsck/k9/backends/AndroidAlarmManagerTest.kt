package com.fsck.k9.backends

import android.app.AlarmManager
import android.content.Context
import androidx.core.content.getSystemService
import assertk.assertThat
import assertk.assertions.isBetween
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import kotlin.test.Test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.android.testing.RobolectricTest
import org.junit.After
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

private const val TIMEOUT = 24 * 60 * 1000L

// Hidden constants in android.app.AlarmManager
private const val WINDOW_EXACT = 0L
private const val WINDOW_HEURISTIC = -1L

@Config(sdk = [34])
class AndroidAlarmManagerTest : RobolectricTest() {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val systemAlarmManager = requireNotNull(context.getSystemService<AlarmManager>())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val testSubject = AndroidAlarmManager(
        context = context,
        alarmManager = systemAlarmManager,
        logger = TestLogger(),
        backgroundDispatcher = UnconfinedTestDispatcher(),
    )

    @After
    fun tearDown() {
        ShadowAlarmManager.reset()
    }

    @Test
    fun `setAlarm should use an exact alarm at the trigger time when exact alarms are allowed`() {
        // Arrange
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val triggerTime = testSubject.now() + TIMEOUT

        // Act
        testSubject.setAlarm(triggerTime) {}

        // Assert
        val alarm = shadowOf(systemAlarmManager).scheduledAlarms.single()
        assertThat(alarm.triggerAtMs).isEqualTo(triggerTime)
        assertThat(alarm.windowLengthMs).isEqualTo(WINDOW_EXACT)
        assertThat(alarm.isAllowWhileIdle).isTrue()
    }

    @Test
    fun `setAlarm should use an inexact alarm that can't be late when exact alarms are not allowed`() {
        // Arrange
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val now = testSubject.now()
        val triggerTime = now + TIMEOUT

        // Act
        testSubject.setAlarm(triggerTime) {}

        // Assert
        val alarm = shadowOf(systemAlarmManager).scheduledAlarms.single()
        // Android may deliver an inexact alarm late by up to 75 % of the time between now and its trigger time.
        val latestDeliveryTime = alarm.triggerAtMs + (alarm.triggerAtMs - now) * 3 / 4
        assertThat(latestDeliveryTime).isBetween(triggerTime - 1000, triggerTime)
        assertThat(alarm.windowLengthMs).isEqualTo(WINDOW_HEURISTIC)
        assertThat(alarm.isAllowWhileIdle).isTrue()
    }

    @Test
    fun `cancelAlarm should remove an inexact alarm`() {
        // Arrange
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        testSubject.setAlarm(testSubject.now() + TIMEOUT) {}

        // Act
        testSubject.cancelAlarm()

        // Assert
        assertThat(shadowOf(systemAlarmManager).scheduledAlarms).isEmpty()
    }
}
