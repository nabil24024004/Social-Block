package com.neosparkx.socialblock.data

import android.content.Context
import android.content.SharedPreferences
import com.neosparkx.socialblock.model.AccountMode
import com.neosparkx.socialblock.model.DaySleepWindow
import com.neosparkx.socialblock.model.HardcoreChallengeType
import com.neosparkx.socialblock.model.InstagramAccountSlot
import com.neosparkx.socialblock.model.NativeAppTimerRule
import com.neosparkx.socialblock.model.Platform
import com.neosparkx.socialblock.model.PlatformWebRules
import com.neosparkx.socialblock.model.ThemeMode
import com.neosparkx.socialblock.model.WebBlockerCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class AppSettingsState(
    // Identity & Mode (100% offline, Pro & Parent unlocked)
    val onboardingDone: Boolean = false,
    val accountMode: AccountMode = AccountMode.PERSONAL,
    val parentModeEnabled: Boolean = false,
    val activeKidProfileId: Long? = null,
    val userDisplayName: String = "Focus Mode",
    val firstLaunchDateKey: String = LocalDate.now().toString(),

    // Appearance & Localization
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useClassicIcons: Boolean = false,
    val appLocale: String = "", // "" = system default, else en/es/fr/de/ar/pt/it/ja
    val webViewDarkMode: Boolean = true,

    // Daily Goals & Hard Mode (always enforced — cannot be disabled)
    val dailyGoalMinutes: Int = 60,
    val platformDailyBudgets: Map<String, Int> = emptyMap(), // platformKey -> minutes (0 = unlimited)
    val nativeAppTimers: Map<String, NativeAppTimerRule> = emptyMap(), // packageName -> detailed rule
    val hardcoreMode: Boolean = true,
    val hardcoreChallengeType: HardcoreChallengeType = HardcoreChallengeType.MATH,
    val hardcoreCustomPhrase: String = "I choose focus over endless scrolling",

    // Focus Session & Block Box
    val focusUntilMillis: Long = 0L,
    val focusPresetId: String = "",
    val focusHardMode: Boolean = true,
    val focusBlockedPackages: Set<String> = Platform.entries.flatMap { it.nativePackages }.toSet(),
    val blockBoxActive: Boolean = false,
    val blockBoxUntilMillis: Long = 0L,

    // Always-blocked native apps + 10m Post Mode overrides
    val blockedNativePackages: Set<String> = emptySet(),
    val postModeUntilByPackage: Map<String, Long> = emptyMap(),

    // Native Short-Form Shield (NativeReelsBlockerService)
    val nativeShieldEnabled: Boolean = true,
    val nativeIgBlockReels: Boolean = true,
    val nativeIgBlockExplore: Boolean = true,
    val nativeIgBlockStories: Boolean = false,
    val nativeIgDmsOnly: Boolean = false,
    val nativeIgCaughtUp: Boolean = false,
    val nativeYtBlockShorts: Boolean = true,
    val nativeYtSearchOnly: Boolean = false,
    val nativeTtBlockFyp: Boolean = true,
    val nativeTtBlockLive: Boolean = true,
    val nativeTtBlockShop: Boolean = true,
    val nativeSnapBlockSpotlight: Boolean = true,
    val nativeSnapBlockDiscover: Boolean = true,
    val nativeFbBlockReels: Boolean = true,
    val nativeFbBlockSponsored: Boolean = true,
    val nativeTwBlockForYou: Boolean = true,
    val nativeTwBlockExplore: Boolean = true,

    // Notification Shield
    val notificationShieldEnabled: Boolean = false,
    val notificationShieldPlatforms: Set<String> = Platform.primarySeven.map { it.key }.toSet(),

    // DNS Web Blocker
    val webBlockerEnabled: Boolean = false,
    val webBlockerCategories: Set<WebBlockerCategory> = setOf(WebBlockerCategory.ADULT),
    val webBlockerCustomDomains: Set<String> = emptySet(),

    // Sleep Mode
    val sleepEnabled: Boolean = false,
    val sleepSchedule: List<DaySleepWindow> = ScheduleCalculator.defaultWeekSchedule(),
    val sleepWindDownMinutes: Int = 30,
    val sleepMorningLockEnabled: Boolean = false,
    val sleepMorningLockMinutes: Int = 30,
    val sleepStrictMode: Boolean = true,
    val sleepAllowedPackages: Set<String> = setOf(
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.samsung.android.incallui",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.emergency",
        "com.android.deskclock",
        "com.google.android.deskclock",
        "com.sec.android.app.clockpackage",
        "com.android.mms",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.android.settings"
    ),

    // WebView Platform Rules & Multi-Account IG + Quick Launch + Clean Social Order
    val webRules: PlatformWebRules = PlatformWebRules(),
    val igAccountSlots: List<InstagramAccountSlot> = listOf(InstagramAccountSlot(0, "Primary")),
    val activeIgSlotIndex: Int = 0,
    val cleanSocialOrder: List<Platform> = Platform.entries.toList(),
    val quickLaunchPlatforms: List<Platform> = listOf(
        Platform.INSTAGRAM,
        Platform.YOUTUBE,
        Platform.TIKTOK,
        Platform.TWITTER
    ),

    // Short-form daily allowance (seconds)
    val shortFormAllowanceMinutes: Int = 0, // 0 = strictly blocked
    val shortFormAllowanceUsedSeconds: Int = 0,
    val shortFormAllowanceDateKey: String = LocalDate.now().toString(),

    // Play Store auto-update checker
    val autoCheckUpdates: Boolean = true
) {
    fun isFocusActive(nowMillis: Long = System.currentTimeMillis()): Boolean =
        focusUntilMillis > nowMillis

    fun isBlockBoxActive(nowMillis: Long = System.currentTimeMillis()): Boolean =
        blockBoxActive && (blockBoxUntilMillis == 0L || blockBoxUntilMillis > nowMillis)

    fun isPostModeActive(pkg: String, nowMillis: Long = System.currentTimeMillis()): Boolean =
        (postModeUntilByPackage[pkg] ?: 0L) > nowMillis
}

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(loadFromPrefs())
    val state: StateFlow<AppSettingsState> = _state.asStateFlow()

    val current: AppSettingsState
        get() = _state.value

    fun update(transform: (AppSettingsState) -> AppSettingsState) {
        updateInternal(transform, synchronous = false)
    }

    fun updateSync(transform: (AppSettingsState) -> AppSettingsState) {
        updateInternal(transform, synchronous = true)
    }

    private fun updateInternal(transform: (AppSettingsState) -> AppSettingsState, synchronous: Boolean) {
        val rawNext = transform(_state.value)
        val next = rawNext.copy(
            hardcoreMode = true,
            focusHardMode = true,
            sleepStrictMode = true,
            nativeAppTimers = rawNext.nativeAppTimers.mapValues { (_, rule) ->
                if (rule.strictMode) rule else rule.copy(strictMode = true)
            }
        )
        _state.value = next
        saveToPrefs(next, synchronous)
    }

    fun reloadFromPrefs() {
        _state.value = loadFromPrefs()
    }

    fun grantPostModeTenMinutes(pkg: String) {
        val until = System.currentTimeMillis() + 10 * 60 * 1000L
        update { s ->
            s.copy(postModeUntilByPackage = s.postModeUntilByPackage + (pkg to until))
        }
    }

    fun startFocusSession(durationMinutes: Int, presetId: String, hardMode: Boolean = true) {
        val until = System.currentTimeMillis() + durationMinutes * 60_000L
        update { s ->
            s.copy(
                focusUntilMillis = until,
                focusPresetId = presetId,
                focusHardMode = true
            )
        }
    }

    fun stopFocusSession() {
        update { s ->
            s.copy(focusUntilMillis = 0L, focusPresetId = "", focusHardMode = true)
        }
    }

    fun startBlockBox(durationMinutes: Int) {
        val until = if (durationMinutes > 0) System.currentTimeMillis() + durationMinutes * 60_000L else 0L
        update { s ->
            s.copy(blockBoxActive = true, blockBoxUntilMillis = until)
        }
    }

    fun stopBlockBox() {
        update { s ->
            s.copy(blockBoxActive = false, blockBoxUntilMillis = 0L)
        }
    }

    fun addInstagramSlot(label: String): InstagramAccountSlot? {
        val cur = current.igAccountSlots
        if (cur.size >= 10) return null
        val usedIndices = cur.map { it.slotIndex }.toSet()
        val nextIdx = (0..9).firstOrNull { it !in usedIndices } ?: return null
        val slot = InstagramAccountSlot(nextIdx, label.ifBlank { "Account ${nextIdx + 1}" })
        update { s -> s.copy(igAccountSlots = cur + slot, activeIgSlotIndex = nextIdx) }
        return slot
    }

    fun removeInstagramSlot(slotIndex: Int) {
        val cur = current.igAccountSlots
        if (cur.size <= 1) return
        val remaining = cur.filterNot { it.slotIndex == slotIndex }
        val nextActive = if (current.activeIgSlotIndex == slotIndex) remaining.first().slotIndex else current.activeIgSlotIndex
        update { s -> s.copy(igAccountSlots = remaining, activeIgSlotIndex = nextActive) }
    }

    fun updateCleanSocialOrder(nextOrder: List<Platform>) {
        val normalized = Platform.normalizeOrder(nextOrder)
        update { s ->
            s.copy(
                cleanSocialOrder = normalized,
                quickLaunchPlatforms = normalized.take(4)
            )
        }
    }

    fun tickShortFormAllowance(secondsDelta: Int): Boolean {
        val today = LocalDate.now().toString()
        val s = current
        val baseUsed = if (s.shortFormAllowanceDateKey == today) s.shortFormAllowanceUsedSeconds else 0
        val nextUsed = baseUsed + secondsDelta
        update {
            it.copy(
                shortFormAllowanceDateKey = today,
                shortFormAllowanceUsedSeconds = nextUsed
            )
        }
        val allowanceSec = s.shortFormAllowanceMinutes * 60
        return allowanceSec > 0 && nextUsed < allowanceSec
    }

    private fun loadFromPrefs(): AppSettingsState {
        val rawJson = prefs.getString(KEY_STATE_JSON, null) ?: return AppSettingsState()
        return runCatching {
            val o = JSONObject(rawJson)
            AppSettingsState(
                onboardingDone = o.optBoolean("onboardingDone", false),
                accountMode = AccountMode.fromKey(o.optString("accountMode", "personal")),
                parentModeEnabled = o.optBoolean("parentModeEnabled", false),
                activeKidProfileId = if (o.has("activeKidProfileId") && !o.isNull("activeKidProfileId")) o.optLong("activeKidProfileId") else null,
                userDisplayName = o.optString("userDisplayName", "Focus Mode"),
                firstLaunchDateKey = o.optString("firstLaunchDateKey", LocalDate.now().toString()),
                themeMode = runCatching { ThemeMode.valueOf(o.optString("themeMode", "SYSTEM")) }.getOrDefault(ThemeMode.SYSTEM),
                useClassicIcons = o.optBoolean("useClassicIcons", false),
                appLocale = o.optString("appLocale", ""),
                webViewDarkMode = o.optBoolean("webViewDarkMode", true),
                dailyGoalMinutes = o.optInt("dailyGoalMinutes", 60),
                platformDailyBudgets = o.optJSONObject("platformDailyBudgets").toIntMap(),
                nativeAppTimers = o.optJSONArray("nativeAppTimers")?.toNativeAppTimers() ?: emptyMap(),
                hardcoreMode = true,
                hardcoreChallengeType = HardcoreChallengeType.fromKey(o.optString("hardcoreChallengeType", "math")),
                hardcoreCustomPhrase = o.optString("hardcoreCustomPhrase", "I choose focus over endless scrolling"),
                focusUntilMillis = o.optLong("focusUntilMillis", 0L),
                focusPresetId = o.optString("focusPresetId", ""),
                focusHardMode = true,
                focusBlockedPackages = o.optJSONArray("focusBlockedPackages")?.toStringSet()
                    ?: Platform.entries.flatMap { it.nativePackages }.toSet(),
                blockBoxActive = o.optBoolean("blockBoxActive", false),
                blockBoxUntilMillis = o.optLong("blockBoxUntilMillis", 0L),
                blockedNativePackages = o.optJSONArray("blockedNativePackages")?.toStringSet() ?: emptySet(),
                postModeUntilByPackage = o.optJSONObject("postModeUntilByPackage").toLongMap(),
                nativeShieldEnabled = o.optBoolean("nativeShieldEnabled", true),
                nativeIgBlockReels = o.optBoolean("nativeIgBlockReels", true),
                nativeIgBlockExplore = o.optBoolean("nativeIgBlockExplore", true),
                nativeIgBlockStories = o.optBoolean("nativeIgBlockStories", false),
                nativeIgDmsOnly = o.optBoolean("nativeIgDmsOnly", false),
                nativeIgCaughtUp = o.optBoolean("nativeIgCaughtUp", false),
                nativeYtBlockShorts = o.optBoolean("nativeYtBlockShorts", true),
                nativeYtSearchOnly = o.optBoolean("nativeYtSearchOnly", false),
                nativeTtBlockFyp = o.optBoolean("nativeTtBlockFyp", true),
                nativeTtBlockLive = o.optBoolean("nativeTtBlockLive", true),
                nativeTtBlockShop = o.optBoolean("nativeTtBlockShop", true),
                nativeSnapBlockSpotlight = o.optBoolean("nativeSnapBlockSpotlight", true),
                nativeSnapBlockDiscover = o.optBoolean("nativeSnapBlockDiscover", true),
                nativeFbBlockReels = o.optBoolean("nativeFbBlockReels", true),
                nativeFbBlockSponsored = o.optBoolean("nativeFbBlockSponsored", true),
                nativeTwBlockForYou = o.optBoolean("nativeTwBlockForYou", true),
                nativeTwBlockExplore = o.optBoolean("nativeTwBlockExplore", true),
                notificationShieldEnabled = o.optBoolean("notificationShieldEnabled", false),
                notificationShieldPlatforms = o.optJSONArray("notificationShieldPlatforms")?.toStringSet()
                    ?: Platform.primarySeven.map { it.key }.toSet(),
                webBlockerEnabled = o.optBoolean("webBlockerEnabled", false),
                webBlockerCategories = run {
                    val rawKeys = o.optJSONArray("webBlockerCategories")?.toStringSet()
                    val parsed = rawKeys
                        ?.mapNotNull { key -> WebBlockerCategory.entries.firstOrNull { it.jsonKey == key } }
                        ?.toSet()
                    when {
                        parsed == null -> setOf(WebBlockerCategory.ADULT)
                        parsed.isEmpty() && rawKeys.isNotEmpty() -> setOf(WebBlockerCategory.ADULT)
                        else -> parsed
                    }
                },
                webBlockerCustomDomains = o.optJSONArray("webBlockerCustomDomains")?.toStringSet() ?: emptySet(),
                sleepEnabled = o.optBoolean("sleepEnabled", false),
                sleepSchedule = o.optJSONArray("sleepSchedule")?.toSleepSchedule()
                    ?: ScheduleCalculator.defaultWeekSchedule(),
                sleepWindDownMinutes = o.optInt("sleepWindDownMinutes", 30),
                sleepMorningLockEnabled = o.optBoolean("sleepMorningLockEnabled", false),
                sleepMorningLockMinutes = o.optInt("sleepMorningLockMinutes", 30),
                sleepStrictMode = true,
                sleepAllowedPackages = o.optJSONArray("sleepAllowedPackages")?.toStringSet()
                    ?: AppSettingsState().sleepAllowedPackages,
                webRules = o.optJSONObject("webRules")?.toWebRules() ?: PlatformWebRules(),
                igAccountSlots = o.optJSONArray("igAccountSlots")?.toIgSlots()
                    ?: listOf(InstagramAccountSlot(0, "Primary")),
                activeIgSlotIndex = o.optInt("activeIgSlotIndex", 0),
                cleanSocialOrder = Platform.normalizeOrder(
                    o.optJSONArray("cleanSocialOrder")?.toStringList()?.mapNotNull { Platform.fromKey(it) }
                ),
                quickLaunchPlatforms = o.optJSONArray("quickLaunchPlatforms")?.toStringList()
                    ?.mapNotNull { Platform.fromKey(it) }
                    ?.takeIf { it.size == 4 }
                    ?: listOf(Platform.INSTAGRAM, Platform.YOUTUBE, Platform.TIKTOK, Platform.TWITTER),
                shortFormAllowanceMinutes = o.optInt("shortFormAllowanceMinutes", 0),
                shortFormAllowanceUsedSeconds = o.optInt("shortFormAllowanceUsedSeconds", 0),
                shortFormAllowanceDateKey = o.optString("shortFormAllowanceDateKey", LocalDate.now().toString()),
                autoCheckUpdates = o.optBoolean("autoCheckUpdates", true)
            )
        }.getOrElse { AppSettingsState() }
    }

    private fun saveToPrefs(s: AppSettingsState, synchronous: Boolean = false) {
        val o = JSONObject().apply {
            put("onboardingDone", s.onboardingDone)
            put("accountMode", s.accountMode.key)
            put("parentModeEnabled", s.parentModeEnabled)
            if (s.activeKidProfileId != null) put("activeKidProfileId", s.activeKidProfileId) else put("activeKidProfileId", JSONObject.NULL)
            put("userDisplayName", s.userDisplayName)
            put("firstLaunchDateKey", s.firstLaunchDateKey)
            put("themeMode", s.themeMode.name)
            put("useClassicIcons", s.useClassicIcons)
            put("appLocale", s.appLocale)
            put("webViewDarkMode", s.webViewDarkMode)
            put("dailyGoalMinutes", s.dailyGoalMinutes)
            put("platformDailyBudgets", JSONObject().apply { s.platformDailyBudgets.forEach { (k, v) -> put(k, v) } })
            put("nativeAppTimers", JSONArray().apply {
                s.nativeAppTimers.values.forEach { rule ->
                    put(JSONObject().apply {
                        put("packageName", rule.packageName)
                        put("appLabel", rule.appLabel)
                        put("enabled", rule.enabled)
                        put("dailyLimitMinutes", rule.dailyLimitMinutes)
                        put("sessionLimitMinutes", rule.sessionLimitMinutes)
                        put("cooldownMinutes", rule.cooldownMinutes)
                        put("maxDailyOpens", rule.maxDailyOpens)
                        put("blockAllDay", rule.blockAllDay)
                        put("strictMode", rule.strictMode)
                    })
                }
            })
            put("hardcoreMode", s.hardcoreMode)
            put("hardcoreChallengeType", s.hardcoreChallengeType.key)
            put("hardcoreCustomPhrase", s.hardcoreCustomPhrase)
            put("focusUntilMillis", s.focusUntilMillis)
            put("focusPresetId", s.focusPresetId)
            put("focusHardMode", s.focusHardMode)
            put("focusBlockedPackages", JSONArray(s.focusBlockedPackages.toList()))
            put("blockBoxActive", s.blockBoxActive)
            put("blockBoxUntilMillis", s.blockBoxUntilMillis)
            put("blockedNativePackages", JSONArray(s.blockedNativePackages.toList()))
            put("postModeUntilByPackage", JSONObject().apply { s.postModeUntilByPackage.forEach { (k, v) -> put(k, v) } })
            put("nativeShieldEnabled", s.nativeShieldEnabled)
            put("nativeIgBlockReels", s.nativeIgBlockReels)
            put("nativeIgBlockExplore", s.nativeIgBlockExplore)
            put("nativeIgBlockStories", s.nativeIgBlockStories)
            put("nativeIgDmsOnly", s.nativeIgDmsOnly)
            put("nativeIgCaughtUp", s.nativeIgCaughtUp)
            put("nativeYtBlockShorts", s.nativeYtBlockShorts)
            put("nativeYtSearchOnly", s.nativeYtSearchOnly)
            put("nativeTtBlockFyp", s.nativeTtBlockFyp)
            put("nativeTtBlockLive", s.nativeTtBlockLive)
            put("nativeTtBlockShop", s.nativeTtBlockShop)
            put("nativeSnapBlockSpotlight", s.nativeSnapBlockSpotlight)
            put("nativeSnapBlockDiscover", s.nativeSnapBlockDiscover)
            put("nativeFbBlockReels", s.nativeFbBlockReels)
            put("nativeFbBlockSponsored", s.nativeFbBlockSponsored)
            put("nativeTwBlockForYou", s.nativeTwBlockForYou)
            put("nativeTwBlockExplore", s.nativeTwBlockExplore)
            put("notificationShieldEnabled", s.notificationShieldEnabled)
            put("notificationShieldPlatforms", JSONArray(s.notificationShieldPlatforms.toList()))
            put("webBlockerEnabled", s.webBlockerEnabled)
            put("webBlockerCategories", JSONArray(s.webBlockerCategories.map { it.jsonKey }))
            put("webBlockerCustomDomains", JSONArray(s.webBlockerCustomDomains.toList()))
            put("sleepEnabled", s.sleepEnabled)
            put("sleepSchedule", JSONArray().apply {
                s.sleepSchedule.forEach { w ->
                    put(JSONObject().apply {
                        put("dayOfWeek", w.dayOfWeek)
                        put("enabled", w.enabled)
                        put("bedtimeMinutes", w.bedtimeMinutes)
                        put("wakeMinutes", w.wakeMinutes)
                    })
                }
            })
            put("sleepWindDownMinutes", s.sleepWindDownMinutes)
            put("sleepMorningLockEnabled", s.sleepMorningLockEnabled)
            put("sleepMorningLockMinutes", s.sleepMorningLockMinutes)
            put("sleepStrictMode", s.sleepStrictMode)
            put("sleepAllowedPackages", JSONArray(s.sleepAllowedPackages.toList()))
            put("webRules", s.webRules.toJson())
            put("igAccountSlots", JSONArray().apply {
                s.igAccountSlots.forEach { slot ->
                    put(JSONObject().apply {
                        put("slotIndex", slot.slotIndex)
                        put("label", slot.label)
                    })
                }
            })
            put("activeIgSlotIndex", s.activeIgSlotIndex)
            put("cleanSocialOrder", JSONArray(Platform.normalizeOrder(s.cleanSocialOrder).map { it.key }))
            put("quickLaunchPlatforms", JSONArray(s.quickLaunchPlatforms.map { it.key }))
            put("shortFormAllowanceMinutes", s.shortFormAllowanceMinutes)
            put("shortFormAllowanceUsedSeconds", s.shortFormAllowanceUsedSeconds)
            put("shortFormAllowanceDateKey", s.shortFormAllowanceDateKey)
            put("autoCheckUpdates", s.autoCheckUpdates)
        }
        val editor = prefs.edit().putString(KEY_STATE_JSON, o.toString())
        if (synchronous) editor.commit() else editor.apply()
    }

    private fun JSONObject?.toIntMap(): Map<String, Int> {
        if (this == null) return emptyMap()
        val out = mutableMapOf<String, Int>()
        val it = keys()
        while (it.hasNext()) {
            val k = it.next()
            out[k] = optInt(k, 0)
        }
        return out
    }

    private fun JSONObject?.toLongMap(): Map<String, Long> {
        if (this == null) return emptyMap()
        val out = mutableMapOf<String, Long>()
        val it = keys()
        while (it.hasNext()) {
            val k = it.next()
            out[k] = optLong(k, 0L)
        }
        return out
    }

    private fun JSONArray.toStringSet(): Set<String> {
        val out = mutableSetOf<String>()
        for (i in 0 until length()) out += optString(i)
        return out
    }

    private fun JSONArray.toStringList(): List<String> {
        val out = mutableListOf<String>()
        for (i in 0 until length()) out += optString(i)
        return out
    }

    private fun JSONArray.toSleepSchedule(): List<DaySleepWindow> {
        val out = mutableListOf<DaySleepWindow>()
        for (i in 0 until length()) {
            val obj = optJSONObject(i) ?: continue
            out += DaySleepWindow(
                dayOfWeek = obj.optInt("dayOfWeek", i + 1),
                enabled = obj.optBoolean("enabled", true),
                bedtimeMinutes = obj.optInt("bedtimeMinutes", 22 * 60 + 30),
                wakeMinutes = obj.optInt("wakeMinutes", 7 * 60)
            )
        }
        return if (out.size == 7) out else ScheduleCalculator.defaultWeekSchedule()
    }

    private fun JSONArray.toNativeAppTimers(): Map<String, NativeAppTimerRule> {
        val out = linkedMapOf<String, NativeAppTimerRule>()
        for (i in 0 until length()) {
            val obj = optJSONObject(i) ?: continue
            val pkg = obj.optString("packageName", "").trim()
            if (pkg.isEmpty()) continue
            out[pkg] = NativeAppTimerRule(
                packageName = pkg,
                appLabel = obj.optString("appLabel", pkg),
                enabled = obj.optBoolean("enabled", true),
                dailyLimitMinutes = obj.optInt("dailyLimitMinutes", 30).coerceIn(0, 480),
                sessionLimitMinutes = obj.optInt("sessionLimitMinutes", 0).coerceIn(0, 180),
                cooldownMinutes = obj.optInt("cooldownMinutes", 0).coerceIn(0, 180),
                maxDailyOpens = obj.optInt("maxDailyOpens", 0).coerceIn(0, 200),
                blockAllDay = obj.optBoolean("blockAllDay", false),
                strictMode = true
            )
        }
        return out
    }

    private fun JSONArray.toIgSlots(): List<InstagramAccountSlot> {
        val out = mutableListOf<InstagramAccountSlot>()
        for (i in 0 until length()) {
            val obj = optJSONObject(i) ?: continue
            out += InstagramAccountSlot(
                slotIndex = obj.optInt("slotIndex", i),
                label = obj.optString("label", "Account ${i + 1}")
            )
        }
        return if (out.isNotEmpty()) out else listOf(InstagramAccountSlot(0, "Primary"))
    }

    private fun PlatformWebRules.toJson(): JSONObject = JSONObject().apply {
        put("igBlockReels", igBlockReels)
        put("igBlockExplore", igBlockExplore)
        put("igFavoritesOnly", igFavoritesOnly)
        put("igBlockStories", igBlockStories)
        put("igBlockFeed", igBlockFeed)
        put("igBlockSaved", igBlockSaved)
        put("igBlockSuggested", igBlockSuggested)
        put("igBlockAds", igBlockAds)
        put("igBlockStoryAds", igBlockStoryAds)
        put("igHideComments", igHideComments)
        put("igHideCaptions", igHideCaptions)
        put("igHideBottomNav", igHideBottomNav)
        put("igCatchUpScrollWall", igCatchUpScrollWall)
        put("igDmScrollLock", igDmScrollLock)
        put("igDmsOnly", igDmsOnly)
        put("igDismissUseAppBanner", igDismissUseAppBanner)
        put("igSessionBannerEnabled", igSessionBannerEnabled)
        put("ytBlockShorts", ytBlockShorts)
        put("ytBlockRecommendations", ytBlockRecommendations)
        put("ytBlockAds", ytBlockAds)
        put("ytBackgroundPlay", ytBackgroundPlay)
        put("ytSearchOnly", ytSearchOnly)
        put("fbBlockReels", fbBlockReels)
        put("fbBlockExplore", fbBlockExplore)
        put("fbFavoritesOnly", fbFavoritesOnly)
        put("fbBlockSuggested", fbBlockSuggested)
        put("fbBlockAds", fbBlockAds)
        put("fbBlockStoryAds", fbBlockStoryAds)
        put("fbHideComments", fbHideComments)
        put("fbHideCaptions", fbHideCaptions)
        put("fbHideBottomNav", fbHideBottomNav)
        put("fbCatchUpScrollWall", fbCatchUpScrollWall)
        put("fbDmScrollLock", fbDmScrollLock)
        put("fbBlockStories", fbBlockStories)
        put("fbDmsOnly", fbDmsOnly)
        put("fbSessionBannerEnabled", fbSessionBannerEnabled)
        put("fbHideHome", fbHideHome)
        put("fbHidePeople", fbHidePeople)
        put("fbHideMessenger", fbHideMessenger)
        put("fbHideNotifications", fbHideNotifications)
        put("fbHideMarketplace", fbHideMarketplace)
        put("fbMarketplaceMode", fbMarketplaceMode)
        put("fbOnlyMyNetwork", fbOnlyMyNetwork)
        put("ttDmsOnly", ttDmsOnly)
        put("ttBlockExplore", ttBlockExplore)
        put("ttBlockLive", ttBlockLive)
        put("ttBlockShop", ttBlockShop)
        put("ttBlockSearch", ttBlockSearch)
        put("ttBlockUpload", ttBlockUpload)
        put("twBlockForYou", twBlockForYou)
        put("twBlockTrending", twBlockTrending)
        put("twBlockPromoted", twBlockPromoted)
        put("twGrayscale", twGrayscale)
        put("liBlockNews", liBlockNews)
        put("liBlockGames", liBlockGames)
        put("liBlockPromoted", liBlockPromoted)
        put("liGrayscale", liGrayscale)
        put("snapBlockSpotlight", snapBlockSpotlight)
        put("snapBlockDiscover", snapBlockDiscover)
        put("snapBlockDownloadPrompts", snapBlockDownloadPrompts)
        put("snapV2Enabled", snapV2Enabled)
        put("snapV3Enabled", snapV3Enabled)
        put("redditBlockPopular", redditBlockPopular)
        put("redditBlockNews", redditBlockNews)
        put("redditBlockLatest", redditBlockLatest)
    }

    private fun JSONObject.toWebRules(): PlatformWebRules = PlatformWebRules(
        igBlockReels = optBoolean("igBlockReels", true),
        igBlockExplore = optBoolean("igBlockExplore", true),
        igFavoritesOnly = optBoolean("igFavoritesOnly", false),
        igBlockStories = optBoolean("igBlockStories", false),
        igBlockFeed = optBoolean("igBlockFeed", false),
        igBlockSaved = optBoolean("igBlockSaved", false),
        igBlockSuggested = optBoolean("igBlockSuggested", true),
        igBlockAds = optBoolean("igBlockAds", true),
        igBlockStoryAds = optBoolean("igBlockStoryAds", true),
        igHideComments = optBoolean("igHideComments", false),
        igHideCaptions = optBoolean("igHideCaptions", false),
        igHideBottomNav = optBoolean("igHideBottomNav", false),
        igCatchUpScrollWall = optBoolean("igCatchUpScrollWall", true),
        igDmScrollLock = optBoolean("igDmScrollLock", true),
        igDmsOnly = optBoolean("igDmsOnly", false),
        igDismissUseAppBanner = optBoolean("igDismissUseAppBanner", true),
        igSessionBannerEnabled = optBoolean("igSessionBannerEnabled", true),
        ytBlockShorts = optBoolean("ytBlockShorts", true),
        ytBlockRecommendations = optBoolean("ytBlockRecommendations", false),
        ytBlockAds = optBoolean("ytBlockAds", true),
        ytBackgroundPlay = optBoolean("ytBackgroundPlay", true),
        ytSearchOnly = optBoolean("ytSearchOnly", false),
        fbBlockReels = optBoolean("fbBlockReels", true),
        fbBlockExplore = optBoolean("fbBlockExplore", true),
        fbFavoritesOnly = optBoolean("fbFavoritesOnly", false),
        fbBlockSuggested = optBoolean("fbBlockSuggested", true),
        fbBlockAds = optBoolean("fbBlockAds", true),
        fbBlockStoryAds = optBoolean("fbBlockStoryAds", false),
        fbHideComments = optBoolean("fbHideComments", false),
        fbHideCaptions = optBoolean("fbHideCaptions", false),
        fbHideBottomNav = optBoolean("fbHideBottomNav", false),
        fbCatchUpScrollWall = optBoolean("fbCatchUpScrollWall", true),
        fbDmScrollLock = optBoolean("fbDmScrollLock", true),
        fbBlockStories = optBoolean("fbBlockStories", false),
        fbDmsOnly = optBoolean("fbDmsOnly", false),
        fbSessionBannerEnabled = optBoolean("fbSessionBannerEnabled", true),
        fbHideHome = optBoolean("fbHideHome", false),
        fbHidePeople = optBoolean("fbHidePeople", false),
        fbHideMessenger = optBoolean("fbHideMessenger", false),
        fbHideNotifications = optBoolean("fbHideNotifications", false),
        fbHideMarketplace = optBoolean("fbHideMarketplace", false),
        fbMarketplaceMode = optBoolean("fbMarketplaceMode", false),
        fbOnlyMyNetwork = optBoolean("fbOnlyMyNetwork", false),
        ttDmsOnly = optBoolean("ttDmsOnly", false),
        ttBlockExplore = optBoolean("ttBlockExplore", true),
        ttBlockLive = optBoolean("ttBlockLive", true),
        ttBlockShop = optBoolean("ttBlockShop", true),
        ttBlockSearch = optBoolean("ttBlockSearch", false),
        ttBlockUpload = optBoolean("ttBlockUpload", false),
        twBlockForYou = optBoolean("twBlockForYou", true),
        twBlockTrending = optBoolean("twBlockTrending", true),
        twBlockPromoted = optBoolean("twBlockPromoted", true),
        twGrayscale = optBoolean("twGrayscale", false),
        liBlockNews = optBoolean("liBlockNews", true),
        liBlockGames = optBoolean("liBlockGames", true),
        liBlockPromoted = optBoolean("liBlockPromoted", true),
        liGrayscale = optBoolean("liGrayscale", false),
        snapBlockSpotlight = optBoolean("snapBlockSpotlight", true),
        snapBlockDiscover = optBoolean("snapBlockDiscover", true),
        snapBlockDownloadPrompts = optBoolean("snapBlockDownloadPrompts", true),
        snapV2Enabled = optBoolean("snapV2Enabled", true),
        snapV3Enabled = optBoolean("snapV3Enabled", true),
        redditBlockPopular = optBoolean("redditBlockPopular", true),
        redditBlockNews = optBoolean("redditBlockNews", true),
        redditBlockLatest = optBoolean("redditBlockLatest", false)
    )

    companion object {
        const val PREFS_NAME = "socialblock_settings"
        private const val KEY_STATE_JSON = "settings_state_v1"
    }
}
