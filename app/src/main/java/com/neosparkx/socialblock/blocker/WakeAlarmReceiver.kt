package com.neosparkx.socialblock.blocker

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.neosparkx.socialblock.MainActivity
import com.neosparkx.socialblock.R
import com.neosparkx.socialblock.SocialBlockApplication
import com.neosparkx.socialblock.i18n.trCtx
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDateTime

class WakeAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        when (action) {
            SleepScheduler.ACTION_WIND_DOWN -> {
                postSleepNotification(
                    context,
                    id = 5101,
                    title = "Wind-Down Started",
                    body = "Bedtime is approaching. Wrap up your evening before Sleep Lock begins."
                )
            }
            SleepScheduler.ACTION_BEDTIME -> {
                postSleepNotification(
                    context,
                    id = 5102,
                    title = "Sleep Lock Active",
                    body = "Distracting apps are now locked until your morning wake-up time."
                )
            }
            SleepScheduler.ACTION_WAKE_UP -> {
                if (SocialBlockApplication.isInitialized()) {
                    val app = SocialBlockApplication.instance
                    val now = LocalDateTime.now()
                    val win = app.settingsStore.current.sleepSchedule.firstOrNull { it.dayOfWeek == now.dayOfWeek.value }
                    CoroutineScope(Dispatchers.IO).launch {
                        app.usageRepository.recordSleepNightCompleted(
                            bedtimeMinutes = win?.bedtimeMinutes ?: (22 * 60 + 30),
                            wakeMinutes = win?.wakeMinutes ?: (7 * 60)
                        )
                    }
                }
                postSleepNotification(
                    context,
                    id = 5103,
                    title = "Good Morning — Sleep Night Complete",
                    body = "Another protected night recorded toward your Sleep awards."
                )
            }
        }
        SleepScheduler.rescheduleAll(context)
    }

    private fun postSleepNotification(context: Context, id: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val pi = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(context, SocialBlockApplication.CHANNEL_SLEEP_FOCUS)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle(trCtx(context, title))
            .setContentText(trCtx(context, body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(id, notif)
    }
}
