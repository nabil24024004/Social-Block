package com.neosparkx.socialblock.blocker

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.neosparkx.socialblock.SocialBlockApplication
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Schedules wake-up and bedtime transition alarms via AlarmManager for Sleep Mode.
 */
object SleepScheduler {

    const val ACTION_BEDTIME = "com.neosparkx.socialblock.ALARM_BEDTIME"
    const val ACTION_WIND_DOWN = "com.neosparkx.socialblock.ALARM_WIND_DOWN"
    const val ACTION_WAKE_UP = "com.neosparkx.socialblock.ALARM_WAKE_UP"

    fun rescheduleAll(context: Context) {
        if (!SocialBlockApplication.isInitialized()) return
        val settings = SocialBlockApplication.instance.settingsStore.current
        val am = context.getSystemService(AlarmManager::class.java) ?: return

        cancelAlarm(context, am, ACTION_WIND_DOWN, 501)
        cancelAlarm(context, am, ACTION_BEDTIME, 502)
        cancelAlarm(context, am, ACTION_WAKE_UP, 503)

        if (!settings.sleepEnabled) return

        val now = LocalDateTime.now()
        val todayWindow = settings.sleepSchedule.firstOrNull { it.dayOfWeek == now.dayOfWeek.value && it.enabled }
            ?: settings.sleepSchedule.firstOrNull { it.enabled }
            ?: return

        val bedTime = nextOccurrence(now, todayWindow.bedtimeMinutes)
        val wakeTime = nextOccurrence(now, todayWindow.wakeMinutes)
        val windDownMinute = ((todayWindow.bedtimeMinutes - settings.sleepWindDownMinutes) % 1440 + 1440) % 1440
        val windDownTime = nextOccurrence(now, windDownMinute)

        if (settings.sleepWindDownMinutes > 0) {
            scheduleExactOrFallback(context, am, ACTION_WIND_DOWN, 501, windDownTime)
        }
        scheduleExactOrFallback(context, am, ACTION_BEDTIME, 502, bedTime)
        scheduleExactOrFallback(context, am, ACTION_WAKE_UP, 503, wakeTime)
    }

    private fun nextOccurrence(now: LocalDateTime, minuteOfDay: Int): Long {
        var target = now.withHour(minuteOfDay / 60).withMinute(minuteOfDay % 60).withSecond(0).withNano(0)
        if (!target.isAfter(now)) {
            target = target.plusDays(1)
        }
        return target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun scheduleExactOrFallback(
        context: Context,
        am: AlarmManager,
        action: String,
        reqCode: Int,
        triggerAtMillis: Long
    ) {
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            Intent(context, WakeAlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        runCatching {
            if (am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        }
    }

    private fun cancelAlarm(context: Context, am: AlarmManager, action: String, reqCode: Int) {
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            Intent(context, WakeAlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
        )
        if (pi != null) am.cancel(pi)
    }
}
