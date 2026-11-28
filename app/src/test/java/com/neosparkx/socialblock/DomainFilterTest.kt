package com.neosparkx.socialblock

import com.neosparkx.socialblock.blocker.DomainFilter
import com.neosparkx.socialblock.model.WebBlockerCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainFilterTest {

    private val sampleJson = """
        {
          "adult": ["pornhub.com", "xvideos.com", "onlyfans.com"],
          "gambling": ["bet365.com", "stake.com"],
          "gaming": ["twitch.tv"],
          "sports_betting": ["draftkings.com"]
        }
    """.trimIndent()

    @Test
    fun socialMediaCategoryRemovedFromWebBlockerCategories() {
        val keys = WebBlockerCategory.entries.map { it.jsonKey }.toSet()
        assertFalse("social" in keys)
        assertEquals(
            setOf("adult", "gambling", "gaming", "sports_betting"),
            keys
        )
    }

    @Test
    fun matchesExactSubdomainAndCustomDomains() {
        val filter = DomainFilter.fromJsonString(sampleJson)
        filter.updateActiveRules(
            enabledCategories = setOf(WebBlockerCategory.ADULT, WebBlockerCategory.GAMBLING),
            customDomains = setOf("https://www.DistractingSite.com/feed")
        )

        assertTrue(filter.isBlocked("pornhub.com"))
        assertTrue(filter.isBlocked("www.pornhub.com"))
        assertTrue(filter.isBlocked("m.cdn.xvideos.com"))
        assertTrue(filter.isBlocked("bet365.com"))
        assertTrue(filter.isBlocked("sub.distractingsite.com"))

        // Social media & disabled categories must NOT be blocked by default
        assertFalse(filter.isBlocked("instagram.com"))
        assertFalse(filter.isBlocked("youtube.com"))
        assertFalse(filter.isBlocked("facebook.com"))
        assertFalse(filter.isBlocked("reddit.com"))
        assertFalse(filter.isBlocked("x.com"))
        assertFalse(filter.isBlocked("tiktok.com"))
        assertFalse(filter.isBlocked("twitch.tv"))
        assertFalse(filter.isBlocked("draftkings.com"))
        assertFalse(filter.isBlocked("wikipedia.org"))
    }

    @Test
    fun adultHeuristicsBlockAdultTldsAndPornPatternsWithoutFalsePositives() {
        val filter = DomainFilter.fromJsonString(sampleJson)
        filter.updateActiveRules(
            enabledCategories = setOf(WebBlockerCategory.ADULT),
            customDomains = emptySet()
        )
        assertTrue(filter.isAdultBlockingEnabled())

        // Exclusively adult TLDs
        assertTrue(filter.isBlocked("randomsite.xxx"))
        assertTrue(filter.isBlocked("newtube.porn"))
        assertTrue(filter.isBlocked("mirror.adult"))
        assertTrue(filter.isBlocked("videos.sex"))
        assertTrue(filter.isBlocked("gallery.sexy"))

        // Unlisted pornography / hentai / cam / JAV mirrors & patterns
        assertTrue(filter.isBlocked("freeporn2026.net"))
        assertTrue(filter.isBlocked("besthentai.org"))
        assertTrue(filter.isBlocked("desixxx.co"))
        assertTrue(filter.isBlocked("xxxmovies24.com"))
        assertTrue(filter.isBlocked("xhamster99.desi"))
        assertTrue(filter.isBlocked("missav99.ws"))
        assertTrue(filter.isBlocked("javhd-mirror.com"))
        assertTrue(filter.isBlocked("livecamgirls.net"))

        // Safe / legitimate sites that contain substrings like sex/anal/jav/adult/porn-recovery
        assertFalse(filter.isBlocked("sussex.ac.uk"))
        assertFalse(filter.isBlocked("essex.gov.uk"))
        assertFalse(filter.isBlocked("middlesex.edu"))
        assertFalse(filter.isBlocked("sexeducation.com"))
        assertFalse(filter.isBlocked("analytics.google.com"))
        assertFalse(filter.isBlocked("java.com"))
        assertFalse(filter.isBlocked("javascript.info"))
        assertFalse(filter.isBlocked("adultswim.com"))
        assertFalse(filter.isBlocked("peacocktv.com"))
        assertFalse(filter.isBlocked("dickssportinggoods.com"))
        assertFalse(filter.isBlocked("yourbrainonporn.com"))
        assertFalse(filter.isBlocked("nofap.com"))
        assertFalse(filter.isBlocked("instagram.com"))
        assertFalse(filter.isBlocked("youtube.com"))
        assertFalse(filter.isBlocked("reddit.com"))

        // When ADULT is turned off, adult heuristics must also turn off
        filter.updateActiveRules(
            enabledCategories = setOf(WebBlockerCategory.GAMING),
            customDomains = emptySet()
        )
        assertFalse(filter.isAdultBlockingEnabled())
        assertFalse(filter.isBlocked("randomsite.xxx"))
        assertFalse(filter.isBlocked("freeporn2026.net"))
        assertTrue(filter.isBlocked("twitch.tv"))
    }

    @Test
    fun normalizesUrlsAndWildcards() {
        assertEquals("example.com", DomainFilter.normalizeDomain("https://www.Example.COM:443/path?x=1"))
        assertEquals("sub.test.io", DomainFilter.normalizeDomain("*.sub.test.io."))
        assertEquals(null, DomainFilter.normalizeDomain("localhost"))
    }
}
