package com.neosparkx.socialblock.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.PowerManager
import android.os.Process
import com.neosparkx.socialblock.model.Platform
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.min

/**
 * Combined (Native Social App + SocialBlock WebView) screen-time analytics for a single platform.
 */
data class PlatformScreenTime(
    val platform: Platform,
    val totalSeconds: Int,
    val nativeSeconds: Int,
    val webViewSeconds: Int
)

/**
 * Combined screen-time totals for a single calendar day (`yyyy-MM-dd`).
 */
data class DailyScreenTime(
    val dateKey: String,
    val totalSeconds: Int,
    val nativeSeconds: Int,
    val webViewSeconds: Int
)

/**
 * Complete on-device screen-time snapshot merging Android [UsageStatsManager] native social app
 * telemetry (`UsageEvents` session reconstruction + `INTERVAL_DAILY` historical fallback) with
 * SocialBlock's sanitized WebView `web_seconds` Room logs.
 */
data class ScreenTimeSnapshot(
    val usageAccessGranted: Boolean,
    val todayTotalSeconds: Int,
    val todayNativeSeconds: Int,
    val todayWebSeconds: Int,
    val todayByPlatform: List<PlatformScreenTime>,
    val last14Days: List<DailyScreenTime>,
    val todayHourlySeconds: Map<Int, Int>,
    val weekHourlySeconds: Map<Int, Int>,
    val averageDailySeconds: Int,
    val peakTodayHour: Int?,
    val peakTodayHourSeconds: Int,
    val peakWeekHour: Int?,
    val peakWeekHourSeconds: Int
) {
    companion object {
        fun empty(usageAccessGranted: Boolean = false, today: LocalDate = LocalDate.now()): ScreenTimeSnapshot {
            val days = (13 downTo 0).map { offset ->
                DailyScreenTime(
                    dateKey = today.minusDays(offset.toLong()).toString(),
                    totalSeconds = 0,
                    nativeSeconds = 0,
                    webViewSeconds = 0
                )
            }
            return ScreenTimeSnapshot(
                usageAccessGranted = usageAccessGranted,
                todayTotalSeconds = 0,
                todayNativeSeconds = 0,
                todayWebSeconds = 0,
                todayByPlatform = emptyList(),
                last14Days = days,
                todayHourlySeconds = emptyMap(),
                weekHourlySeconds = emptyMap(),
                averageDailySeconds = 0,
                peakTodayHour = null,
                peakTodayHourSeconds = 0,
                peakWeekHour = null,
                peakWeekHourSeconds = 0
            )
        }
    }
}

/**
 * Real-time per-package native app usage stats for Native App Timers enforcement & UI.
 */
data class NativePackageUsageToday(
    val packageName: String,
    val todaySeconds: Int,
    val todayOpens: Int,
    val currentSessionSeconds: Int
)

/**
 * Pure value representation of an Android [UsageEvents.Event] for deterministic unit testing.
 */
internal data class RawUsageEvent(
    val packageName: String,
    val className: String?,
    val eventType: Int,
    val timestampMs: Long
)

internal data class AggregatedNativeUsage(
    val dailySeconds: Map<String, Int>,
    val todayPlatformSeconds: Map<Platform, Int>,
    val todayHourlySeconds: Map<Int, Int>,
    val weekHourlySeconds: Map<Int, Int>,
    val earliestEventDate: LocalDate?
)

object ScreenTimeTracker {

    // Mirrors UsageEvents.Event constants so pure-Kotlin aggregation works in JVM unit tests too.
    internal const val EVT_ACTIVITY_RESUMED = 1          // UsageEvents.Event.ACTIVITY_RESUMED / MOVE_TO_FOREGROUND
    internal const val EVT_ACTIVITY_PAUSED = 2           // UsageEvents.Event.ACTIVITY_PAUSED / MOVE_TO_BACKGROUND
    internal const val EVT_SCREEN_NON_INTERACTIVE = 16   // UsageEvents.Event.SCREEN_NON_INTERACTIVE
    internal const val EVT_KEYGUARD_SHOWN = 17           // UsageEvents.Event.KEYGUARD_SHOWN
    internal const val EVT_ACTIVITY_STOPPED = 23         // UsageEvents.Event.ACTIVITY_STOPPED
    internal const val EVT_DEVICE_SHUTDOWN = 26          // UsageEvents.Event.DEVICE_SHUTDOWN

    private const val MAX_SINGLE_SESSION_MS = 2L * 60L * 60L * 1000L // 2h safety cap for orphaned events
    private const val PRE_WINDOW_LOOKBACK_MS = 2L * 60L * 60L * 1000L

    @Volatile
    var cachedSnapshot: ScreenTimeSnapshot? = null
        private set

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        @Suppress("DEPRECATION")
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Collects a fresh combined native + WebView [ScreenTimeSnapshot]. Must be called off the main thread.
     */
    suspend fun collectSnapshot(
        context: Context,
        usageRepository: UsageRepository,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ScreenTimeSnapshot {
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val start14Date = today.minusDays(13)
        val start7Date = today.minusDays(6)
        val todayKey = today.toString()
        val start14Key = start14Date.toString()
        val start7Key = start7Date.toString()

        val usageGranted = hasUsageAccess(context)

        // 1. Read WebView screen time from Room
        val webDailyMap = usageRepository.getDailySecondsSince(start14Key)
            .associate { it.dateKey to it.totalValue }
        val webTodayPlatformMap = usageRepository.getTodayPlatformSecondsAll()
            .mapNotNull { row -> Platform.fromKey(row.platformKey)?.let { it to row.totalValue } }
            .toMap()
        val webTodayHourlyMap = usageRepository.getTodayHourlyHeatmap()
            .associate { it.hourOfDay to it.totalValue }
        val webWeekHourlyMap = usageRepository.getHourlyHeatmapSince(start7Key)
            .associate { it.hourOfDay to it.totalValue }

        // 2. Read native social app usage from Android UsageStatsManager
        val nativeDailyMap = mutableMapOf<String, Int>()
        val nativeTodayPlatformMap = mutableMapOf<Platform, Int>()
        val nativeTodayHourlyMap = mutableMapOf<Int, Int>()
        val nativeWeekHourlyMap = mutableMapOf<Int, Int>()

        if (usageGranted) {
            val usm = context.getSystemService(UsageStatsManager::class.java)
            val pm = context.getSystemService(PowerManager::class.java)
            val screenInteractive = pm?.isInteractive ?: true

            if (usm != null) {
                val windowStartMs = start14Date.atStartOfDay(zoneId).toInstant().toEpochMilli()
                val queryStartMs = (windowStartMs - PRE_WINDOW_LOOKBACK_MS).coerceAtLeast(0L)

                val rawEvents = readRawUsageEvents(usm, queryStartMs, nowMs)
                val aggregated = aggregateUsageEvents(
                    events = rawEvents,
                    windowStartMs = windowStartMs,
                    nowMs = nowMs,
                    zoneId = zoneId,
                    isScreenInteractive = screenInteractive
                )

                nativeDailyMap.putAll(aggregated.dailySeconds)
                nativeTodayPlatformMap.putAll(aggregated.todayPlatformSeconds)
                nativeTodayHourlyMap.putAll(aggregated.todayHourlySeconds)
                nativeWeekHourlyMap.putAll(aggregated.weekHourlySeconds)

                // Fill older days (typically days 8..14 where Android rolls off UsageEvents) from INTERVAL_DAILY
                val earliestEventDate = aggregated.earliestEventDate
                runCatching {
                    val dailyStats = usm.queryUsageStats(
                        UsageStatsManager.INTERVAL_DAILY,
                        windowStartMs,
                        nowMs
                    )
                    if (!dailyStats.isNullOrEmpty()) {
                        val fallbackByDay = mutableMapOf<String, Long>()
                        for (stat in dailyStats) {
                            val platform = Platform.fromPackage(stat.packageName) ?: continue
                            val fgMs = stat.totalTimeInForeground
                            if (fgMs <= 0L) continue
                            val anchorMs = when {
                                stat.lastTimeUsed in stat.firstTimeStamp..stat.lastTimeStamp -> stat.lastTimeUsed
                                else -> stat.firstTimeStamp + (stat.lastTimeStamp - stat.firstTimeStamp) / 2L
                            }
                            val bucketDate = Instant.ofEpochMilli(anchorMs).atZone(zoneId).toLocalDate()
                            if (bucketDate.isBefore(start14Date) || bucketDate.isAfter(today)) continue
                            val dKey = bucketDate.toString()
                            // Only fill days older than UsageEvents retention (or if UsageEvents returned nothing for past days)
                            val useFallback = when {
                                earliestEventDate == null -> true
                                bucketDate.isBefore(earliestEventDate) -> true
                                else -> false
                            }
                            if (useFallback) {
                                fallbackByDay[dKey] = (fallbackByDay[dKey] ?: 0L) + fgMs
                            } else if (bucketDate == today && rawEvents.isEmpty()) {
                                val sec = (fgMs / 1000L).toInt()
                                nativeTodayPlatformMap[platform] = (nativeTodayPlatformMap[platform] ?: 0) + sec
                                fallbackByDay[dKey] = (fallbackByDay[dKey] ?: 0L) + fgMs
                            }
                        }
                        for ((dKey, totalMs) in fallbackByDay) {
                            val clampedSec = (totalMs / 1000L).coerceAtMost(24L * 3600L).toInt()
                            if ((nativeDailyMap[dKey] ?: 0) == 0 && clampedSec > 0) {
                                nativeDailyMap[dKey] = clampedSec
                            }
                        }
                    }
                }
            }
        }

        // 3. Merge Native + WebView into 14 consecutive calendar days ending Today
        val last14Days = (13 downTo 0).map { offset ->
            val dKey = today.minusDays(offset.toLong()).toString()
            val nativeSec = nativeDailyMap[dKey] ?: 0
            val webSec = webDailyMap[dKey] ?: 0
            DailyScreenTime(
                dateKey = dKey,
                totalSeconds = nativeSec + webSec,
                nativeSeconds = nativeSec,
                webViewSeconds = webSec
            )
        }

        val todayEntry = last14Days.last()
        val todayByPlatform = Platform.entries.mapNotNull { platform ->
            val nSec = nativeTodayPlatformMap[platform] ?: 0
            val wSec = webTodayPlatformMap[platform] ?: 0
            val total = nSec + wSec
            if (total > 0) {
                PlatformScreenTime(
                    platform = platform,
                    totalSeconds = total,
                    nativeSeconds = nSec,
                    webViewSeconds = wSec
                )
            } else null
        }.sortedByDescending { it.totalSeconds }

        val mergedTodayHourly = (0..23).associateWith { h ->
            (nativeTodayHourlyMap[h] ?: 0) + (webTodayHourlyMap[h] ?: 0)
        }.filterValues { it > 0 }

        val mergedWeekHourly = (0..23).associateWith { h ->
            (nativeWeekHourlyMap[h] ?: 0) + (webWeekHourlyMap[h] ?: 0)
        }.filterValues { it > 0 }

        val activeRecent7 = last14Days.takeLast(7).filter { it.totalSeconds > 0 }
        val avgDailySeconds = if (activeRecent7.isEmpty()) {
            0
        } else {
            activeRecent7.sumOf { it.totalSeconds } / activeRecent7.size
        }

        val peakTodayEntry = mergedTodayHourly.maxByOrNull { it.value }
        val peakWeekEntry = mergedWeekHourly.maxByOrNull { it.value }

        return ScreenTimeSnapshot(
            usageAccessGranted = usageGranted,
            todayTotalSeconds = todayEntry.totalSeconds,
            todayNativeSeconds = todayEntry.nativeSeconds,
            todayWebSeconds = todayEntry.webViewSeconds,
            todayByPlatform = todayByPlatform,
            last14Days = last14Days,
            todayHourlySeconds = mergedTodayHourly,
            weekHourlySeconds = mergedWeekHourly,
            averageDailySeconds = avgDailySeconds,
            peakTodayHour = peakTodayEntry?.key,
            peakTodayHourSeconds = peakTodayEntry?.value ?: 0,
            peakWeekHour = peakWeekEntry?.key,
            peakWeekHourSeconds = peakWeekEntry?.value ?: 0
        ).also { cachedSnapshot = it }
    }

    /**
     * Accurate today usage minutes for a single platform (native UsageEvents + WebView Room seconds)
     * used by [com.neosparkx.socialblock.blocker.AppBlockerService] for per-platform daily budget enforcement.
     */
    fun queryTodayNativeSecondsForPlatform(
        context: Context,
        platform: Platform,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int {
        if (!hasUsageAccess(context)) return 0
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return 0
        val pm = context.getSystemService(PowerManager::class.java)
        val screenInteractive = pm?.isInteractive ?: true
        val startOfDayMs = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
            .atStartOfDay(zoneId).toInstant().toEpochMilli()
        val queryStartMs = (startOfDayMs - PRE_WINDOW_LOOKBACK_MS).coerceAtLeast(0L)
        val rawEvents = readRawUsageEvents(usm, queryStartMs, nowMs)
        val agg = aggregateUsageEvents(
            events = rawEvents,
            windowStartMs = startOfDayMs,
            nowMs = nowMs,
            zoneId = zoneId,
            isScreenInteractive = screenInteractive
        )
        return agg.todayPlatformSeconds[platform] ?: 0
    }

    /**
     * Queries exact today foreground seconds, launch/open count, and current continuous session
     * duration for ANY set of native Android packages (social apps, games, browsers, etc.).
     */
    fun queryTodayUsageForPackages(
        context: Context,
        packages: Set<String>,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Map<String, NativePackageUsageToday> {
        if (packages.isEmpty() || !hasUsageAccess(context)) return emptyMap()
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return emptyMap()
        val pm = context.getSystemService(PowerManager::class.java)
        val screenInteractive = pm?.isInteractive ?: true
        val startOfDayMs = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
            .atStartOfDay(zoneId).toInstant().toEpochMilli()
        val queryStartMs = (startOfDayMs - PRE_WINDOW_LOOKBACK_MS).coerceAtLeast(0L)
        val rawEvents = readRawUsageEvents(usm, queryStartMs, nowMs)
        return aggregatePackagesUsageToday(
            events = rawEvents,
            targetPackages = packages,
            startOfDayMs = startOfDayMs,
            nowMs = nowMs,
            isScreenInteractive = screenInteractive
        )
    }

    /**
     * Pure, deterministic per-package usage aggregator computing today's total foreground seconds,
     * debounced open/launch count (new session starts separated by >= 15s), and active continuous
     * session seconds for the currently foreground app.
     */
    internal fun aggregatePackagesUsageToday(
        events: List<RawUsageEvent>,
        targetPackages: Set<String>,
        startOfDayMs: Long,
        nowMs: Long,
        isScreenInteractive: Boolean
    ): Map<String, NativePackageUsageToday> {
        if (targetPackages.isEmpty()) return emptyMap()

        val totalMsByPkg = mutableMapOf<String, Long>()
        val opensByPkg = mutableMapOf<String, Int>()
        val lastEndedMsByPkg = mutableMapOf<String, Long>()
        val activeStarts = mutableMapOf<String, Long>()
        val activeActivities = mutableMapOf<String, MutableSet<String>>()

        fun credit(pkg: String, rawStartMs: Long, rawEndMs: Long) {
            if (pkg !in targetPackages) return
            val clampedEnd = min(rawEndMs, nowMs)
            val start = maxOf(rawStartMs, startOfDayMs)
            if (clampedEnd <= start) return
            val duration = (clampedEnd - start).coerceAtMost(MAX_SINGLE_SESSION_MS)
            totalMsByPkg[pkg] = (totalMsByPkg[pkg] ?: 0L) + duration
            lastEndedMsByPkg[pkg] = clampedEnd
        }

        fun closeAll(atMs: Long) {
            if (activeStarts.isEmpty()) return
            for ((pkg, startMs) in activeStarts) {
                credit(pkg, startMs, atMs)
            }
            activeStarts.clear()
            activeActivities.clear()
        }

        for (ev in events) {
            val ts = ev.timestampMs
            when (ev.eventType) {
                EVT_SCREEN_NON_INTERACTIVE,
                EVT_KEYGUARD_SHOWN,
                EVT_DEVICE_SHUTDOWN -> closeAll(ts)

                EVT_ACTIVITY_RESUMED -> {
                    val pkg = ev.packageName
                    if (pkg in targetPackages) {
                        val wasAlreadyActive = pkg in activeStarts
                        val others = activeStarts.keys.filter { it != pkg }
                        for (other in others) {
                            activeStarts.remove(other)?.let { credit(other, it, ts) }
                            activeActivities.remove(other)
                        }
                        if (!wasAlreadyActive) {
                            activeStarts[pkg] = ts
                            if (ts >= startOfDayMs) {
                                val prevEnded = lastEndedMsByPkg[pkg] ?: 0L
                                // Debounce brief app return within 15s (e.g. camera/share picker) as the same open
                                if (prevEnded == 0L || ts - prevEnded >= 15_000L) {
                                    opensByPkg[pkg] = (opensByPkg[pkg] ?: 0) + 1
                                }
                            }
                        }
                        val cls = ev.className ?: "_default"
                        activeActivities.getOrPut(pkg) { mutableSetOf() }.add(cls)
                    } else if (pkg.isNotEmpty() && !isTransientOverlayPackage(pkg)) {
                        closeAll(ts)
                    }
                }

                EVT_ACTIVITY_PAUSED,
                EVT_ACTIVITY_STOPPED -> {
                    val pkg = ev.packageName
                    if (pkg in activeStarts) {
                        val cls = ev.className
                        val set = activeActivities[pkg]
                        if (cls != null && set != null) {
                            set.remove(cls)
                            if (set.isEmpty()) {
                                activeStarts.remove(pkg)?.let { credit(pkg, it, ts) }
                                activeActivities.remove(pkg)
                            }
                        } else {
                            activeStarts.remove(pkg)?.let { credit(pkg, it, ts) }
                            activeActivities.remove(pkg)
                        }
                    }
                }
            }
        }

        val currentSessionSecByPkg = mutableMapOf<String, Int>()
        if (isScreenInteractive) {
            for ((pkg, startMs) in activeStarts) {
                val activeDurMs = (nowMs - startMs).coerceIn(0L, MAX_SINGLE_SESSION_MS)
                currentSessionSecByPkg[pkg] = (activeDurMs / 1000L).toInt()
                credit(pkg, startMs, nowMs)
            }
        }

        return targetPackages.associateWith { pkg ->
            NativePackageUsageToday(
                packageName = pkg,
                todaySeconds = ((totalMsByPkg[pkg] ?: 0L) / 1000L).toInt(),
                todayOpens = opensByPkg[pkg] ?: 0,
                currentSessionSeconds = currentSessionSecByPkg[pkg] ?: 0
            )
        }
    }

    private fun readRawUsageEvents(
        usm: UsageStatsManager,
        startMs: Long,
        endMs: Long
    ): List<RawUsageEvent> {
        val result = ArrayList<RawUsageEvent>(512)
        runCatching {
            val usageEvents = usm.queryEvents(startMs, endMs) ?: return emptyList()
            val event = UsageEvents.Event()
            while (usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(event)
                val t = event.eventType
                if (t == EVT_ACTIVITY_RESUMED ||
                    t == EVT_ACTIVITY_PAUSED ||
                    t == EVT_ACTIVITY_STOPPED ||
                    t == EVT_SCREEN_NON_INTERACTIVE ||
                    t == EVT_KEYGUARD_SHOWN ||
                    t == EVT_DEVICE_SHUTDOWN
                ) {
                    val pkg = event.packageName.orEmpty()
                    result.add(
                        RawUsageEvent(
                            packageName = pkg,
                            className = event.className,
                            eventType = t,
                            timestampMs = event.timeStamp
                        )
                    )
                }
            }
        }
        return result
    }

    /**
     * Deterministic session-reconstructing UsageEvents aggregator.
     * - Tracks per-package foreground sessions without double-counting nested activities.
     * - Closes sessions immediately on PAUSE/STOP, another app resuming, screen-off, keyguard, or shutdown.
     * - Splits sessions precisely across midnight and clock-hour boundaries.
     */
    internal fun aggregateUsageEvents(
        events: List<RawUsageEvent>,
        windowStartMs: Long,
        nowMs: Long,
        zoneId: ZoneId,
        isScreenInteractive: Boolean
    ): AggregatedNativeUsage {
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val todayKey = today.toString()
        val weekStartDate = today.minusDays(6)

        val dailyMs = mutableMapOf<String, Long>()
        val todayPlatformMs = mutableMapOf<Platform, Long>()
        val todayHourlyMs = mutableMapOf<Int, Long>()
        val weekHourlyMs = mutableMapOf<Int, Long>()

        var earliestEventDate: LocalDate? = null

        val activeStarts = mutableMapOf<String, Long>()
        val activeActivities = mutableMapOf<String, MutableSet<String>>()

        fun creditSession(pkg: String, rawStartMs: Long, rawEndMs: Long) {
            val platform = Platform.fromPackage(pkg) ?: return
            val clampedEnd = min(rawEndMs, nowMs)
            val start = maxOf(rawStartMs, windowStartMs)
            if (clampedEnd <= start) return
            val duration = clampedEnd - start
            val effectiveEnd = if (duration > MAX_SINGLE_SESSION_MS) start + MAX_SINGLE_SESSION_MS else clampedEnd

            var cursor = start
            while (cursor < effectiveEnd) {
                val zdt = Instant.ofEpochMilli(cursor).atZone(zoneId)
                val nextHourStart = zdt.truncatedTo(java.time.temporal.ChronoUnit.HOURS)
                    .plusHours(1)
                    .toInstant()
                    .toEpochMilli()
                val sliceEnd = min(effectiveEnd, nextHourStart)
                val sliceMs = (sliceEnd - cursor).coerceAtLeast(0L)
                if (sliceMs > 0L) {
                    val date = zdt.toLocalDate()
                    val dKey = date.toString()
                    val hour = zdt.hour
                    dailyMs[dKey] = (dailyMs[dKey] ?: 0L) + sliceMs
                    if (dKey == todayKey) {
                        todayPlatformMs[platform] = (todayPlatformMs[platform] ?: 0L) + sliceMs
                        todayHourlyMs[hour] = (todayHourlyMs[hour] ?: 0L) + sliceMs
                    }
                    if (!date.isBefore(weekStartDate) && !date.isAfter(today)) {
                        weekHourlyMs[hour] = (weekHourlyMs[hour] ?: 0L) + sliceMs
                    }
                }
                cursor = if (sliceEnd > cursor) sliceEnd else effectiveEnd
            }
        }

        fun closeAllOpen(atMs: Long) {
            if (activeStarts.isEmpty()) return
            for ((pkg, startMs) in activeStarts) {
                creditSession(pkg, startMs, atMs)
            }
            activeStarts.clear()
            activeActivities.clear()
        }

        for (ev in events) {
            val ts = ev.timestampMs
            if (ts >= windowStartMs) {
                val evDate = Instant.ofEpochMilli(ts).atZone(zoneId).toLocalDate()
                if (earliestEventDate == null || evDate.isBefore(earliestEventDate)) {
                    earliestEventDate = evDate
                }
            }

            when (ev.eventType) {
                EVT_SCREEN_NON_INTERACTIVE,
                EVT_KEYGUARD_SHOWN,
                EVT_DEVICE_SHUTDOWN -> {
                    closeAllOpen(ts)
                }

                EVT_ACTIVITY_RESUMED -> {
                    val pkg = ev.packageName
                    val isSocial = Platform.fromPackage(pkg) != null
                    if (isSocial) {
                        // Close any OTHER social app that didn't emit a clean PAUSED event
                        val others = activeStarts.keys.filter { it != pkg }
                        for (other in others) {
                            activeStarts.remove(other)?.let { creditSession(other, it, ts) }
                            activeActivities.remove(other)
                        }
                        if (pkg !in activeStarts) {
                            activeStarts[pkg] = ts
                        }
                        val cls = ev.className ?: "_default"
                        activeActivities.getOrPut(pkg) { mutableSetOf() }.add(cls)
                    } else if (pkg.isNotEmpty() && !isTransientOverlayPackage(pkg)) {
                        // User switched to a different foreground app -> close any open social sessions
                        closeAllOpen(ts)
                    }
                }

                EVT_ACTIVITY_PAUSED,
                EVT_ACTIVITY_STOPPED -> {
                    val pkg = ev.packageName
                    if (pkg in activeStarts) {
                        val cls = ev.className
                        val set = activeActivities[pkg]
                        if (cls != null && set != null) {
                            set.remove(cls)
                            if (set.isEmpty()) {
                                activeStarts.remove(pkg)?.let { creditSession(pkg, it, ts) }
                                activeActivities.remove(pkg)
                            }
                        } else {
                            activeStarts.remove(pkg)?.let { creditSession(pkg, it, ts) }
                            activeActivities.remove(pkg)
                        }
                    }
                }
            }
        }

        if (isScreenInteractive) {
            closeAllOpen(nowMs)
        }

        return AggregatedNativeUsage(
            dailySeconds = dailyMs.mapValues { (it.value / 1000L).toInt() }.filterValues { it > 0 },
            todayPlatformSeconds = todayPlatformMs.mapValues { (it.value / 1000L).toInt() }.filterValues { it > 0 },
            todayHourlySeconds = todayHourlyMs.mapValues { (it.value / 1000L).toInt() }.filterValues { it > 0 },
            weekHourlySeconds = weekHourlyMs.mapValues { (it.value / 1000L).toInt() }.filterValues { it > 0 },
            earliestEventDate = earliestEventDate
        )
    }

    private fun isTransientOverlayPackage(pkg: String): Boolean {
        return pkg == "com.android.systemui" ||
            pkg == "android" ||
            pkg.contains("inputmethod") ||
            pkg.contains("keyboard") ||
            pkg.contains("honeyboard") ||
            pkg.contains("gboard")
    }

    /**
     * Clean human duration formatting (`0m`, `<1m`, `42m`, `1h 24m`).
     */
    fun formatDurationCompact(seconds: Int): String {
        if (seconds <= 0) return "0m"
        if (seconds < 60) return "<1m"
        val totalMinutes = seconds / 60
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours == 0 -> "${mins}m"
            mins == 0 -> "${hours}h"
            else -> "${hours}h ${mins}m"
        }
    }

    fun formatHourLabel(hour24: Int): String {
        val h = hour24.coerceIn(0, 23)
        return when (h) {
            0 -> "12 AM"
            in 1..11 -> "$h AM"
            12 -> "12 PM"
            else -> "${h - 12} PM"
        }
    }

    fun formatHourRange(hour24: Int): String {
        val start = formatHourLabel(hour24)
        val end = formatHourLabel((hour24 + 1) % 24)
        return "$start – $end"
    }
}
