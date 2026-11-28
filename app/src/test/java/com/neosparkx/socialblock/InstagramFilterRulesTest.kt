package com.neosparkx.socialblock

import com.neosparkx.socialblock.model.PlatformWebRules
import com.neosparkx.socialblock.webview.JsScriptAssembler
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstagramFilterRulesTest {

    @Test
    fun earlyCssStripsReelsCreateAndEnablesExploreSearchModeWithoutHidingExploreLink() {
        val rules = PlatformWebRules(
            igBlockReels = true,
            igBlockExplore = true,
            igHideComments = true,
            igHideCaptions = true
        )
        val css = JsScriptAssembler.buildInstagramEarlyCss(rules, isKid = false)

        // Strips Reels & Create tabs
        assertTrue(css.contains("New post"))
        assertTrue(css.contains("/reels/"))
        // Search Mode hides Explore grid via data-sb-explore-search & data-sb-explore-hidden rather than removing search link
        assertTrue(css.contains("data-sb-explore-search"))
        assertTrue(css.contains("data-sb-explore-hidden"))
        assertFalse(css.contains("a[href*=\\\"/explore\\\"] { display: none"))
        // Pro settings: Hide comments & Hide captions
        assertTrue(css.contains("data-sb-comment-el"))
        assertTrue(css.contains("data-sb-caption"))
    }

    @Test
    fun runtimeJsIncludesFavoritesStoryAdsCaughtUpWallAndDmScrollLock() {
        val rules = PlatformWebRules(
            igBlockReels = true,
            igBlockExplore = true,
            igFavoritesOnly = true,
            igBlockAds = true,
            igBlockSuggested = true,
            igBlockStoryAds = true,
            igHideComments = true,
            igHideCaptions = true,
            igCatchUpScrollWall = true,
            igDmScrollLock = true
        )
        val js = JsScriptAssembler.buildInstagramRulesJs(rules, isKid = false)

        assertTrue(js.contains("favoritesOnly: true"))
        assertTrue(js.contains("variant=favorites"))
        assertTrue(js.contains("blockStoryAds: true"))
        assertTrue(js.contains("skipStoryAdsIfNeeded"))
        assertTrue(js.contains("hideComments: true"))
        assertTrue(js.contains("hideCaptions: true"))
        assertTrue(js.contains("catchUpWall: true"))
        assertTrue(js.contains("you're all caught up"))
        assertTrue(js.contains("dmScrollLock: true"))
        assertTrue(js.contains("triggerDmScrollLock"))
        assertTrue(js.contains("setDmViewerState"))
        assertTrue(js.contains("SEARCH MODE ACTIVE"))
    }
}
