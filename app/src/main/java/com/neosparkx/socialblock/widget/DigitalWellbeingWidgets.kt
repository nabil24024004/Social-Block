package com.neosparkx.socialblock.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.neosparkx.socialblock.MainActivity
import com.neosparkx.socialblock.R
import com.neosparkx.socialblock.SocialBlockApplication
import com.neosparkx.socialblock.blocker.WebBlockerVpnService
import com.neosparkx.socialblock.data.AppSettingsState
import com.neosparkx.socialblock.data.ScheduleCalculator
import com.neosparkx.socialblock.data.ScreenTimeSnapshot
import com.neosparkx.socialblock.data.ScreenTimeTracker
import com.neosparkx.socialblock.data.SleepPhase
import com.neosparkx.socialblock.i18n.AppI18n
import com.neosparkx.socialblock.i18n.trCtx
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/**
 * Pure formatting helpers for Digital Wellbeing widgets (unit-testable).
 */
object DigitalWellbeingWidgetFormatter {

    data class ScreenTimeGoalSummary(
        val totalLabel: String,
        val subtitle: String,
        val statusBadge: String,
        val percentLabel: String,
        val progressPercent: Int,
        val isOverGoal: Boolean
    )

    fun formatScreenTimeSummary(
        todaySeconds: Int,
        dailyGoalMinutes: Int,
        usageAccessGranted: Boolean
    ): ScreenTimeGoalSummary {
        val safeSec = todaySeconds.coerceAtLeast(0)
        val goalMin = dailyGoalMinutes.coerceAtLeast(10)
        val goalSec = goalMin * 60
        val totalLabel = ScreenTimeTracker.formatDurationCompact(safeSec)
        val goalLabel = ScreenTimeTracker.formatDurationCompact(goalSec)

        if (!usageAccessGranted && safeSec == 0) {
            return ScreenTimeGoalSummary(
                totalLabel = "0m",
                subtitle = AppI18n.tr("Grant Usage Access for native stats"),
                statusBadge = AppI18n.tr("Setup"),
                percentLabel = "0%",
                progressPercent = 0,
                isOverGoal = false
            )
        }

        val rawPct = ((safeSec.toFloat() / goalSec.toFloat()) * 100f).toInt().coerceAtLeast(0)
        val clampedPct = rawPct.coerceIn(0, 100)
        val overGoal = safeSec > goalSec
        val pctLabel = when {
            safeSec <= 0 -> "0%"
            rawPct == 0 -> "<1%"
            else -> "$rawPct%"
        }
        val subtitle = if (overGoal) {
            val overLabel = ScreenTimeTracker.formatDurationCompact(safeSec - goalSec)
            AppI18n.tr("$overLabel over $goalLabel goal")
        } else {
            val leftLabel = ScreenTimeTracker.formatDurationCompact(goalSec - safeSec)
            AppI18n.tr("of $goalLabel goal • $leftLabel left")
        }
        val badge = AppI18n.tr(when {
            overGoal -> "Over Goal"
            rawPct >= 80 -> "Near Limit"
            else -> "On Track"
        })

        return ScreenTimeGoalSummary(
            totalLabel = totalLabel,
            subtitle = subtitle,
            statusBadge = badge,
            percentLabel = pctLabel,
            progressPercent = clampedPct,
            isOverGoal = overGoal
        )
    }

    fun formatMinuteOfDay12h(minuteOfDay: Int): String {
        val norm = ((minuteOfDay % 1440) + 1440) % 1440
        val h24 = norm / 60
        val m = norm % 60
        val suffix = if (h24 < 12) "AM" else "PM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return "%d:%02d %s".format(h12, m, suffix)
    }

    fun formatMinutesRemainingShort(remainingMillis: Long): String {
        if (remainingMillis <= 0L) return "0m"
        val mins = ((remainingMillis + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        val h = mins / 60
        val m = mins % 60
        return AppI18n.tr(when {
            h == 0 -> "${m}m left"
            m == 0 -> "${h}h left"
            else -> "${h}h ${m}m left"
        })
    }
}

private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

private fun openTabPendingIntent(context: Context, tabRoute: String, requestCode: Int): PendingIntent {
    val intent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("socialblock://tab?name=$tabRoute"),
        context,
        MainActivity::class.java
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return PendingIntent.getActivity(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
}

private data class TopAppSlotIds(val boxId: Int, val iconId: Int, val nameId: Int, val timeId: Int)

/**
 * Widget #1: Screen Time & Daily Goal Progress Widget (4x2, resizable).
 */
class ScreenTimeWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val mgr = AppWidgetManager.getInstance(context) ?: return
            val ids = mgr.getAppWidgetIds(ComponentName(context, ScreenTimeWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                updateAsync(context, mgr, ids)
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateAsync(context, appWidgetManager, appWidgetIds)
    }

    private fun updateAsync(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = runCatching { goAsync() }.getOrNull()
        widgetScope.launch {
            try {
                val app = if (SocialBlockApplication.isInitialized()) SocialBlockApplication.instance else null
                val settings = app?.settingsStore?.current ?: AppSettingsState()
                val snapshot = if (app != null) {
                    runCatching { ScreenTimeTracker.collectSnapshot(context, app.usageRepository) }
                        .getOrElse { ScreenTimeTracker.cachedSnapshot ?: ScreenTimeSnapshot.empty(ScreenTimeTracker.hasUsageAccess(context)) }
                } else {
                    ScreenTimeTracker.cachedSnapshot ?: ScreenTimeSnapshot.empty(ScreenTimeTracker.hasUsageAccess(context))
                }

                val summary = DigitalWellbeingWidgetFormatter.formatScreenTimeSummary(
                    todaySeconds = snapshot.todayTotalSeconds,
                    dailyGoalMinutes = settings.dailyGoalMinutes,
                    usageAccessGranted = snapshot.usageAccessGranted
                )

                val refreshPi = PendingIntent.getBroadcast(
                    context,
                    8201,
                    Intent(context, ScreenTimeWidgetProvider::class.java).setAction(ACTION_REFRESH),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val openHomePi = openTabPendingIntent(context, "home", 8202)

                val topThree = snapshot.todayByPlatform.take(3)
                val slots = listOf(
                    TopAppSlotIds(R.id.st_app_1, R.id.st_app_1_icon, R.id.st_app_1_name, R.id.st_app_1_time),
                    TopAppSlotIds(R.id.st_app_2, R.id.st_app_2_icon, R.id.st_app_2_name, R.id.st_app_2_time),
                    TopAppSlotIds(R.id.st_app_3, R.id.st_app_3_icon, R.id.st_app_3_name, R.id.st_app_3_time)
                )

                for (appWidgetId in appWidgetIds) {
                    val views = RemoteViews(context.packageName, R.layout.widget_screen_time).apply {
                        setTextViewText(R.id.st_total_time, summary.totalLabel)
                        setTextViewText(R.id.st_goal_subtitle, summary.subtitle)
                        setTextViewText(R.id.st_status_badge, summary.statusBadge)
                        setTextViewText(R.id.st_percent, summary.percentLabel)
                        setTextColor(
                            R.id.st_percent,
                            if (summary.isOverGoal) Color.parseColor("#FFFF6B8B") else Color.parseColor("#FFB983FF")
                        )
                        setProgressBar(R.id.st_progress_bar, 100, summary.progressPercent, false)

                        if (topThree.isEmpty()) {
                            setViewVisibility(R.id.st_top_apps_row, View.GONE)
                            setViewVisibility(R.id.st_empty_hint, View.VISIBLE)
                            setTextViewText(
                                R.id.st_empty_hint,
                                trCtx(context, if (snapshot.usageAccessGranted) {
                                    "Clean slate today • Zero social time logged"
                                } else {
                                    "Tap to enable Usage Access for native apps"
                                })
                            )
                        } else {
                            setViewVisibility(R.id.st_empty_hint, View.GONE)
                            setViewVisibility(R.id.st_top_apps_row, View.VISIBLE)
                            slots.forEachIndexed { idx, slot ->
                                val item = topThree.getOrNull(idx)
                                if (item != null) {
                                    setViewVisibility(slot.boxId, View.VISIBLE)
                                    val iconRes = if (settings.useClassicIcons) {
                                        item.platform.classicIconRes
                                    } else {
                                        item.platform.paintedIconRes
                                    }
                                    setImageViewResource(slot.iconId, iconRes)
                                    setTextViewText(slot.nameId, item.platform.displayName)
                                    setTextViewText(slot.timeId, ScreenTimeTracker.formatDurationCompact(item.totalSeconds))
                                } else {
                                    setViewVisibility(slot.boxId, View.INVISIBLE)
                                }
                            }
                        }

                        setOnClickPendingIntent(R.id.st_widget_root, openHomePi)
                        setOnClickPendingIntent(R.id.st_refresh_btn, refreshPi)
                    }
                    appWidgetManager.updateAppWidget(appWidgetId, views)
                }
            } finally {
                pendingResult?.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.neosparkx.socialblock.WIDGET_SCREEN_TIME_REFRESH"
    }
}

/**
 * Widget #2: Focus Timer & One-Tap Focus Shield Widget (4x2, resizable)
 * Features one-tap 25m / 45m / 90m Focus presets when idle and a native zero-battery
 * live ticking Chronometer countdown when a Focus Session or Block Box is active.
 */
class FocusTimerWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_START_FOCUS -> {
                val minutes = intent.getIntExtra(EXTRA_DURATION_MINUTES, 25).coerceIn(5, 480)
                if (SocialBlockApplication.isInitialized()) {
                    val app = SocialBlockApplication.instance
                    val hardMode = true
                    val presetId = when (minutes) {
                        25 -> "focus_sprint"
                        45 -> "study_session"
                        90 -> "deep_work"
                        else -> "widget_quick"
                    }
                    app.settingsStore.startFocusSession(minutes, presetId, hardMode)
                    widgetScope.launch {
                        runCatching {
                            app.usageRepository.recordFocusSession(
                                presetId = presetId,
                                durationMinutes = minutes,
                                hardMode = hardMode,
                                completed = true,
                                startedAtMillis = System.currentTimeMillis()
                            )
                        }
                    }
                    scheduleExpiryRefresh(context, app.settingsStore.current.focusUntilMillis)
                }
                refreshAllSocialBlockWidgets(context)
            }

            ACTION_STOP_FOCUS -> {
                // Hard Mode Strict Lock is always active — never allow bypassing Focus or Block Box from the widget
                refreshAllSocialBlockWidgets(context)
            }

            ACTION_REFRESH -> {
                val mgr = AppWidgetManager.getInstance(context) ?: return
                val ids = mgr.getAppWidgetIds(ComponentName(context, FocusTimerWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    onUpdate(context, mgr, ids)
                }
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val settings = if (SocialBlockApplication.isInitialized()) {
            SocialBlockApplication.instance.settingsStore.current
        } else {
            AppSettingsState()
        }

        val nowMs = System.currentTimeMillis()
        val blockBoxActive = settings.isBlockBoxActive(nowMs)
        val focusActive = settings.isFocusActive(nowMs)
        val isActive = blockBoxActive || focusActive
        val targetUntilMs = when {
            blockBoxActive && settings.blockBoxUntilMillis > nowMs -> settings.blockBoxUntilMillis
            focusActive -> settings.focusUntilMillis
            else -> 0L
        }

        if (isActive && targetUntilMs > nowMs) {
            scheduleExpiryRefresh(context, targetUntilMs)
        }

        val openBlockingPi = openTabPendingIntent(context, "blocking", 8300)
        val start25Pi = startFocusPendingIntent(context, 25, 8301)
        val start45Pi = startFocusPendingIntent(context, 45, 8302)
        val start90Pi = startFocusPendingIntent(context, 90, 8303)
        val stopFocusPi = PendingIntent.getBroadcast(
            context,
            8304,
            Intent(context, FocusTimerWidgetProvider::class.java).setAction(ACTION_STOP_FOCUS),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val lockedByHardMode = true

        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_focus_timer).apply {
                setOnClickPendingIntent(R.id.ft_widget_root, openBlockingPi)
                setOnClickPendingIntent(R.id.ft_header_row, openBlockingPi)

                if (isActive) {
                    setViewVisibility(R.id.ft_idle_container, View.GONE)
                    setViewVisibility(R.id.ft_active_container, View.VISIBLE)
                    setTextViewText(
                        R.id.ft_status_badge,
                        trCtx(context, if (blockBoxActive) "BLOCK BOX" else "FOCUS ACTIVE")
                    )
                    setTextViewText(
                        R.id.ft_active_subtitle,
                        trCtx(context, if (blockBoxActive) {
                            "Strict Hard Mode lockbox active"
                        } else if (lockedByHardMode) {
                            "Hard Mode Focus • Apps locked"
                        } else {
                            "Distracting social apps locked"
                        })
                    )

                    if (targetUntilMs > nowMs) {
                        val remainingMs = (targetUntilMs - nowMs).coerceAtLeast(1000L)
                        val chronometerBase = SystemClock.elapsedRealtime() + remainingMs
                        setChronometerCountDown(R.id.ft_chronometer, true)
                        setChronometer(R.id.ft_chronometer, chronometerBase, "%s", true)
                    } else {
                        setChronometerCountDown(R.id.ft_chronometer, false)
                        setChronometer(R.id.ft_chronometer, SystemClock.elapsedRealtime(), trCtx(context, "Locked"), false)
                    }

                    if (lockedByHardMode) {
                        setTextViewText(R.id.ft_action_btn, trCtx(context, "Unlock"))
                        setOnClickPendingIntent(R.id.ft_action_btn, openBlockingPi)
                    } else {
                        setTextViewText(R.id.ft_action_btn, trCtx(context, "End Focus"))
                        setOnClickPendingIntent(R.id.ft_action_btn, stopFocusPi)
                    }
                } else {
                    setViewVisibility(R.id.ft_active_container, View.GONE)
                    setViewVisibility(R.id.ft_idle_container, View.VISIBLE)
                    setTextViewText(R.id.ft_status_badge, trCtx(context, "Ready"))
                    setChronometer(R.id.ft_chronometer, SystemClock.elapsedRealtime(), "%s", false)

                    setOnClickPendingIntent(R.id.ft_btn_25, start25Pi)
                    setOnClickPendingIntent(R.id.ft_btn_45, start45Pi)
                    setOnClickPendingIntent(R.id.ft_btn_90, start90Pi)
                }
            }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    private fun startFocusPendingIntent(context: Context, minutes: Int, requestCode: Int): PendingIntent {
        val intent = Intent(context, FocusTimerWidgetProvider::class.java).apply {
            action = ACTION_START_FOCUS
            putExtra(EXTRA_DURATION_MINUTES, minutes)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun scheduleExpiryRefresh(context: Context, triggerAtMillis: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            8309,
            Intent(context, FocusTimerWidgetProvider::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        runCatching {
            am.set(AlarmManager.RTC, triggerAtMillis + 1500L, pi)
        }
    }

    companion object {
        const val ACTION_START_FOCUS = "com.neosparkx.socialblock.WIDGET_START_FOCUS"
        const val ACTION_STOP_FOCUS = "com.neosparkx.socialblock.WIDGET_STOP_FOCUS"
        const val ACTION_REFRESH = "com.neosparkx.socialblock.WIDGET_FOCUS_REFRESH"
        const val EXTRA_DURATION_MINUTES = "extra_duration_minutes"
    }
}

/**
 * Widget #3: All-in-One Digital Wellbeing Dashboard Widget (4x2, resizable).
 * Displays Screen Time, Focus Shield status, Distractions Blocked Today, and Sleep Schedule.
 */
class DigitalWellbeingWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val mgr = AppWidgetManager.getInstance(context) ?: return
            val ids = mgr.getAppWidgetIds(ComponentName(context, DigitalWellbeingWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                updateAsync(context, mgr, ids)
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateAsync(context, appWidgetManager, appWidgetIds)
    }

    private fun updateAsync(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = runCatching { goAsync() }.getOrNull()
        widgetScope.launch {
            try {
                val app = if (SocialBlockApplication.isInitialized()) SocialBlockApplication.instance else null
                val settings = app?.settingsStore?.current ?: AppSettingsState()
                val snapshot = if (app != null) {
                    runCatching { ScreenTimeTracker.collectSnapshot(context, app.usageRepository) }
                        .getOrElse { ScreenTimeTracker.cachedSnapshot ?: ScreenTimeSnapshot.empty(ScreenTimeTracker.hasUsageAccess(context)) }
                } else {
                    ScreenTimeTracker.cachedSnapshot ?: ScreenTimeSnapshot.empty(ScreenTimeTracker.hasUsageAccess(context))
                }
                val todayBlocks = if (app != null) {
                    runCatching { app.usageRepository.getTodayBlocks() }.getOrDefault(0)
                } else 0
                val todayFocusMin = if (app != null) {
                    runCatching { app.usageRepository.getTodayFocusMinutes() }.getOrDefault(0)
                } else 0

                val nowMs = System.currentTimeMillis()
                val focusActive = settings.isFocusActive(nowMs)
                val blockBoxActive = settings.isBlockBoxActive(nowMs)
                val vpnActive = WebBlockerVpnService.isRunning.value

                val nowDt = LocalDateTime.now()
                val sleepEval = ScheduleCalculator.evaluateSleep(
                    now = nowDt,
                    sleepEnabled = settings.sleepEnabled,
                    perDaySchedule = settings.sleepSchedule,
                    windDownMinutes = settings.sleepWindDownMinutes,
                    morningLockEnabled = settings.sleepMorningLockEnabled,
                    morningLockMinutes = settings.sleepMorningLockMinutes
                )
                val todayWindow = settings.sleepSchedule.firstOrNull { it.dayOfWeek == nowDt.dayOfWeek.value }

                val stSummary = DigitalWellbeingWidgetFormatter.formatScreenTimeSummary(
                    todaySeconds = snapshot.todayTotalSeconds,
                    dailyGoalMinutes = settings.dailyGoalMinutes,
                    usageAccessGranted = snapshot.usageAccessGranted
                )
                val goalLabel = ScreenTimeTracker.formatDurationCompact(settings.dailyGoalMinutes.coerceAtLeast(10) * 60)

                val shieldPill = trCtx(context, when {
                    blockBoxActive -> "Block Box On"
                    focusActive -> "Focus Active"
                    sleepEval.phase == SleepPhase.SLEEP_LOCKED -> "Sleep Lock On"
                    vpnActive -> "DNS Shield On"
                    else -> "Shields Ready"
                })

                val focusValue = when {
                    blockBoxActive && settings.blockBoxUntilMillis > nowMs ->
                        DigitalWellbeingWidgetFormatter.formatMinutesRemainingShort(settings.blockBoxUntilMillis - nowMs)
                    blockBoxActive -> trCtx(context, "Locked")
                    focusActive ->
                        DigitalWellbeingWidgetFormatter.formatMinutesRemainingShort(settings.focusUntilMillis - nowMs)
                    else -> trCtx(context, "Ready")
                }
                val focusSub = trCtx(context, when {
                    blockBoxActive -> "Block Box active"
                    focusActive -> "Focus Shield active"
                    todayFocusMin > 0 -> "${ScreenTimeTracker.formatDurationCompact(todayFocusMin * 60)} today"
                    else -> "Tap to start Focus"
                })

                val sleepValue = when {
                    !settings.sleepEnabled -> trCtx(context, "Off")
                    sleepEval.phase == SleepPhase.SLEEP_LOCKED -> trCtx(context, "Locked")
                    sleepEval.phase == SleepPhase.MORNING_LOCK -> trCtx(context, "Morning")
                    sleepEval.phase == SleepPhase.WIND_DOWN -> trCtx(context, "Wind-Down")
                    todayWindow != null && todayWindow.enabled ->
                        DigitalWellbeingWidgetFormatter.formatMinuteOfDay12h(todayWindow.bedtimeMinutes)
                    else -> trCtx(context, "Scheduled")
                }
                val sleepSub = trCtx(context, when {
                    !settings.sleepEnabled -> "Tap to schedule"
                    sleepEval.phase == SleepPhase.SLEEP_LOCKED -> "${ScreenTimeTracker.formatDurationCompact(sleepEval.minutesUntilTransition * 60)} to wake"
                    sleepEval.phase == SleepPhase.MORNING_LOCK -> "${sleepEval.minutesUntilTransition}m buffer left"
                    sleepEval.phase == SleepPhase.WIND_DOWN -> "Bedtime in ${sleepEval.minutesUntilTransition}m"
                    else -> "Tonight's bedtime"
                })

                val openHomePi = openTabPendingIntent(context, "home", 8401)
                val openBlockingPi = openTabPendingIntent(context, "blocking", 8402)
                val openSleepPi = openTabPendingIntent(context, "sleep", 8403)
                val refreshPi = PendingIntent.getBroadcast(
                    context,
                    8404,
                    Intent(context, DigitalWellbeingWidgetProvider::class.java).setAction(ACTION_REFRESH),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )

                for (appWidgetId in appWidgetIds) {
                    val views = RemoteViews(context.packageName, R.layout.widget_digital_wellbeing).apply {
                        setTextViewText(R.id.dw_shield_pill, shieldPill)

                        setTextViewText(R.id.dw_screen_time_value, stSummary.totalLabel)
                        setTextViewText(
                            R.id.dw_screen_time_sub,
                            if (!snapshot.usageAccessGranted && snapshot.todayTotalSeconds == 0) {
                                trCtx(context, "Enable Usage Access")
                            } else {
                                trCtx(context, "${stSummary.percentLabel} of $goalLabel goal")
                            }
                        )
                        setTextColor(
                            R.id.dw_screen_time_sub,
                            if (stSummary.isOverGoal) Color.parseColor("#FFFF6B8B") else Color.parseColor("#FFB983FF")
                        )

                        setTextViewText(R.id.dw_focus_value, focusValue)
                        setTextViewText(R.id.dw_focus_sub, focusSub)

                        setTextViewText(R.id.dw_blocks_value, todayBlocks.toString())
                        setTextViewText(
                            R.id.dw_blocks_sub,
                            trCtx(context, if (todayBlocks == 1) "distraction stopped" else "distractions stopped")
                        )

                        setTextViewText(R.id.dw_sleep_value, sleepValue)
                        setTextViewText(R.id.dw_sleep_sub, sleepSub)

                        setOnClickPendingIntent(R.id.dw_widget_root, openHomePi)
                        setOnClickPendingIntent(R.id.dw_tile_screen_time, openHomePi)
                        setOnClickPendingIntent(R.id.dw_tile_focus, openBlockingPi)
                        setOnClickPendingIntent(R.id.dw_tile_blocks, openBlockingPi)
                        setOnClickPendingIntent(R.id.dw_tile_sleep, openSleepPi)
                        setOnClickPendingIntent(R.id.dw_refresh_btn, refreshPi)
                    }
                    appWidgetManager.updateAppWidget(appWidgetId, views)
                }
            } finally {
                pendingResult?.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.neosparkx.socialblock.WIDGET_WELLBEING_REFRESH"
    }
}
