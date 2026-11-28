package com.neosparkx.socialblock

import com.neosparkx.socialblock.model.NativeAppTimerRule
import com.neosparkx.socialblock.ui.components.StrictDisableChallengeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class StrictDisableChallengeTest {

    @Test
    fun challengeRequirementsAreImmutableFiveMinutesAndTenMathProblems() {
        assertEquals(300, StrictDisableChallengeEngine.REQUIRED_WAIT_SECONDS)
        assertEquals(10, StrictDisableChallengeEngine.REQUIRED_MATH_PROBLEMS)

        val problems = StrictDisableChallengeEngine.generateProblems(random = Random(42))
        assertEquals(10, problems.size)
        problems.forEach { p ->
            val expected = if (p.useMultiplyFirst) (p.a * p.c) + p.b else (p.a + p.b) * p.c
            assertEquals(expected, p.answer)
            assertTrue(p.prompt.endsWith("= ?"))
            assertTrue(p.answer > 0)
        }
    }

    @Test
    fun countdownFormatsMinutesAndSecondsCleanly() {
        assertEquals("05:00", StrictDisableChallengeEngine.formatCountdown(300))
        assertEquals("04:59", StrictDisableChallengeEngine.formatCountdown(299))
        assertEquals("01:05", StrictDisableChallengeEngine.formatCountdown(65))
        assertEquals("00:00", StrictDisableChallengeEngine.formatCountdown(0))
        assertEquals("00:00", StrictDisableChallengeEngine.formatCountdown(-12))
    }

    @Test
    fun timerWeakeningDetectorFlagsAnyRelaxationAndAllowsTightening() {
        val active = NativeAppTimerRule(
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

        // Turning off or relaxing any limit -> weakening (requires 5m + 10 math)
        assertTrue(StrictDisableChallengeEngine.isWeakeningTimerRule(active, active.copy(enabled = false)))
        assertTrue(StrictDisableChallengeEngine.isWeakeningTimerRule(active, active.copy(dailyLimitMinutes = 45)))
        assertTrue(StrictDisableChallengeEngine.isWeakeningTimerRule(active, active.copy(dailyLimitMinutes = 0)))
        assertTrue(StrictDisableChallengeEngine.isWeakeningTimerRule(active, active.copy(sessionLimitMinutes = 15)))
        assertTrue(StrictDisableChallengeEngine.isWeakeningTimerRule(active, active.copy(sessionLimitMinutes = 0)))
        assertTrue(StrictDisableChallengeEngine.isWeakeningTimerRule(active, active.copy(cooldownMinutes = 10)))
        assertTrue(StrictDisableChallengeEngine.isWeakeningTimerRule(active, active.copy(cooldownMinutes = 0)))
        assertTrue(StrictDisableChallengeEngine.isWeakeningTimerRule(active, active.copy(maxDailyOpens = 8)))
        assertTrue(StrictDisableChallengeEngine.isWeakeningTimerRule(active, active.copy(maxDailyOpens = 0)))
        assertTrue(StrictDisableChallengeEngine.isWeakeningTimerRule(active.copy(blockAllDay = true), active.copy(blockAllDay = false)))

        // Tightening limits or keeping unchanged -> allowed immediately
        assertFalse(StrictDisableChallengeEngine.isWeakeningTimerRule(active, active))
        assertFalse(StrictDisableChallengeEngine.isWeakeningTimerRule(active, active.copy(dailyLimitMinutes = 20)))
        assertFalse(StrictDisableChallengeEngine.isWeakeningTimerRule(active, active.copy(sessionLimitMinutes = 5)))
        assertFalse(StrictDisableChallengeEngine.isWeakeningTimerRule(active, active.copy(cooldownMinutes = 30)))
        assertFalse(StrictDisableChallengeEngine.isWeakeningTimerRule(active, active.copy(maxDailyOpens = 3)))
        assertFalse(StrictDisableChallengeEngine.isWeakeningTimerRule(active, active.copy(blockAllDay = true)))

        // Editing an already-paused timer -> allowed immediately
        assertFalse(StrictDisableChallengeEngine.isWeakeningTimerRule(active.copy(enabled = false), active.copy(enabled = false, dailyLimitMinutes = 60)))
    }

    @Test
    fun sleepWindowShorteningDetectorHandlesMidnightWrap() {
        // 22:30 -> 07:00 = 8h 30m (510m)
        val bed = 22 * 60 + 30
        val wake = 7 * 60

        // Moving bedtime later (22:45 -> 07:00 = 495m) shortens window
        assertTrue(StrictDisableChallengeEngine.isShorteningSleepWindow(bed, wake, bed + 15, wake))
        // Moving wake earlier (22:30 -> 06:45 = 495m) shortens window
        assertTrue(StrictDisableChallengeEngine.isShorteningSleepWindow(bed, wake, bed, wake - 15))

        // Moving bedtime earlier (22:15 -> 07:00 = 525m) lengthens window
        assertFalse(StrictDisableChallengeEngine.isShorteningSleepWindow(bed, wake, bed - 15, wake))
        // Moving wake later (22:30 -> 07:15 = 525m) lengthens window
        assertFalse(StrictDisableChallengeEngine.isShorteningSleepWindow(bed, wake, bed, wake + 15))
    }
}
