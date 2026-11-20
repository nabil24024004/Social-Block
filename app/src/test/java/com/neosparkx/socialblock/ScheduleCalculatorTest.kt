package com.neosparkx.socialblock

import com.neosparkx.socialblock.data.ScheduleCalculator
import com.neosparkx.socialblock.data.SleepPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class ScheduleCalculatorTest {

    @Test
    fun overnightWindowHandlesMidnightRollover() {
        val schedule = ScheduleCalculator.defaultWeekSchedule(
            bedtimeMinutes = 22 * 60 + 30, // 22:30
            wakeMinutes = 7 * 60           // 07:00
        )

        // 22:10 -> within 30m wind-down
        val wind = ScheduleCalculator.evaluateSleep(
            now = LocalDateTime.of(2026, 11, 20, 22, 10),
            sleepEnabled = true,
            perDaySchedule = schedule,
            windDownMinutes = 30,
            morningLockEnabled = true,
            morningLockMinutes = 30
        )
        assertEquals(SleepPhase.WIND_DOWN, wind.phase)
        assertEquals(20, wind.minutesUntilTransition)

        // 23:15 -> sleep locked
        val lateNight = ScheduleCalculator.evaluateSleep(
            now = LocalDateTime.of(2026, 11, 20, 23, 15),
            sleepEnabled = true,
            perDaySchedule = schedule,
            windDownMinutes = 30,
            morningLockEnabled = true,
            morningLockMinutes = 30
        )
        assertEquals(SleepPhase.SLEEP_LOCKED, lateNight.phase)

        // 03:30 next morning -> still sleep locked via yesterday's overnight rollover
        val earlyMorning = ScheduleCalculator.evaluateSleep(
            now = LocalDateTime.of(2026, 11, 21, 3, 30),
            sleepEnabled = true,
            perDaySchedule = schedule,
            windDownMinutes = 30,
            morningLockEnabled = true,
            morningLockMinutes = 30
        )
        assertEquals(SleepPhase.SLEEP_LOCKED, earlyMorning.phase)
        assertEquals(210, earlyMorning.minutesUntilTransition)

        // 07:15 -> morning lock active (30m buffer after 07:00)
        val morning = ScheduleCalculator.evaluateSleep(
            now = LocalDateTime.of(2026, 11, 21, 7, 15),
            sleepEnabled = true,
            perDaySchedule = schedule,
            windDownMinutes = 30,
            morningLockEnabled = true,
            morningLockMinutes = 30
        )
        assertEquals(SleepPhase.MORNING_LOCK, morning.phase)
        assertEquals(15, morning.minutesUntilTransition)

        // 14:00 -> awake
        val afternoon = ScheduleCalculator.evaluateSleep(
            now = LocalDateTime.of(2026, 11, 21, 14, 0),
            sleepEnabled = true,
            perDaySchedule = schedule,
            windDownMinutes = 30,
            morningLockEnabled = true,
            morningLockMinutes = 30
        )
        assertEquals(SleepPhase.AWAKE, afternoon.phase)
    }

    @Test
    fun minuteInWindowWorksForStandardAndOvernight() {
        assertTrue(ScheduleCalculator.isMinuteInWindow(23 * 60, 22 * 60, 7 * 60))
        assertTrue(ScheduleCalculator.isMinuteInWindow(2 * 60, 22 * 60, 7 * 60))
        assertFalse(ScheduleCalculator.isMinuteInWindow(12 * 60, 22 * 60, 7 * 60))
        assertTrue(ScheduleCalculator.isMinuteInWindow(10 * 60, 9 * 60, 17 * 60))
    }
}
