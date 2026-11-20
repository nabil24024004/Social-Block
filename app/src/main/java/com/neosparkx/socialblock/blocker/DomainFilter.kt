package com.neosparkx.socialblock.blocker

import android.content.Context
import com.neosparkx.socialblock.model.WebBlockerCategory
import org.json.JSONObject

/**
 * Loads curated DNS blocklists from assets/dns_presets.json (reverse-engineered from Lie/ib;)
 * plus custom user domains, and matches incoming DNS QNAMEs with subdomain inheritance.
 */
class DomainFilter(
    private val presetDomains: Map<WebBlockerCategory, Set<String>>
) {
    @Volatile
    private var activeDomains: Set<String> = emptySet()

    fun updateActiveRules(
        enabledCategories: Set<WebBlockerCategory>,
        customDomains: Set<String>
    ) {
        val merged = HashSet<String>()
        for (cat in enabledCategories) {
            presetDomains[cat]?.let { merged.addAll(it) }
        }
        for (raw in customDomains) {
            normalizeDomain(raw)?.let { merged.add(it) }
        }
        activeDomains = merged
    }

    fun getPresetCount(category: WebBlockerCategory): Int =
        presetDomains[category]?.size ?: 0

    fun getActiveDomainCount(): Int = activeDomains.size

    fun isBlocked(rawDomain: String): Boolean {
        val normalized = normalizeDomain(rawDomain) ?: return false
        val current = activeDomains
        if (current.isEmpty()) return false
        if (normalized in current) return true

        // Walk parent labels so sub.pornhub.com or m.instagram.com matches parent rule
        var dotIdx = normalized.indexOf('.')
        while (dotIdx != -1 && dotIdx + 1 < normalized.length) {
            val parent = normalized.substring(dotIdx + 1)
            if (parent in current) return true
            dotIdx = normalized.indexOf('.', dotIdx + 1)
        }
        return false
    }

    companion object {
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
            return runCatching {
                val json = context.assets.open("dns_presets.json").bufferedReader().use { it.readText() }
                fromJsonString(json)
            }.getOrElse {
                DomainFilter(emptyMap())
            }
        }
    }
}
