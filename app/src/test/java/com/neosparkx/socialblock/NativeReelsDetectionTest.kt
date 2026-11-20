package com.neosparkx.socialblock.blocker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeReelsDetectionTest {

    @Test
    fun `detects Facebook full-screen Reels right-edge vertical action rail`() {
        val anchors = listOf(
            ActionButtonAnchor(ActionKind.LIKE, centerX = 1005, centerY = 1480),
            ActionButtonAnchor(ActionKind.COMMENT, centerX = 1005, centerY = 1650),
            ActionButtonAnchor(ActionKind.SHARE, centerX = 1005, centerY = 1820),
            ActionButtonAnchor(ActionKind.SAVE, centerX = 1005, centerY = 1990)
        )
        assertTrue(
            NativeReelsBlockerService.isVerticalRightRailLayout(
                anchors = anchors,
                screenWidthPx = 1080,
                hasBottomCommentComposer = true
            )
        )
    }

    @Test
    fun `does not match horizontal Facebook feed post action bar`() {
        val horizontalPost = listOf(
            ActionButtonAnchor(ActionKind.LIKE, centerX = 180, centerY = 1520),
            ActionButtonAnchor(ActionKind.COMMENT, centerX = 540, centerY = 1520),
            ActionButtonAnchor(ActionKind.SHARE, centerX = 900, centerY = 1520)
        )
        assertFalse(
            NativeReelsBlockerService.isVerticalRightRailLayout(
                anchors = horizontalPost,
                screenWidthPx = 1080,
                hasBottomCommentComposer = false
            )
        )
    }

    @Test
    fun `detects Comment-Share-Save rail even when Like label is omitted`() {
        val anchors = listOf(
            ActionButtonAnchor(ActionKind.COMMENT, centerX = 1010, centerY = 1640),
            ActionButtonAnchor(ActionKind.SHARE, centerX = 1010, centerY = 1810),
            ActionButtonAnchor(ActionKind.SAVE, centerX = 1010, centerY = 1980)
        )
        assertTrue(
            NativeReelsBlockerService.isVerticalRightRailLayout(
                anchors = anchors,
                screenWidthPx = 1080,
                hasBottomCommentComposer = false
            )
        )
    }

    @Test
    fun `classifies Facebook accessibility count descriptions accurately`() {
        assertEquals(ActionKind.LIKE, NativeReelsBlockerService.classifyReelActionNode("7.9k likes", ""))
        assertEquals(ActionKind.COMMENT, NativeReelsBlockerService.classifyReelActionNode("191 comments, button", ""))
        assertEquals(ActionKind.SHARE, NativeReelsBlockerService.classifyReelActionNode("36 shares", ""))
        assertEquals(ActionKind.SAVE, NativeReelsBlockerService.classifyReelActionNode("466 saves", ""))
    }
}
