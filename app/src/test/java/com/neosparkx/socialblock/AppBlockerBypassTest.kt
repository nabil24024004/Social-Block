package com.neosparkx.socialblock

import com.neosparkx.socialblock.blocker.AppBlockerService
import com.neosparkx.socialblock.blocker.BlockedWindowMode
import com.neosparkx.socialblock.blocker.MultiWindowBypassDetector
import com.neosparkx.socialblock.blocker.PopupEscapeController
import com.neosparkx.socialblock.blocker.VisibleAppWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppBlockerBypassTest {

    @Test
    fun detectsSplitScreenTopAndBottomPanes() {
        val facebookTop = VisibleAppWindow(
            packageName = "com.facebook.katana",
            width = 1080,
            height = 1180
        )
        val calculatorBottom = VisibleAppWindow(
            packageName = "com.sec.android.app.popupcalculator",
            width = 1080,
            height = 1180
        )
        assertTrue(
            MultiWindowBypassDetector.isMultiWindowOrConstrained(
                visibleWindows = listOf(facebookTop, calculatorBottom),
                blockedWindow = facebookTop,
                screenWidth = 1080,
                screenHeight = 2400
            )
        )
        assertEquals(
            BlockedWindowMode.SPLIT_SCREEN,
            MultiWindowBypassDetector.classifyBlockedWindow(facebookTop, 1080, 2400)
        )
    }

    @Test
    fun detectsFloatingPopupAndPictureInPictureAsFloatingMode() {
        val popupFacebook = VisibleAppWindow(
            packageName = "com.facebook.katana",
            width = 840,
            height = 1200
        )
        assertEquals(
            BlockedWindowMode.FLOATING_PIP_OR_POPUP,
            MultiWindowBypassDetector.classifyBlockedWindow(popupFacebook, 1080, 2400)
        )

        val pipYoutube = VisibleAppWindow(
            packageName = "com.google.android.youtube",
            width = 440,
            height = 300,
            isPictureInPicture = true
        )
        assertEquals(
            BlockedWindowMode.FLOATING_PIP_OR_POPUP,
            MultiWindowBypassDetector.classifyBlockedWindow(pipYoutube, 1080, 2400)
        )
        assertTrue(MultiWindowBypassDetector.isMeaningfulAppWindow(pipYoutube, density = 3f))
    }

    @Test
    fun ignoresTinyGhostHandlesAndUnrelatedConstrainedWindows() {
        val tinyEdgeHandle = VisibleAppWindow(
            packageName = "com.example.helper",
            width = 36,
            height = 420
        )
        assertFalse(MultiWindowBypassDetector.isMeaningfulAppWindow(tinyEdgeHandle, density = 3f))

        // Fullscreen blocked app with a small unrelated floating bubble on screen must stay FULLSCREEN
        val fullscreenInstagram = VisibleAppWindow(
            packageName = "com.instagram.android",
            width = 1080,
            height = 2400
        )
        val unrelatedSmallPopup = VisibleAppWindow(
            packageName = "com.example.bubble",
            width = 400,
            height = 400
        )
        assertFalse(
            MultiWindowBypassDetector.isMultiWindowOrConstrained(
                visibleWindows = listOf(fullscreenInstagram, unrelatedSmallPopup),
                blockedWindow = fullscreenInstagram,
                screenWidth = 1080,
                screenHeight = 2400
            )
        )
        assertEquals(
            BlockedWindowMode.FULLSCREEN,
            MultiWindowBypassDetector.classifyBlockedWindow(fullscreenInstagram, 1080, 2400)
        )
    }

    @Test
    fun escapeControllerPreventsHomeSpamAndHonorsAllSafeEscapeWindows() {
        val controller = PopupEscapeController()
        val now = 100_000L
        val yt = "com.google.android.youtube"

        // 1. NEVER allow automatic GLOBAL_ACTION_HOME for floating PiP/Pop-Up windows
        assertFalse(controller.canAutoCollapseWithHome(BlockedWindowMode.FLOATING_PIP_OR_POPUP, yt, now))

        // 2. Allow at most ONE automatic HOME collapse for Split-Screen within cooldown window
        assertTrue(controller.canAutoCollapseWithHome(BlockedWindowMode.SPLIT_SCREEN, yt, now))
        assertFalse(controller.canAutoCollapseWithHome(BlockedWindowMode.SPLIT_SCREEN, yt, now + 900L))
        assertFalse(controller.canAutoCollapseWithHome(BlockedWindowMode.SPLIT_SCREEN, yt, now + 4_000L))
        assertTrue(controller.canAutoCollapseWithHome(BlockedWindowMode.SPLIT_SCREEN, yt, now + 8_500L))

        // 3. Manual 12s Pop-Up Close grace suppresses overlay for 12s and clears immediately once closed
        controller.beginManualDismissGrace(yt, now)
        assertTrue(controller.shouldSuppressBlocking(yt, now + 5_000L, settingsWindowVisible = false, blockedActivityVisible = false))
        assertEquals(7, controller.manualDismissRemainingSeconds(now + 5_000L))
        assertFalse(controller.shouldSuppressBlocking(yt, now + 12_500L, settingsWindowVisible = false, blockedActivityVisible = false))

        controller.beginManualDismissGrace(yt, now + 20_000L)
        assertTrue(controller.clearManualDismissIfExpiredOrCleared(blockedPkgStillVisible = false, nowMs = now + 22_000L))
        assertEquals(0, controller.manualDismissRemainingSeconds(now + 22_000L))

        // 4. Force Stop grace suppresses while Settings launches AND whenever Settings is visible
        controller.beginForceStopGrace(yt, now + 30_000L)
        assertTrue(controller.shouldSuppressBlocking(yt, now + 31_000L, settingsWindowVisible = false, blockedActivityVisible = false))
        assertTrue(controller.shouldSuppressBlocking(yt, now + 40_000L, settingsWindowVisible = true, blockedActivityVisible = false))

        // 5. BlockedAppActivity visibility always suppresses Pop-Up overlay (never overlaps Hard Mode screen)
        assertTrue(controller.shouldSuppressBlocking(yt, now + 60_000L, settingsWindowVisible = false, blockedActivityVisible = true))

        // 6. Floating Pop-Up sitting ON TOP of unfocused SocialBlock/BlockedAppActivity must NOT be suppressed
        assertFalse(controller.shouldSuppressBlocking(yt, now + 60_000L, settingsWindowVisible = false, blockedActivityVisible = false))
    }

    @Test
    fun ignoresSamsungAndSystemFloatingUtilitiesDuringSleepLock() {
        assertTrue(AppBlockerService.isIgnoredSystemOrUtilityPackage("com.samsung.android.app.cocktailbarservice"))
        assertTrue(AppBlockerService.isIgnoredSystemOrUtilityPackage("com.samsung.android.sidegesturepad"))
        assertTrue(AppBlockerService.isIgnoredSystemOrUtilityPackage("com.android.settings"))
        assertTrue(AppBlockerService.isIgnoredSystemOrUtilityPackage("com.google.android.permissioncontroller"))
        assertTrue(AppBlockerService.isIgnoredSystemOrUtilityPackage("com.google.android.gms"))

        // Real social/media apps remain blockable
        assertFalse(AppBlockerService.isIgnoredSystemOrUtilityPackage("com.google.android.youtube"))
        assertFalse(AppBlockerService.isIgnoredSystemOrUtilityPackage("com.instagram.android"))
        assertFalse(AppBlockerService.isIgnoredSystemOrUtilityPackage("com.facebook.katana"))
    }
}
