package com.neosparkx.socialblock.data

import com.neosparkx.socialblock.model.Platform
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ScreenTimeTrackerTest {

    private val zone = ZoneId.of("UTC")

    private fun millis(dateTime: LocalDateTime): Long =
        dateTime.atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `reconstructs single and multi-activity sessions without double counting`() {
        val day = LocalDate.of(2026, 11, 20)
        val windowStart = millis(day.atStartOfDay())
        val now = millis(day.atTime(15, 0))

        val events = listOf(
            // Instagram MainActivity resumed at 14:00, nested ReelActivity opened at 14:05, Main paused at 14:05, Reel paused at 14:25 => exactly 25 minutes
            RawUsageEvent("com.instagram.android", "MainActivity", ScreenTimeTracker.EVT_ACTIVITY_RESUMED, millis(day.atTime(14, 0))),
            RawUsageEvent("com.instagram.android", "ReelActivity", ScreenTimeTracker.EVT_ACTIVITY_RESUMED, millis(day.atTime(14, 5))),
            RawUsageEvent("com.instagram.android", "MainActivity", ScreenTimeTracker.EVT_ACTIVITY_PAUSED, millis(day.atTime(14, 5))),
            RawUsageEvent("com.instagram.android", "ReelActivity", ScreenTimeTracker.EVT_ACTIVITY_PAUSED, millis(day.atTime(14, 25)))
        )

        val agg = ScreenTimeTracker.aggregateUsageEvents(
            events = events,
            windowStartMs = windowStart,
            nowMs = now,
            zoneId = zone,
            isScreenInteractive = true
        )

        assertEquals(25 * 60, agg.todayPlatformSeconds[Platform.INSTAGRAM])
        assertEquals(25 * 60, agg.dailySeconds["2026-11-20"])
        assertEquals(25 * 60, agg.todayHourlySeconds[14])
    }

    @Test
    fun `splits cross-midnight and cross-hour sessions accurately`() {
        val day1 = LocalDate.of(2026, 11, 19)
        val day2 = LocalDate.of(2026, 11, 20)
        val windowStart = millis(day1.atStartOfDay())
        val now = millis(day2.atTime(10, 0))

        val events = listOf(
            // Facebook open from 23:40 on Nov 19 to 00:15 on Nov 20 => 20m on Nov 19 (hour 23) + 15m on Nov 20 (hour 0)
            RawUsageEvent("com.facebook.katana", "FbMain", ScreenTimeTracker.EVT_ACTIVITY_RESUMED, millis(day1.atTime(23, 40))),
            RawUsageEvent("com.facebook.katana", "FbMain", ScreenTimeTracker.EVT_ACTIVITY_PAUSED, millis(day2.atTime(0, 15)))
        )

        val agg = ScreenTimeTracker.aggregateUsageEvents(
            events = events,
            windowStartMs = windowStart,
            nowMs = now,
            zoneId = zone,
            isScreenInteractive = true
        )

        assertEquals(20 * 60, agg.dailySeconds["2026-11-19"])
        assertEquals(15 * 60, agg.dailySeconds["2026-11-20"])
        assertEquals(15 * 60, agg.todayPlatformSeconds[Platform.FACEBOOK])
        assertEquals(15 * 60, agg.todayHourlySeconds[0])
        assertEquals(20 * 60, agg.weekHourlySeconds[23])
        assertEquals(15 * 60, agg.weekHourlySeconds[0])
    }

    @Test
    fun `screen off immediately closes open social sessions`() {
        val day = LocalDate.of(2026, 11, 20)
        val windowStart = millis(day.atStartOfDay())
        val now = millis(day.atTime(12, 0))

        val events = listOf(
            RawUsageEvent("com.google.android.youtube", "Watch", ScreenTimeTracker.EVT_ACTIVITY_RESUMED, millis(day.atTime(9, 0))),
            RawUsageEvent("android", null, ScreenTimeTracker.EVT_SCREEN_NON_INTERACTIVE, millis(day.atTime(9, 12)))
        )

        val agg = ScreenTimeTracker.aggregateUsageEvents(
            events = events,
            windowStartMs = windowStart,
            nowMs = now,
            zoneId = zone,
            isScreenInteractive = false
        )

        assertEquals(12 * 60, agg.todayPlatformSeconds[Platform.YOUTUBE])
        assertEquals(12 * 60, agg.dailySeconds["2026-11-20"])
    }

    @Test
    fun `formats durations cleanly`() {
        assertEquals("0m", ScreenTimeTracker.formatDurationCompact(0))
        assertEquals("<1m", ScreenTimeTracker.formatDurationCompact(42))
        assertEquals("14m", ScreenTimeTracker.formatDurationCompact(14 * 60 + 20))
        assertEquals("1h", ScreenTimeTracker.formatDurationCompact(3600))
        assertEquals("1h 25m", ScreenTimeTracker.formatDurationCompact(85 * 60))
    }
}
