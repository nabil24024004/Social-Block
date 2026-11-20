package com.neosparkx.socialblock

import com.neosparkx.socialblock.ui.adaptive.AdaptiveWindowInfo
import com.neosparkx.socialblock.ui.adaptive.WindowWidthClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutTest {

    @Test
    fun compactPhoneAndFoldedOuterScreenUseBottomBarSingleColumn() {
        val galaxyS24 = AdaptiveWindowInfo.fromDimensions(widthDp = 412, heightDp = 915)
        assertEquals(WindowWidthClass.COMPACT, galaxyS24.widthClass)
        assertFalse(galaxyS24.useNavigationRail)
        assertFalse(galaxyS24.useTwoPaneLayout)
        assertFalse(galaxyS24.useExpandedSidebar)

        val foldedOuterCover = AdaptiveWindowInfo.fromDimensions(widthDp = 344, heightDp = 882)
        assertEquals(WindowWidthClass.COMPACT, foldedOuterCover.widthClass)
        assertFalse(foldedOuterCover.useNavigationRail)
        assertFalse(foldedOuterCover.useTwoPaneLayout)
    }

    @Test
    fun unfoldedFoldableUsesNavigationRailAndTwoPaneAbove700dp() {
        val squareFoldable = AdaptiveWindowInfo.fromDimensions(widthDp = 720, heightDp = 720)
        assertEquals(WindowWidthClass.MEDIUM, squareFoldable.widthClass)
        assertTrue(squareFoldable.useNavigationRail)
        assertTrue(squareFoldable.useTwoPaneLayout)
        assertFalse(squareFoldable.useExpandedSidebar)

        val fourByThreeFoldable = AdaptiveWindowInfo.fromDimensions(widthDp = 820, heightDp = 615)
        assertEquals(WindowWidthClass.MEDIUM, fourByThreeFoldable.widthClass)
        assertTrue(fourByThreeFoldable.useNavigationRail)
        assertTrue(fourByThreeFoldable.useTwoPaneLayout)
    }

    @Test
    fun tenInchLandscapeTabletUsesExpandedSidebarAndTwoPane() {
        val tablet10 = AdaptiveWindowInfo.fromDimensions(widthDp = 1280, heightDp = 800)
        assertEquals(WindowWidthClass.EXPANDED, tablet10.widthClass)
        assertTrue(tablet10.useNavigationRail)
        assertTrue(tablet10.useExpandedSidebar)
        assertTrue(tablet10.useTwoPaneLayout)
    }
}
