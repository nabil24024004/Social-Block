package com.neosparkx.socialblock

import com.neosparkx.socialblock.blocker.ServiceHealthChecker
import com.neosparkx.socialblock.ui.components.DeviceSetupGuideProvider
import com.neosparkx.socialblock.ui.components.ShieldPermissionItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Android12CompatibilityTest {

    @Test
    fun versionDetectionIdentifiesAndroid12Through16Accurately() {
        assertTrue(ServiceHealthChecker.isAndroid12Family(31))
        assertTrue(ServiceHealthChecker.isAndroid12Family(32))
        assertFalse(ServiceHealthChecker.isAndroid12Family(33))
        assertFalse(ServiceHealthChecker.isAndroid12Family(35))
        assertFalse(ServiceHealthChecker.isAndroid12Family(36))

        assertEquals("Android 12 (API 31)", ServiceHealthChecker.androidVersionLabel(31))
        assertEquals("Android 12L (API 32)", ServiceHealthChecker.androidVersionLabel(32))
        assertEquals("Android 13 (API 33)", ServiceHealthChecker.androidVersionLabel(33))
        assertEquals("Android 15 (API 35)", ServiceHealthChecker.androidVersionLabel(35))
        assertEquals("Android 16 (API 36)", ServiceHealthChecker.androidVersionLabel(36))
    }

    @Test
    fun setupGuideShowsStrictlyCurrentAndroidVersionOnly() {
        // Android 12 (API 31): shows only Android 12 instructions, zero Android 13/14/15/16 or Restricted Settings references
        val g12 = DeviceSetupGuideProvider.forSdk(31)
        val g12Text = (listOf(g12.sheetTitle, g12.sheetSubtitle, g12.checklistTitle, g12.oemTitle) + g12.checklistBullets + g12.oemBullets).joinToString(" ")
        assertEquals("Android 12 Setup Guide", g12.sheetTitle)
        assertTrue(g12Text.contains("One UI 4"))
        assertTrue(g12Text.contains("MIUI 13"))
        assertTrue(g12Text.contains("Pause app activity if unused"))
        assertFalse(g12Text.contains("Android 13"))
        assertFalse(g12Text.contains("Android 14"))
        assertFalse(g12Text.contains("Android 15"))
        assertFalse(g12Text.contains("Android 16"))
        assertFalse(g12Text.contains("Allow restricted settings"))

        // Android 15 (API 35): shows only Android 15 instructions, zero Android 12/13/14/16 references
        val g15 = DeviceSetupGuideProvider.forSdk(35)
        val g15Text = (listOf(g15.sheetTitle, g15.sheetSubtitle, g15.checklistTitle, g15.oemTitle) + g15.checklistBullets + g15.oemBullets).joinToString(" ")
        assertEquals("Android 15 Setup Guide", g15.sheetTitle)
        assertTrue(g15Text.contains("One UI 7"))
        assertTrue(g15Text.contains("HyperOS 2"))
        assertTrue(g15Text.contains("Allow restricted settings"))
        assertFalse(g15Text.contains("Android 12"))
        assertFalse(g15Text.contains("Android 13"))
        assertFalse(g15Text.contains("Android 14"))
        assertFalse(g15Text.contains("Android 16"))

        // Android 16 (API 36): shows only Android 16 instructions, zero Android 12/13/14/15 references
        val g16 = DeviceSetupGuideProvider.forSdk(36)
        val g16Text = (listOf(g16.sheetTitle, g16.sheetSubtitle, g16.checklistTitle, g16.oemTitle) + g16.checklistBullets + g16.oemBullets).joinToString(" ")
        assertEquals("Android 16 Setup Guide", g16.sheetTitle)
        assertTrue(g16Text.contains("Allow restricted settings"))
        assertFalse(g16Text.contains("Android 12"))
        assertFalse(g16Text.contains("Android 13"))
        assertFalse(g16Text.contains("Android 14"))
        assertFalse(g16Text.contains("Android 15"))
    }

    @Test
    fun permissionStepsTailorToDetectedAndroidVersionWithoutCrossVersionNoise() {
        val appBlockerSteps12 = ShieldPermissionItem.APP_BLOCKER.stepsForSdk(31).joinToString(" ")
        assertTrue(appBlockerSteps12.contains("Downloaded apps"))
        assertFalse(appBlockerSteps12.contains("Android 13"))

        val batterySteps12 = ShieldPermissionItem.BATTERY.stepsForSdk(31).joinToString(" ")
        assertTrue(batterySteps12.contains("Pause app activity if unused"))
        assertTrue(batterySteps12.contains("Android 12"))

        val batterySteps15 = ShieldPermissionItem.BATTERY.stepsForSdk(35).joinToString(" ")
        assertTrue(batterySteps15.contains("Android 15"))
        assertFalse(batterySteps15.contains("Android 12"))
    }
}
