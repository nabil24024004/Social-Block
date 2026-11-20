package com.neosparkx.socialblock.data

import com.neosparkx.socialblock.model.DaySleepWindow
import java.time.DayOfWeek
import java.time.LocalDateTime

enum class SleepPhase {
    AWAKE,
    WIND_DOWN,
    SLEEP_LOCKED,
    MORNING_LOCK
}

data class SleepEvaluation(
    val phase: SleepPhase,
    val minutesUntilTransition: Int,
    val activeWindow: DaySleepWindow?
)

/**
 * Pure Kotlin sleep & schedule window evaluator handling overnight rollover (e.g., 22:30 -> 07:00),
 * wind-down pre-bedtime window, morning wake lock window, and per-day custom schedules.
 */
object ScheduleCalculator {

    private const val MINUTES_PER_DAY = 24 * 60

    fun isMinuteInWindow(minuteOfDay: Int, startMinute: Int, endMinute: Int): Boolean {
        val m = ((minuteOfDay % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
        val s = ((startMinute % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
        val e = ((endMinute % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
        return if (s == e) {
            false
        } else if (s < e) {
            m in s until e
        } else {
            // Overnight window crossing midnight
            m >= s || m < e
        }
    }

    fun minutesUntil(fromMinute: Int, targetMinute: Int): Int {
        val diff = ((targetMinute - fromMinute) % MINUTES_PER_DAY + MINUTES_PER_DAY) % MINUTES_PER_DAY
        return if (diff == 0) MINUTES_PER_DAY else diff
    }

    fun evaluateSleep(
        now: LocalDateTime,
        sleepEnabled: Boolean,
        perDaySchedule: List<DaySleepWindow>,
        windDownMinutes: Int,
        morningLockEnabled: Boolean,
        morningLockMinutes: Int
    ): SleepEvaluation {
        if (!sleepEnabled || perDaySchedule.isEmpty()) {
            return SleepEvaluation(SleepPhase.AWAKE, 0, null)
        }

        val todayDow = now.dayOfWeek.value // 1=Mon..7=Sun
        val yesterdayDow = now.minusDays(1).dayOfWeek.value
        val nowMinute = now.hour * 60 + now.minute

        val todayWindow = perDaySchedule.firstOrNull { it.dayOfWeek == todayDow }
        val yesterdayWindow = perDaySchedule.firstOrNull { it.dayOfWeek == yesterdayDow }

        // 1. Check if we are in the early-morning tail of yesterday's overnight sleep window
        if (yesterdayWindow != null && yesterdayWindow.enabled && yesterdayWindow.bedtimeMinutes > yesterdayWindow.wakeMinutes) {
            if (nowMinute < yesterdayWindow.wakeMinutes) {
                return SleepEvaluation(
                    phase = SleepPhase.SLEEP_LOCKED,
                    minutesUntilTransition = yesterdayWindow.wakeMinutes - nowMinute,
                    activeWindow = yesterdayWindow
                )
            }
            if (morningLockEnabled && morningLockMinutes > 0) {
                val morningEnd = (yesterdayWindow.wakeMinutes + morningLockMinutes) % MINUTES_PER_DAY
                if (isMinuteInWindow(nowMinute, yesterdayWindow.wakeMinutes, morningEnd)) {
                    return SleepEvaluation(
                        phase = SleepPhase.MORNING_LOCK,
                        minutesUntilTransition = minutesUntil(nowMinute, morningEnd),
                        activeWindow = yesterdayWindow
                    )
                }
            }
        }

        // 2. Check today's sleep window
        if (todayWindow != null && todayWindow.enabled) {
            if (todayWindow.bedtimeMinutes > todayWindow.wakeMinutes) {
                // Overnight starting tonight
                if (nowMinute >= todayWindow.bedtimeMinutes) {
                    return SleepEvaluation(
                        phase = SleepPhase.SLEEP_LOCKED,
                        minutesUntilTransition = minutesUntil(nowMinute, todayWindow.wakeMinutes),
                        activeWindow = todayWindow
                    )
                }
            } else if (todayWindow.bedtimeMinutes < todayWindow.wakeMinutes) {
                // Same-day sleep window (e.g. 01:00 -> 08:00)
                if (nowMinute in todayWindow.bedtimeMinutes until todayWindow.wakeMinutes) {
                    return SleepEvaluation(
                        phase = SleepPhase.SLEEP_LOCKED,
                        minutesUntilTransition = todayWindow.wakeMinutes - nowMinute,
                        activeWindow = todayWindow
                    )
                }
                if (morningLockEnabled && morningLockMinutes > 0) {
                    val morningEnd = (todayWindow.wakeMinutes + morningLockMinutes) % MINUTES_PER_DAY
                    if (isMinuteInWindow(nowMinute, todayWindow.wakeMinutes, morningEnd)) {
                        return SleepEvaluation(
                            phase = SleepPhase.MORNING_LOCK,
                            minutesUntilTransition = minutesUntil(nowMinute, morningEnd),
                            activeWindow = todayWindow
                        )
                    }
                }
            }

            // 3. Check wind-down window right before today's bedtime
            if (windDownMinutes > 0) {
                val windStart = ((todayWindow.bedtimeMinutes - windDownMinutes) % MINUTES_PER_DAY + MINUTES_PER_DAY) % MINUTES_PER_DAY
                if (isMinuteInWindow(nowMinute, windStart, todayWindow.bedtimeMinutes)) {
                    return SleepEvaluation(
                        phase = SleepPhase.WIND_DOWN,
                        minutesUntilTransition = minutesUntil(nowMinute, todayWindow.bedtimeMinutes),
                        activeWindow = todayWindow
                    )
                }
            }

            return SleepEvaluation(
                phase = SleepPhase.AWAKE,
                minutesUntilTransition = minutesUntil(nowMinute, todayWindow.bedtimeMinutes),
                activeWindow = todayWindow
            )
        }

        return SleepEvaluation(SleepPhase.AWAKE, 0, todayWindow)
    }

    fun formatMinutesOfDay(minuteOfDay: Int): String {
        val norm = ((minuteOfDay % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
        val h24 = norm / 60
        val m = norm % 60
        val amPm = if (h24 < 12) "AM" else "PM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return "%d:%02d %s".format(h12, m, amPm)
    }

    fun shortDayLabel(dayOfWeek: Int): String = when (DayOfWeek.of(dayOfWeek.coerceIn(1, 7))) {
        DayOfWeek.MONDAY -> "M"
        DayOfWeek.TUESDAY -> "T"
        DayOfWeek.WEDNESDAY -> "W"
        DayOfWeek.THURSDAY -> "T"
        DayOfWeek.FRIDAY -> "F"
        DayOfWeek.SATURDAY -> "S"
        DayOfWeek.SUNDAY -> "S"
    }

    fun defaultWeekSchedule(bedtimeMinutes: Int = 22 * 60 + 30, wakeMinutes: Int = 7 * 60): List<DaySleepWindow> =
        (1..7).map { DaySleepWindow(dayOfWeek = it, enabled = true, bedtimeMinutes = bedtimeMinutes, wakeMinutes = wakeMinutes) }
}
