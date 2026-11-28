package com.neosparkx.socialblock

import com.neosparkx.socialblock.widget.DigitalWellbeingWidgetFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DigitalWellbeingWidgetTest {

    @Test
    fun formatsUnderGoalAndOverGoalScreenTime() {
        val under = DigitalWellbeingWidgetFormatter.formatScreenTimeSummary(
            todaySeconds = 42 * 60,
            dailyGoalMinutes = 60,
            usageAccessGranted = true
        )
        assertEquals("42m", under.totalLabel)
        assertEquals("of 1h goal • 18m left", under.subtitle)
        assertEquals("On Track", under.statusBadge)
        assertEquals("70%", under.percentLabel)
        assertEquals(70, under.progressPercent)
        assertFalse(under.isOverGoal)

        val over = DigitalWellbeingWidgetFormatter.formatScreenTimeSummary(
            todaySeconds = 75 * 60,
            dailyGoalMinutes = 60,
            usageAccessGranted = true
        )
        assertEquals("1h 15m", over.totalLabel)
        assertEquals("15m over 1h goal", over.subtitle)
        assertEquals("Over Goal", over.statusBadge)
        assertEquals("125%", over.percentLabel)
        assertEquals(100, over.progressPercent)
        assertTrue(over.isOverGoal)
    }

    @Test
    fun formatsUsageAccessSetupPromptWhenNotGranted() {
        val setup = DigitalWellbeingWidgetFormatter.formatScreenTimeSummary(
            todaySeconds = 0,
            dailyGoalMinutes = 60,
            usageAccessGranted = false
        )
        assertEquals("0m", setup.totalLabel)
        assertEquals("Setup", setup.statusBadge)
        assertEquals(0, setup.progressPercent)
        assertFalse(setup.isOverGoal)
    }

    @Test
    fun formatsBedtimeAndFocusRemainingLabels() {
        assertEquals("10:30 PM", DigitalWellbeingWidgetFormatter.formatMinuteOfDay12h(22 * 60 + 30))
        assertEquals("12:00 AM", DigitalWellbeingWidgetFormatter.formatMinuteOfDay12h(0))
        assertEquals("7:05 AM", DigitalWellbeingWidgetFormatter.formatMinuteOfDay12h(7 * 60 + 5))
        assertEquals("12:15 PM", DigitalWellbeingWidgetFormatter.formatMinuteOfDay12h(12 * 60 + 15))

        assertEquals("25m left", DigitalWellbeingWidgetFormatter.formatMinutesRemainingShort(25L * 60_000L))
        assertEquals("1h 30m left", DigitalWellbeingWidgetFormatter.formatMinutesRemainingShort(90L * 60_000L))
        assertEquals("2h left", DigitalWellbeingWidgetFormatter.formatMinutesRemainingShort(120L * 60_000L))
    }
}
