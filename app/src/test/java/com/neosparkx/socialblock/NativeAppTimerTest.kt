package com.neosparkx.socialblock

import com.neosparkx.socialblock.blocker.BlockedAppActivity
import com.neosparkx.socialblock.blocker.NativeAppTimerEvaluator
import com.neosparkx.socialblock.data.RawUsageEvent
import com.neosparkx.socialblock.data.ScreenTimeTracker
import com.neosparkx.socialblock.model.NativeAppTimerRule
import com.neosparkx.socialblock.ui.components.NativeAppTimerSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeAppTimerTest {

    @Test
    fun evaluatorEnforcesAlwaysLockCooldownDailyLimitOpensAndSessionCap() {
        val now = 1_700_000_000_000L
        val baseRule = NativeAppTimerRule(
            packageName = "com.instagram.android",
            appLabel = "Instagram",
            enabled = true,
            dailyLimitMinutes = 30,
            sessionLimitMinutes = 10,
            cooldownMinutes = 15,
            maxDailyOpens = 5,
            blockAllDay = false,
            strictMode = true
        )

        // Within all limits -> allowed
        assertNull(
            NativeAppTimerEvaluator.evaluate(
                rule = baseRule,
                todayUsedSeconds = 12 * 60,
                todayOpens = 3,
                currentSessionSeconds = 5 * 60,
                cooldownUntilMillis = 0L,
                nowMillis = now,
                globalHardMode = false
            )
        )

        // Daily limit reached -> REASON_DAILY_LIMIT with strict hardMode
        val dailyHit = NativeAppTimerEvaluator.evaluate(
            rule = baseRule,
            todayUsedSeconds = 30 * 60,
            todayOpens = 2,
            currentSessionSeconds = 4 * 60,
            cooldownUntilMillis = 0L,
            nowMillis = now,
            globalHardMode = false
        )
        assertNotNull(dailyHit)
        assertEquals(BlockedAppActivity.REASON_DAILY_LIMIT, dailyHit!!.reason)
        assertTrue(dailyHit.hardMode)

        // Session cap hit -> REASON_SESSION_LIMIT and triggers cooldown
        val sessionHit = NativeAppTimerEvaluator.evaluate(
            rule = baseRule,
            todayUsedSeconds = 15 * 60,
            todayOpens = 2,
            currentSessionSeconds = 10 * 60,
            cooldownUntilMillis = 0L,
            nowMillis = now,
            globalHardMode = false
        )
        assertNotNull(sessionHit)
        assertEquals(BlockedAppActivity.REASON_SESSION_LIMIT, sessionHit!!.reason)
        assertTrue(sessionHit.shouldStartCooldown)

        // Active cooldown -> REASON_COOLDOWN with remaining minutes
        val cooldownHit = NativeAppTimerEvaluator.evaluate(
            rule = baseRule,
            todayUsedSeconds = 15 * 60,
            todayOpens = 2,
            currentSessionSeconds = 0,
            cooldownUntilMillis = now + 8 * 60_000L,
            nowMillis = now,
            globalHardMode = false
        )
        assertNotNull(cooldownHit)
        assertEquals(BlockedAppActivity.REASON_COOLDOWN, cooldownHit!!.reason)
        assertEquals(8, cooldownHit.remainingMinutes)

        // Daily open cap exceeded -> REASON_OPEN_LIMIT
        val openHit = NativeAppTimerEvaluator.evaluate(
            rule = baseRule,
            todayUsedSeconds = 5 * 60,
            todayOpens = 6,
            currentSessionSeconds = 30,
            cooldownUntilMillis = 0L,
            nowMillis = now,
            globalHardMode = false
        )
        assertNotNull(openHit)
        assertEquals(BlockedAppActivity.REASON_OPEN_LIMIT, openHit!!.reason)

        // Disabled rule -> always allowed
        assertNull(
            NativeAppTimerEvaluator.evaluate(
                rule = baseRule.copy(enabled = false, blockAllDay = true),
                todayUsedSeconds = 99999,
                todayOpens = 99,
                currentSessionSeconds = 9999,
                cooldownUntilMillis = now + 99999,
                nowMillis = now,
                globalHardMode = true
            )
        )
    }

    @Test
    fun perPackageUsageAggregatorCountsSecondsDebouncedOpensAndCurrentSession() {
        val dayStart = 1_700_000_000_000L
        val pkg = "com.example.game"
        val events = listOf(
            // Session 1: 120s
            RawUsageEvent(pkg, "Main", ScreenTimeTracker.EVT_ACTIVITY_RESUMED, dayStart + 10_000L),
            RawUsageEvent(pkg, "Main", ScreenTimeTracker.EVT_ACTIVITY_PAUSED, dayStart + 130_000L),
            // Quick reopen within 5s -> debounced as same open, adds 60s
            RawUsageEvent(pkg, "Main", ScreenTimeTracker.EVT_ACTIVITY_RESUMED, dayStart + 135_000L),
            RawUsageEvent(pkg, "Main", ScreenTimeTracker.EVT_ACTIVITY_PAUSED, dayStart + 195_000L),
            // Session 2 after 2 min break -> counts as open #2, still open at nowMs (90s active)
            RawUsageEvent(pkg, "Main", ScreenTimeTracker.EVT_ACTIVITY_RESUMED, dayStart + 315_000L)
        )
        val nowMs = dayStart + 405_000L
        val map = ScreenTimeTracker.aggregatePackagesUsageToday(
            events = events,
            targetPackages = setOf(pkg),
            startOfDayMs = dayStart,
            nowMs = nowMs,
            isScreenInteractive = true
        )
        val stat = map[pkg]!!
        assertEquals(270, stat.todaySeconds) // 120 + 60 + 90
        assertEquals(2, stat.todayOpens)     // debounced rapid reopen
        assertEquals(90, stat.currentSessionSeconds)
    }

    @Test
    fun summaryBuildsReadableConstraintTags() {
        val rule = NativeAppTimerRule(
            packageName = "com.facebook.katana",
            appLabel = "Facebook",
            enabled = true,
            dailyLimitMinutes = 45,
            sessionLimitMinutes = 10,
            cooldownMinutes = 15,
            maxDailyOpens = 8
        )
        assertTrue(rule.strictMode)
        val tags = NativeAppTimerSummary.buildConstraintTags(rule)
        assertEquals(listOf("45m/day", "10m session", "15m break", "8 opens/day"), tags)
    }

    @Test
    fun evaluatorAlwaysEnforcesStrictLockHardMode() {
        val now = 1_700_000_000_000L
        val nonStrictLegacyRule = NativeAppTimerRule(
            packageName = "com.instagram.android",
            appLabel = "Instagram",
            enabled = true,
            dailyLimitMinutes = 15,
            sessionLimitMinutes = 5,
            cooldownMinutes = 10,
            maxDailyOpens = 3,
            blockAllDay = false,
            strictMode = false
        )

        val dailyHit = NativeAppTimerEvaluator.evaluate(
            rule = nonStrictLegacyRule,
            todayUsedSeconds = 15 * 60,
            todayOpens = 1,
            currentSessionSeconds = 60,
            cooldownUntilMillis = 0L,
            nowMillis = now,
            globalHardMode = false
        )
        assertNotNull(dailyHit)
        assertTrue(dailyHit!!.hardMode)

        val alwaysHit = NativeAppTimerEvaluator.evaluate(
            rule = nonStrictLegacyRule.copy(blockAllDay = true),
            todayUsedSeconds = 0,
            todayOpens = 0,
            currentSessionSeconds = 0,
            cooldownUntilMillis = 0L,
            nowMillis = now,
            globalHardMode = false
        )
        assertNotNull(alwaysHit)
        assertTrue(alwaysHit!!.hardMode)
    }
}
