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
          "adult": ["pornhub.com", "xvideos.com"],
          "gambling": ["bet365.com", "stake.com"],
          "gaming": ["twitch.tv"],
          "social": ["instagram.com", "tiktok.com"],
          "sports_betting": ["draftkings.com"]
        }
    """.trimIndent()

    @Test
    fun matchesExactSubdomainAndCustomDomains() {
        val filter = DomainFilter.fromJsonString(sampleJson)
        filter.updateActiveRules(
            enabledCategories = setOf(WebBlockerCategory.ADULT, WebBlockerCategory.SOCIAL),
            customDomains = setOf("https://www.Reddit.com/r/popular")
        )

        assertTrue(filter.isBlocked("pornhub.com"))
        assertTrue(filter.isBlocked("www.pornhub.com"))
        assertTrue(filter.isBlocked("m.cdn.instagram.com"))
        assertTrue(filter.isBlocked("old.reddit.com"))

        // Disabled categories & safe domains must not be blocked
        assertFalse(filter.isBlocked("bet365.com"))
        assertFalse(filter.isBlocked("twitch.tv"))
        assertFalse(filter.isBlocked("wikipedia.org"))
        assertFalse(filter.isBlocked("notinstagram.com"))
    }

    @Test
    fun normalizesUrlsAndWildcards() {
        assertEquals("example.com", DomainFilter.normalizeDomain("https://www.Example.COM:443/path?x=1"))
        assertEquals("sub.test.io", DomainFilter.normalizeDomain("*.sub.test.io."))
        assertEquals(null, DomainFilter.normalizeDomain("localhost"))
    }
}
