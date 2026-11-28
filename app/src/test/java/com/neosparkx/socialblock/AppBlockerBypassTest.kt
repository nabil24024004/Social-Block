package com.neosparkx.socialblock

import com.neosparkx.socialblock.blocker.MultiWindowBypassDetector
import com.neosparkx.socialblock.blocker.VisibleAppWindow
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
    }

    @Test
    fun detectsFloatingPopupOrSingleSplitPaneWhileRecentsPickerIsOpen() {
        val popupFacebook = VisibleAppWindow(
            packageName = "com.facebook.katana",
            width = 840,
            height = 1200
        )
        assertTrue(
            MultiWindowBypassDetector.isMultiWindowOrConstrained(
                visibleWindows = listOf(popupFacebook),
                blockedWindow = popupFacebook,
                screenWidth = 1080,
                screenHeight = 2400
            )
        )
    }

    @Test
    fun detectsPictureInPictureWindow() {
        val pipYoutube = VisibleAppWindow(
            packageName = "com.google.android.youtube",
            width = 440,
            height = 300,
            isPictureInPicture = true
        )
        assertTrue(
            MultiWindowBypassDetector.isMultiWindowOrConstrained(
                visibleWindows = listOf(pipYoutube),
                blockedWindow = pipYoutube,
                screenWidth = 1080,
                screenHeight = 2400
            )
        )
    }

    @Test
    fun recognizesNormalFullscreenSingleWindow() {
        val fullscreenInstagram = VisibleAppWindow(
            packageName = "com.instagram.android",
            width = 1080,
            height = 2400
        )
        assertFalse(
            MultiWindowBypassDetector.isMultiWindowOrConstrained(
                visibleWindows = listOf(fullscreenInstagram),
                blockedWindow = fullscreenInstagram,
                screenWidth = 1080,
                screenHeight = 2400
            )
        )
    }

    @Test
    fun doesNotFalseTriggerDuringNormalFullscreenActivityTransition() {
        val fullscreenBlocked = VisibleAppWindow(
            packageName = "com.google.android.youtube",
            width = 1080,
            height = 2400
        )
        val fullscreenBlocker = VisibleAppWindow(
            packageName = "com.neosparkx.socialblock",
            width = 1080,
            height = 2400
        )
        assertFalse(
            MultiWindowBypassDetector.isMultiWindowOrConstrained(
                visibleWindows = listOf(fullscreenBlocked, fullscreenBlocker),
                blockedWindow = fullscreenBlocked,
                screenWidth = 1080,
                screenHeight = 2400
            )
        )
    }
}
