package com.neosparkx.socialblock.i18n

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.text.TextUtils
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.LayoutDirection
import com.neosparkx.socialblock.data.SettingsStore
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

val LocalAppLanguage = staticCompositionLocalOf { "en" }

object AppI18n {

    val SUPPORTED_TAGS = setOf("en", "es", "fr", "de", "ar", "pt", "it", "ja")

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var activeLang: String = "en"

    @Volatile
    private var systemLocale: Locale? = null

    private data class Bundle(
        val exact: Map<String, String>,
        val patterns: List<Pair<Regex, String>>
    )

    private val cache = ConcurrentHashMap<String, Bundle>()

    fun init(context: Context) {
        if (systemLocale == null) {
            systemLocale = runCatching {
                Resources.getSystem().configuration.locales.get(0)
            }.getOrNull() ?: Locale.getDefault()
        }
        val app = context.applicationContext ?: context
        appContext = app
        activeLang = resolveActiveLanguageTag(app)
        if (activeLang != "en") {
            loadBundle(app, activeLang)
        }
    }

    fun getSavedLocaleCode(context: Context): String {
        return runCatching {
            val raw = context.getSharedPreferences(SettingsStore.PREFS_NAME, Context.MODE_PRIVATE)
                .getString("settings_state_v1", null)
            if (raw != null) JSONObject(raw).optString("appLocale", "") else ""
        }.getOrDefault("")
    }

    fun resolveActiveLanguageTag(context: Context): String {
        val saved = getSavedLocaleCode(context)
        return resolveTagFromCode(saved)
    }

    fun resolveTagFromCode(code: String): String {
        if (code.isNotBlank()) {
            val lang = Locale.forLanguageTag(code).language.lowercase(Locale.ROOT)
            if (lang in SUPPORTED_TAGS) return lang
        }
        val sys = systemLocale ?: runCatching {
            Resources.getSystem().configuration.locales.get(0)
        }.getOrNull() ?: Locale.getDefault()
        val sysLang = sys.language.lowercase(Locale.ROOT)
        return if (sysLang in SUPPORTED_TAGS) sysLang else "en"
    }

    fun resolveLocale(code: String): Locale {
        if (code.isNotBlank()) {
            return Locale.forLanguageTag(code)
        }
        return systemLocale ?: runCatching {
            Resources.getSystem().configuration.locales.get(0)
        }.getOrNull() ?: Locale.getDefault()
    }

    fun isRtl(langTag: String): Boolean {
        val locale = Locale.forLanguageTag(langTag)
        return TextUtils.getLayoutDirectionFromLocale(locale) == View.LAYOUT_DIRECTION_RTL
    }

    fun layoutDirection(langTag: String): LayoutDirection {
        return if (isRtl(langTag)) LayoutDirection.Rtl else LayoutDirection.Ltr
    }

    fun wrapContext(base: Context): Context {
        if (systemLocale == null) {
            systemLocale = runCatching {
                Resources.getSystem().configuration.locales.get(0)
            }.getOrNull() ?: Locale.getDefault()
        }
        val savedCode = getSavedLocaleCode(base)
        val locale = resolveLocale(savedCode)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        val wrapped = base.createConfigurationContext(config)
        val tag = resolveTagFromCode(savedCode)
        appContext = base.applicationContext ?: base
        activeLang = tag
        if (tag != "en") {
            loadBundle(appContext!!, tag)
        }
        return wrapped
    }

    fun setLanguage(context: Context, code: String) {
        val app = context.applicationContext ?: context
        appContext = app
        val locale = resolveLocale(code)
        Locale.setDefault(locale)
        val tag = resolveTagFromCode(code)
        activeLang = tag
        if (tag != "en") {
            loadBundle(app, tag)
        }
    }

    fun currentLanguage(): String = activeLang

    private fun loadBundle(context: Context, lang: String): Bundle? {
        cache[lang]?.let { return it }
        return runCatching {
            val raw = context.assets.open("i18n/$lang.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(raw)
            val exactObj = root.optJSONObject("exact")
            val exact = HashMap<String, String>(exactObj?.length() ?: 0)
            if (exactObj != null) {
                val keys = exactObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = exactObj.optString(k, "")
                    if (v.isNotEmpty()) exact[k] = v
                }
            }
            val patternsArr = root.optJSONArray("patterns")
            val patterns = ArrayList<Pair<Regex, String>>(patternsArr?.length() ?: 0)
            if (patternsArr != null) {
                for (i in 0 until patternsArr.length()) {
                    val item = patternsArr.optJSONObject(i) ?: continue
                    val regexStr = item.optString("r", "")
                    val template = item.optString("t", "")
                    if (regexStr.isNotEmpty() && template.isNotEmpty()) {
                        runCatching { Regex(regexStr) }.getOrNull()?.let { rx ->
                            patterns.add(rx to template)
                        }
                    }
                }
            }
            Bundle(exact, patterns).also { cache[lang] = it }
        }.getOrNull()
    }

    fun tr(text: String, langOverride: String? = null): String {
        if (text.isEmpty()) return text
        val lang = langOverride ?: activeLang
        if (lang == "en") return text
        val ctx = appContext ?: return text
        val bundle = loadBundle(ctx, lang) ?: return text

        bundle.exact[text]?.let { return it }
        val trimmed = text.trim()
        if (trimmed != text && trimmed.isNotEmpty()) {
            bundle.exact[trimmed]?.let { hit ->
                val leading = text.substringBefore(trimmed)
                val trailing = text.substringAfter(trimmed)
                return "$leading$hit$trailing"
            }
        }
        // Apply ordered dynamic pattern rules
        for ((regex, template) in bundle.patterns) {
            val match = regex.matchEntire(text) ?: continue
            var result = template
            for (g in 1 until match.groupValues.size) {
                val rawGroup = match.groupValues[g]
                // Recursively translate embedded known nouns/labels (e.g., challenge names, day names, category titles)
                val translatedGroup = bundle.exact[rawGroup] ?: rawGroup
                result = result.replace("\$$g", translatedGroup)
            }
            return result
        }
        // Handle simple compound separator " • " gracefully
        if (" • " in text) {
            val parts = text.split(" • ")
            val mapped = parts.map { tr(it, lang) }
            if (mapped != parts) return mapped.joinToString(" • ")
        }
        return text
    }
}

@Composable
fun tr(text: String): String {
    val lang = LocalAppLanguage.current
    return AppI18n.tr(text, lang)
}

fun trCtx(context: Context, text: String): String {
    val lang = AppI18n.resolveActiveLanguageTag(context)
    return AppI18n.tr(text, lang)
}
