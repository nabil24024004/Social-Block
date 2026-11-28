package com.neosparkx.socialblock.blocker

import android.content.Context
import com.neosparkx.socialblock.model.WebBlockerCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Loads curated DNS blocklists from assets/dns_presets.json plus the extended on-device
 * pornography & adult domain database (assets/dns_adult_blocklist.txt) and custom user
 * domains, matching incoming DNS QNAMEs with subdomain inheritance, adult TLD rules, and
 * unambiguous pornography domain pattern detection.
 */
class DomainFilter(
    initialPresetDomains: Map<WebBlockerCategory, Set<String>>,
    private val extendedLoadLatch: CountDownLatch? = null
) {
    private val rulesLock = Any()

    @Volatile
    private var presetDomains: Map<WebBlockerCategory, Set<String>> = initialPresetDomains

    @Volatile
    private var activeDomains: Set<String> = emptySet()

    @Volatile
    private var enabledCategoriesSnapshot: Set<WebBlockerCategory> = emptySet()

    @Volatile
    private var customDomainsSnapshot: Set<String> = emptySet()

    @Volatile
    private var adultBlockingEnabled: Boolean = false

    private val _rulesVersion = MutableStateFlow(0)
    val rulesVersion: StateFlow<Int> = _rulesVersion.asStateFlow()

    fun updateActiveRules(
        enabledCategories: Set<WebBlockerCategory>,
        customDomains: Set<String>
    ) {
        synchronized(rulesLock) {
            enabledCategoriesSnapshot = enabledCategories
            customDomainsSnapshot = customDomains
            adultBlockingEnabled = WebBlockerCategory.ADULT in enabledCategories
            rebuildActiveDomainsLocked()
        }
    }

    internal fun mergeExtendedCategoryDomains(
        category: WebBlockerCategory,
        extraDomains: Set<String>
    ) {
        if (extraDomains.isEmpty()) return
        synchronized(rulesLock) {
            val currentMap = presetDomains.toMutableMap()
            val existing = currentMap[category].orEmpty()
            val combined = HashSet<String>(existing.size + extraDomains.size)
            combined.addAll(existing)
            combined.addAll(extraDomains)
            currentMap[category] = combined
            presetDomains = currentMap
            rebuildActiveDomainsLocked()
        }
    }

    private fun rebuildActiveDomainsLocked() {
        val categories = enabledCategoriesSnapshot
        val customs = customDomainsSnapshot
        var estimatedSize = customs.size
        for (cat in categories) {
            estimatedSize += presetDomains[cat]?.size ?: 0
        }
        val merged = HashSet<String>((estimatedSize * 4) / 3 + 16)
        for (cat in categories) {
            presetDomains[cat]?.let { merged.addAll(it) }
        }
        for (raw in customs) {
            normalizeDomain(raw)?.let { merged.add(it) }
        }
        activeDomains = merged
        _rulesVersion.value = _rulesVersion.value + 1
    }

    fun awaitExtendedRulesLoaded(timeoutMs: Long = 3000L) {
        extendedLoadLatch?.let {
            runCatching { it.await(timeoutMs, TimeUnit.MILLISECONDS) }
        }
    }

    fun getPresetCount(category: WebBlockerCategory): Int =
        presetDomains[category]?.size ?: 0

    fun getActiveDomainCount(): Int = activeDomains.size

    fun isAdultBlockingEnabled(): Boolean = adultBlockingEnabled

    fun isBlocked(rawDomain: String): Boolean {
        val normalized = normalizeDomain(rawDomain) ?: return false
        val current = activeDomains

        // 1. Exact & parent-domain match against all enabled blocklists + custom domains
        if (current.isNotEmpty() && matchesDomainSet(normalized, current)) {
            return true
        }

        // 2. Adult Content TLD & unambiguous pornography domain heuristic layer
        if (adultBlockingEnabled && matchesAdultHeuristic(normalized)) {
            return true
        }

        return false
    }

    private fun matchesDomainSet(normalized: String, domainSet: Set<String>): Boolean {
        if (normalized in domainSet) return true
        var dotIdx = normalized.indexOf('.')
        while (dotIdx != -1 && dotIdx + 1 < normalized.length) {
            val parent = normalized.substring(dotIdx + 1)
            if (parent in domainSet) return true
            dotIdx = normalized.indexOf('.', dotIdx + 1)
        }
        return false
    }

    private fun matchesAdultHeuristic(normalized: String): Boolean {
        // Protect core legitimate / anti-porn recovery domains from heuristic false positives
        if (matchesDomainSet(normalized, HEURISTIC_SAFE_ALLOWLIST)) return false

        val lastDot = normalized.lastIndexOf('.')
        if (lastDot <= 0 || lastDot >= normalized.length - 1) return false

        // Exclusively adult TLDs (.xxx, .porn, .sex, .adult, .sexy)
        val tld = normalized.substring(lastDot + 1)
        if (tld in ADULT_TLDS) return true

        // Inspect each domain label (excluding TLD) for unambiguous pornography tokens
        val hostWithoutTld = normalized.substring(0, lastDot)
        var start = 0
        while (start < hostWithoutTld.length) {
            val nextDot = hostWithoutTld.indexOf('.', start)
            val end = if (nextDot == -1) hostWithoutTld.length else nextDot
            val label = hostWithoutTld.substring(start, end)
            if (label.isNotEmpty() && isExplicitAdultLabel(label)) {
                return true
            }
            if (nextDot == -1) break
            start = nextDot + 1
        }
        return false
    }

    private fun isExplicitAdultLabel(label: String): Boolean {
        if (label == "xxx" || label.startsWith("xxx") || label.endsWith("xxx")) {
            return true
        }
        // Check hyphen-delimited sub-tokens for exact explicit markers
        if (label.contains('-')) {
            for (part in label.split('-')) {
                if (part == "xxx" || part == "nsfw" || part == "porn" || part == "hentai" || part == "jav") {
                    return true
                }
            }
        }
        for (token in EXPLICIT_ADULT_TOKENS) {
            if (label.contains(token)) return true
        }
        return false
    }

    companion object {
        private val ADULT_TLDS = setOf("xxx", "porn", "sex", "adult", "sexy")

        private val HEURISTIC_SAFE_ALLOWLIST = setOf(
            "yourbrainonporn.com",
            "nofap.com",
            "fightthenewdrug.org",
            "adultswim.com",
            "peacocktv.com",
            "dickssportinggoods.com",
            "urbandictionary.com",
            "sussex.ac.uk",
            "essex.gov.uk",
            "middlesex.edu",
            "sexeducation.com",
            "plannedparenthood.org",
            "webmd.com",
            "healthline.com",
            "mayoclinic.org",
            "wikipedia.org",
            "wikimedia.org",
            "reddit.com",
            "x.com",
            "twitter.com",
            "instagram.com",
            "facebook.com",
            "youtube.com",
            "tiktok.com",
            "snapchat.com",
            "linkedin.com",
            "pinterest.com",
            "tumblr.com",
            "discord.com",
            "google.com",
            "bing.com",
            "duckduckgo.com",
            "github.com"
        )

        // Unambiguous adult / pornography / hentai / live-cam / leak label tokens (zero false positives)
        private val EXPLICIT_ADULT_TOKENS = arrayOf(
            "porn",
            "hentai",
            "xvideos",
            "xnxx",
            "xxnx",
            "xhamster",
            "redtube",
            "youporn",
            "spankbang",
            "chaturbate",
            "stripchat",
            "bongacams",
            "livejasmin",
            "myfreecams",
            "camsoda",
            "brazzers",
            "bangbros",
            "naughtyamerica",
            "realitykings",
            "onlyfans",
            "fansly",
            "manyvids",
            "clips4sale",
            "motherless",
            "rule34",
            "hanime",
            "e-hentai",
            "exhentai",
            "eporner",
            "hqporner",
            "porntrex",
            "sxyprn",
            "daftsex",
            "youjizz",
            "jizzbunker",
            "tubegalore",
            "tnaflix",
            "drtuber",
            "spankwire",
            "camwhore",
            "camgirl",
            "sexcam",
            "livecam",
            "sexvideo",
            "sextube",
            "sexchat",
            "sexmovie",
            "sexclip",
            "sexpic",
            "sexphoto",
            "sexstory",
            "sexstories",
            "hardcoresex",
            "desisex",
            "indiansex",
            "banglasex",
            "bhabhisex",
            "pakistanisex",
            "arabsex",
            "milf",
            "bdsm",
            "nsfw",
            "shemale",
            "fapello",
            "thothub",
            "erothots",
            "faphouse",
            "missav",
            "javhd",
            "javmost",
            "javguru",
            "javstream",
            "javmix",
            "supjav",
            "thisav",
            "vjav",
            "jerkmate",
            "flirt4free",
            "streamate",
            "xlovecam",
            "fetlife",
            "ashleymadison",
            "literotica",
            "cuckold",
            "handjob",
            "blowjob",
            "footjob",
            "rimjob",
            "gangbang",
            "creampie",
            "bukkake",
            "deepthroat",
            "fisting",
            "voyeur",
            "upskirt",
            "taboosex",
            "lesbiansex",
            "gaysex",
            "analvids",
            "analsex",
            "bigtits",
            "bigboobs",
            "hotboobs",
            "nakedgirl",
            "nudegirl",
            "nudepics",
            "leakednudes",
            "nudeleak",
            "fappening",
            "erotica",
            "smutty",
            "hornygirl",
            "slutload",
            "whoreshub",
            "fuckedtube"
        )

        fun normalizeDomain(raw: String): String? {
            var s = raw.trim().lowercase()
            if (s.isEmpty()) return null
            // Strip scheme or path if user pasted a URL
            val schemeIdx = s.indexOf("://")
            if (schemeIdx >= 0) s = s.substring(schemeIdx + 3)
            val slashIdx = s.indexOf('/')
            if (slashIdx >= 0) s = s.substring(0, slashIdx)
            val portIdx = s.indexOf(':')
            if (portIdx >= 0) s = s.substring(0, portIdx)
            s = s.trimEnd('.')
            if (s.startsWith("www.")) s = s.removePrefix("www.")
            if (s.startsWith("*.")) s = s.removePrefix("*.")
            return if (s.contains('.') && s.length >= 3) s else null
        }

        fun fromJsonString(jsonText: String): DomainFilter {
            val root = JSONObject(jsonText)
            val map = mutableMapOf<WebBlockerCategory, Set<String>>()
            for (cat in WebBlockerCategory.entries) {
                val arr = root.optJSONArray(cat.jsonKey)
                val set = HashSet<String>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        normalizeDomain(arr.optString(i))?.let { set.add(it) }
                    }
                }
                map[cat] = set
            }
            return DomainFilter(map)
        }

        fun fromAssets(context: Context): DomainFilter {
            val appContext = context.applicationContext
            val baseMap = runCatching {
                val json = appContext.assets.open("dns_presets.json").bufferedReader().use { it.readText() }
                val root = JSONObject(json)
                val map = mutableMapOf<WebBlockerCategory, Set<String>>()
                for (cat in WebBlockerCategory.entries) {
                    val arr = root.optJSONArray(cat.jsonKey)
                    val set = HashSet<String>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            normalizeDomain(arr.optString(i))?.let { set.add(it) }
                        }
                    }
                    map[cat] = set
                }
                map
            }.getOrElse { emptyMap() }

            val latch = CountDownLatch(1)
            val filter = DomainFilter(baseMap, latch)

            // Load extended 47,000+ adult/pornography domain list asynchronously so app startup stays instant
            Thread({
                try {
                    val extended = HashSet<String>(65536)
                    appContext.assets.open("dns_adult_blocklist.txt").use { rawIn ->
                        BufferedReader(InputStreamReader(rawIn, Charsets.UTF_8), 32 * 1024).use { reader ->
                            var line = reader.readLine()
                            while (line != null) {
                                val trimmed = line.trim()
                                if (trimmed.isNotEmpty() && trimmed.contains('.')) {
                                    extended.add(trimmed)
                                }
                                line = reader.readLine()
                            }
                        }
                    }
                    if (extended.isNotEmpty()) {
                        filter.mergeExtendedCategoryDomains(WebBlockerCategory.ADULT, extended)
                    }
                } catch (_: Throwable) {
                    // Curated adult list in dns_presets.json + heuristics remain active
                } finally {
                    latch.countDown()
                }
            }, "SocialBlock-AdultListLoader").apply {
                isDaemon = true
                start()
            }

            return filter
        }
    }
}
