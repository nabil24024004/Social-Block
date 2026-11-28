package com.neosparkx.socialblock

import com.neosparkx.socialblock.model.PlatformWebRules
import com.neosparkx.socialblock.webview.JsScriptAssembler
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FacebookFilterRulesTest {

    @Test
    fun earlyCssStripsReelsCreateWatchAndIsLiveReversible() {
        val rulesOn = PlatformWebRules(
            fbBlockReels = true,
            fbBlockExplore = true,
            fbBlockAds = true,
            fbBlockSuggested = true,
            fbCatchUpScrollWall = true,
            fbBlockStories = true
        )
        val cssOn = JsScriptAssembler.buildFacebookEarlyCss(rulesOn, isKid = false)

        // Strips Create & Reels/Watch tabs while preserving Messenger DM Reels for Scroll-Lock
        assertTrue(cssOn.contains("Create post"))
        assertTrue(cssOn.contains("data-sb-fb-dm"))
        assertTrue(cssOn.contains("/reels"))
        assertTrue(cssOn.contains("data-sb-fb-reel"))
        // Search Mode hides Explore/Watch discovery cards cleanly
        assertTrue(cssOn.contains("data-sb-fb-explore-search"))
        assertTrue(cssOn.contains("data-sb-fb-explore-hidden"))
        // Reversible attribute-driven hiding for Ads, Suggested, Caught-Up wall, and Stories
        assertTrue(cssOn.contains("data-sb-fb-ad"))
        assertTrue(cssOn.contains("data-sb-fb-suggested"))
        assertTrue(cssOn.contains("data-sb-fb-below-wall"))
        assertTrue(cssOn.contains("data-sb-fb-stories"))
        // Removed Facebook-only toggles must not leak into Facebook CSS
        assertFalse(cssOn.contains("data-sb-fb-comment"))
        assertFalse(cssOn.contains("data-sb-fb-caption"))

        // Toggling filters OFF removes their CSS rules cleanly without reloading
        val rulesOff = PlatformWebRules(
            fbBlockReels = false,
            fbBlockExplore = false,
            fbBlockAds = false,
            fbBlockSuggested = false,
            fbCatchUpScrollWall = false,
            fbBlockStories = false
        )
        val cssOff = JsScriptAssembler.buildFacebookEarlyCss(rulesOff, isKid = false)
        assertFalse(cssOff.contains("data-sb-fb-reel=\"1\""))
        assertFalse(cssOff.contains("data-sb-fb-ad=\"1\""))
        assertFalse(cssOff.contains("data-sb-fb-suggested=\"1\""))
        assertFalse(cssOff.contains("data-sb-fb-below-wall=\"1\""))
    }

    @Test
    fun runtimeJsPreventsReloadLoopsResetsBannerAndUsesSafeCardFiltering() {
        val rules = PlatformWebRules(
            fbBlockReels = true,
            fbBlockExplore = true,
            fbBlockAds = true,
            fbBlockSuggested = true,
            fbCatchUpScrollWall = true,
            fbDmScrollLock = true
        )
        val js = JsScriptAssembler.buildFacebookRulesJs(rules, isKid = false)

        // Anti-reload-loop protections: swallows Facebook's auto-fired native_in_feed_unit SPA calls & circuit-breaks redirects
        assertTrue(js.contains("referral_source=native_in_feed_unit"))
        assertTrue(js.contains("shouldSwallowHistoryUrl"))
        assertTrue(js.contains("safeFbRedirect"))
        assertTrue(js.contains("sb_fb_redir_v1"))
        // Must NEVER contain legacy ?sk=h_chr redirect or broad MContainer post-unit selector
        assertFalse(js.contains("sk=h_chr"))
        assertFalse(js.contains("data-mcomponent=\"MContainer\""))
        // Resets native banner stats once per fresh load so counts never jump 27 -> 54 -> 81
        assertTrue(js.contains("type:'reset'"))
        assertTrue(js.contains("findSafeFeedCards"))
        assertTrue(js.contains("isSafeSinglePostCard"))
        // Retains Search Mode, Caught-Up Wall & DM Scroll-Lock
        assertTrue(js.contains("SEARCH MODE ACTIVE"))
        assertTrue(js.contains("you're all caught up"))
        assertTrue(js.contains("triggerDmScrollLock"))
        assertTrue(js.contains("setDmViewerState"))
        val earlyGuard = JsScriptAssembler.buildFacebookEarlyHistoryGuard(rules, isKid = false)
        assertTrue(earlyGuard.contains("fbEarlyHistoryGuarded"))
        assertTrue(earlyGuard.contains("referral_source=native_in_feed_unit"))
        assertTrue(earlyGuard.contains("history.replaceState"))
    }

    @Test
    fun exclusiveNavigationModesHaveDeterministicPrecedence() {
        val conflicted = PlatformWebRules(
            fbDmsOnly = true,
            fbMarketplaceMode = true,
            fbHideHome = true
        )
        val js = JsScriptAssembler.buildFacebookRulesJs(conflicted, isKid = false)
        assertTrue(js.contains("dmsOnly: true"))
        assertTrue(js.contains("marketplaceMode: false"))
        assertTrue(js.contains("hideHome: false"))
    }
}
