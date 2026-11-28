package com.neosparkx.socialblock.model

import androidx.annotation.DrawableRes
import com.neosparkx.socialblock.R

enum class Platform(
    val key: String,
    val shortKey: String,
    val displayName: String,
    val startUrl: String,
    val brandColorHex: Long,
    @DrawableRes val paintedIconRes: Int,
    @DrawableRes val classicIconRes: Int,
    val nativePackages: Set<String>,
    val shortFormLabel: String
) {
    INSTAGRAM(
        key = "instagram",
        shortKey = "ig",
        displayName = "Instagram",
        startUrl = "https://www.instagram.com/",
        brandColorHex = 0xFFE4405F,
        paintedIconRes = R.drawable.ic_instagram_painted,
        classicIconRes = R.drawable.ic_instagram_classic,
        nativePackages = setOf("com.instagram.android", "com.instagram.lite"),
        shortFormLabel = "Reels"
    ),
    YOUTUBE(
        key = "youtube",
        shortKey = "yt",
        displayName = "YouTube",
        startUrl = "https://m.youtube.com/",
        brandColorHex = 0xFFFF0000,
        paintedIconRes = R.drawable.ic_youtube_painted,
        classicIconRes = R.drawable.ic_youtube_classic,
        nativePackages = setOf("com.google.android.youtube"),
        shortFormLabel = "Shorts"
    ),
    TIKTOK(
        key = "tiktok",
        shortKey = "tt",
        displayName = "TikTok",
        startUrl = "https://www.tiktok.com/",
        brandColorHex = 0xFF121212,
        paintedIconRes = R.drawable.ic_tiktok_painted,
        classicIconRes = R.drawable.ic_tiktok_classic,
        nativePackages = setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go"),
        shortFormLabel = "For You"
    ),
    SNAPCHAT(
        key = "snapchat",
        shortKey = "snap",
        displayName = "Snapchat",
        startUrl = "https://web.snapchat.com/",
        brandColorHex = 0xFFFFFC00,
        paintedIconRes = R.drawable.ic_snapchat_painted,
        classicIconRes = R.drawable.ic_snapchat_classic,
        nativePackages = setOf("com.snapchat.android"),
        shortFormLabel = "Spotlight"
    ),
    TWITTER(
        key = "twitter",
        shortKey = "tw",
        displayName = "X / Twitter",
        startUrl = "https://x.com/home",
        brandColorHex = 0xFF1A1814,
        paintedIconRes = R.drawable.ic_twitter_painted,
        classicIconRes = R.drawable.ic_twitter_classic,
        nativePackages = setOf("com.twitter.android", "com.twitter.android.lite"),
        shortFormLabel = "For You"
    ),
    FACEBOOK(
        key = "facebook",
        shortKey = "fb",
        displayName = "Facebook",
        startUrl = "https://m.facebook.com/",
        brandColorHex = 0xFF1877F2,
        paintedIconRes = R.drawable.ic_facebook_painted,
        classicIconRes = R.drawable.ic_facebook_classic,
        nativePackages = setOf("com.facebook.katana", "com.facebook.lite"),
        shortFormLabel = "Reels"
    ),
    LINKEDIN(
        key = "linkedin",
        shortKey = "li",
        displayName = "LinkedIn",
        startUrl = "https://www.linkedin.com/feed/",
        brandColorHex = 0xFF0A66C2,
        paintedIconRes = R.drawable.ic_linkedin_painted,
        classicIconRes = R.drawable.ic_linkedin_classic,
        nativePackages = setOf("com.linkedin.android"),
        shortFormLabel = "Feed"
    ),
    REDDIT(
        key = "reddit",
        shortKey = "rd",
        displayName = "Reddit",
        startUrl = "https://www.reddit.com/",
        brandColorHex = 0xFFFF4500,
        paintedIconRes = R.drawable.ic_reddit_painted,
        classicIconRes = R.drawable.ic_reddit_classic,
        nativePackages = setOf("com.reddit.frontpage"),
        shortFormLabel = "Popular"
    );

    companion object {
        val primarySeven: List<Platform> = listOf(
            INSTAGRAM, YOUTUBE, TIKTOK, SNAPCHAT, TWITTER, FACEBOOK, LINKEDIN
        )

        fun fromKey(raw: String?): Platform? {
            if (raw.isNullOrBlank()) return null
            val norm = raw.trim().lowercase()
            return entries.firstOrNull {
                it.key == norm || it.shortKey == norm || it.name.lowercase() == norm ||
                    (norm == "x" && it == TWITTER)
            }
        }

        fun fromPackage(pkg: String): Platform? =
            entries.firstOrNull { pkg in it.nativePackages }

        /**
         * Ensures a saved platform order contains every [Platform] exactly once,
         * preserving the user's chosen order and appending any missing entries.
         */
        fun normalizeOrder(saved: List<Platform>?): List<Platform> {
            val defaultAll = entries.toList()
            if (saved.isNullOrEmpty()) return defaultAll
            val ordered = LinkedHashSet<Platform>(defaultAll.size)
            saved.forEach { ordered.add(it) }
            defaultAll.forEach { ordered.add(it) }
            return ordered.toList()
        }

        /**
         * Returns a normalized platform list with the item at [fromIndex] moved to [toIndex].
         */
        fun moveInOrder(order: List<Platform>, fromIndex: Int, toIndex: Int): List<Platform> {
            val normalized = normalizeOrder(order).toMutableList()
            if (fromIndex !in normalized.indices || toIndex !in normalized.indices || fromIndex == toIndex) {
                return normalized
            }
            val moved = normalized.removeAt(fromIndex)
            normalized.add(toIndex, moved)
            return normalized
        }

        /**
         * Moves [platform] by [delta] positions (-1 for earlier, +1 for later), clamped to list bounds.
         */
        fun movePlatformBy(order: List<Platform>, platform: Platform, delta: Int): List<Platform> {
            val normalized = normalizeOrder(order)
            val fromIndex = normalized.indexOf(platform)
            if (fromIndex < 0 || delta == 0) return normalized
            val toIndex = (fromIndex + delta).coerceIn(0, normalized.lastIndex)
            return moveInOrder(normalized, fromIndex, toIndex)
        }
    }
}

enum class MainTab(val route: String, val label: String) {
    HOME("home", "Home"),
    WEBAPPS("webapps", "Apps"),
    BLOCKING("blocking", "Blocking"),
    SLEEP("sleep", "Sleep"),
    FAMILY("family", "Family"),
    PROFILE("profile", "Profile")
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AccountMode(val key: String) {
    PERSONAL("personal"),
    PARENT("parent"),
    KID("kid");

    companion object {
        fun fromKey(raw: String?): AccountMode =
            entries.firstOrNull { it.key == raw } ?: PERSONAL
    }
}

enum class HardcoreChallengeType(val key: String, val title: String, val subtitle: String) {
    MATH("math", "Math Equations", "Solve 3 multi-step arithmetic problems to unlock"),
    HOLD_60S("hold_60s", "60-Second Hold", "Hold the unlock button continuously for 60 seconds"),
    PHRASE("phrase", "Intentionality Pledge", "Type the full accountability pledge verbatim"),
    PIN("pin", "Parental PIN", "Require your on-device Parental PIN to override");

    companion object {
        fun fromKey(raw: String?): HardcoreChallengeType =
            entries.firstOrNull { it.key == raw } ?: MATH
    }
}

data class FocusPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val durationMinutes: Int,
    @DrawableRes val artworkRes: Int
) {
    companion object {
        val defaults = listOf(
            FocusPreset("focus_sprint", "Focus Sprint", "25 min quick deep burst", 25, R.drawable.preset_focus_sprint),
            FocusPreset("study_session", "Study Session", "45 min distraction-free study", 45, R.drawable.preset_study_session),
            FocusPreset("deep_work", "Deep Work", "90 min uninterrupted flow", 90, R.drawable.preset_deep_work),
            FocusPreset("half_day", "Half Day", "4 hours full shield", 240, R.drawable.preset_half_day),
            FocusPreset("work_day", "Work Day", "8 hours complete lock-in", 480, R.drawable.preset_work_day)
        )
    }
}

enum class WebBlockerCategory(
    val prefKey: String,
    val jsonKey: String,
    val title: String,
    val description: String
) {
    ADULT("webBlockerPresetAdult", "adult", "Adult Content", "Block pornography, adult & explicit sites via DNS"),
    GAMBLING("webBlockerPresetGambling", "gambling", "Gambling", "Block casino & poker websites"),
    GAMING("webBlockerPresetGaming", "gaming", "Gaming", "Block browser gaming & streaming portals"),
    SPORTS_BETTING("webBlockerPresetSportsBetting", "sports_betting", "Sports Betting", "Block sportsbooks & odds apps")
}

enum class AwardCategory { START, GOALS, FOCUS, SLEEP }

data class LocalAwardDef(
    val id: Int,
    val tier: Int,
    @DrawableRes val iconRes: Int,
    val title: String,
    val subtitle: String,
    val requirementText: String,
    val category: AwardCategory,
    val target: Int
) {
    companion object {
        // Exact 16 non-referral local awards from Lie/j9; (omitting referral #8 & #10)
        val all: List<LocalAwardDef> = listOf(
            LocalAwardDef(12, 0, R.drawable.sociallite_logo, "Day One", "Took control today", "Complete onboarding & start your first focus day", AwardCategory.START, 1),
            LocalAwardDef(1, 1, R.drawable.award_01_bronze_resolve, "Bronze Resolve", "3 goal days", "Stay under daily goal for 3 days", AwardCategory.GOALS, 3),
            LocalAwardDef(2, 1, R.drawable.award_02_first_light, "First Light", "25 focus mins", "Complete 25 minutes of Focus blocking", AwardCategory.FOCUS, 25),
            LocalAwardDef(3, 2, R.drawable.award_03_silver_rhythm, "Silver Rhythm", "7 goal days", "Stay under daily goal for 7 days", AwardCategory.GOALS, 7),
            LocalAwardDef(4, 2, R.drawable.award_04_sociallite_warrior, "SocialBlock Warrior", "5 focus hours", "Accumulate 300 minutes of Focus blocking", AwardCategory.FOCUS, 300),
            LocalAwardDef(5, 3, R.drawable.award_05_golden_momentum, "Golden Momentum", "30 goal days", "Stay under daily goal for 30 days", AwardCategory.GOALS, 30),
            LocalAwardDef(6, 3, R.drawable.award_06_calm_keeper, "Calm Keeper", "30 sleep nights", "Complete 30 protected sleep nights", AwardCategory.SLEEP, 30),
            LocalAwardDef(7, 4, R.drawable.award_07_diamond_mind, "Diamond Mind", "90 goal days", "Stay under daily goal for 90 days", AwardCategory.GOALS, 90),
            LocalAwardDef(9, 5, R.drawable.award_09_focus_sovereign, "Focus Sovereign", "180 goal days", "Stay under daily goal for 180 days", AwardCategory.GOALS, 180),
            LocalAwardDef(11, 6, R.drawable.award_11_sociallite_legend, "SocialBlock Legend", "365 goal days", "Stay under daily goal for 365 days", AwardCategory.GOALS, 365),
            LocalAwardDef(13, 1, R.drawable.award_13_fresh_start, "Fresh Start", "7 sleep nights", "Complete 7 protected sleep nights", AwardCategory.SLEEP, 7),
            LocalAwardDef(14, 4, R.drawable.award_14_in_bloom, "In Bloom", "90 sleep nights", "Complete 90 protected sleep nights", AwardCategory.SLEEP, 90),
            LocalAwardDef(15, 3, R.drawable.award_15_silver_focus, "Silver Focus", "10 focus hours", "Accumulate 600 minutes of Focus blocking", AwardCategory.FOCUS, 600),
            LocalAwardDef(16, 4, R.drawable.award_16_steel_focus, "Steel Focus", "25 focus hours", "Accumulate 1,500 minutes of Focus blocking", AwardCategory.FOCUS, 1500),
            LocalAwardDef(17, 5, R.drawable.award_17_carbon_focus, "Carbon Focus", "50 focus hours", "Accumulate 3,000 minutes of Focus blocking", AwardCategory.FOCUS, 3000),
            LocalAwardDef(18, 6, R.drawable.award_18_focus_crown, "Focus Crown", "100 focus hours", "Accumulate 6,000 minutes of Focus blocking", AwardCategory.FOCUS, 6000)
        )
    }
}

data class AwardProgress(
    val startedToday: Boolean = false,
    val goalDays: Int = 0,
    val focusMinutes: Int = 0,
    val sleepNights: Int = 0
)

data class InstagramAccountSlot(
    val slotIndex: Int,
    val label: String
)

data class PlatformWebRules(
    // Instagram
    val igBlockReels: Boolean = true,
    val igBlockExplore: Boolean = true,
    val igFavoritesOnly: Boolean = false,
    val igBlockStories: Boolean = false,
    val igBlockFeed: Boolean = false,
    val igBlockSaved: Boolean = false,
    val igBlockSuggested: Boolean = true,
    val igBlockAds: Boolean = true,
    val igBlockStoryAds: Boolean = true,
    val igHideComments: Boolean = false,
    val igHideCaptions: Boolean = false,
    val igHideBottomNav: Boolean = false,
    val igCatchUpScrollWall: Boolean = true,
    val igDmScrollLock: Boolean = true,
    val igDmsOnly: Boolean = false,
    val igDismissUseAppBanner: Boolean = true,
    val igSessionBannerEnabled: Boolean = true,
    // YouTube
    val ytBlockShorts: Boolean = true,
    val ytBlockRecommendations: Boolean = false,
    val ytBlockAds: Boolean = true,
    val ytBackgroundPlay: Boolean = true,
    val ytSearchOnly: Boolean = false,
    // Facebook
    val fbBlockReels: Boolean = true,
    val fbBlockExplore: Boolean = true,
    val fbFavoritesOnly: Boolean = false,
    val fbBlockSuggested: Boolean = true,
    val fbBlockAds: Boolean = true,
    val fbBlockStoryAds: Boolean = false,
    val fbHideComments: Boolean = false,
    val fbHideCaptions: Boolean = false,
    val fbHideBottomNav: Boolean = false,
    val fbCatchUpScrollWall: Boolean = true,
    val fbDmScrollLock: Boolean = true,
    val fbBlockStories: Boolean = false,
    val fbDmsOnly: Boolean = false,
    val fbSessionBannerEnabled: Boolean = true,
    val fbHideHome: Boolean = false,
    val fbHidePeople: Boolean = false,
    val fbHideMessenger: Boolean = false,
    val fbHideNotifications: Boolean = false,
    val fbHideMarketplace: Boolean = false,
    val fbMarketplaceMode: Boolean = false,
    val fbOnlyMyNetwork: Boolean = false,
    // TikTok
    val ttDmsOnly: Boolean = false,
    val ttBlockExplore: Boolean = true,
    val ttBlockLive: Boolean = true,
    val ttBlockShop: Boolean = true,
    val ttBlockSearch: Boolean = false,
    val ttBlockUpload: Boolean = false,
    // Twitter / X
    val twBlockForYou: Boolean = true,
    val twBlockTrending: Boolean = true,
    val twBlockPromoted: Boolean = true,
    val twGrayscale: Boolean = false,
    // LinkedIn
    val liBlockNews: Boolean = true,
    val liBlockGames: Boolean = true,
    val liBlockPromoted: Boolean = true,
    val liGrayscale: Boolean = false,
    // Snapchat
    val snapBlockSpotlight: Boolean = true,
    val snapBlockDiscover: Boolean = true,
    val snapBlockDownloadPrompts: Boolean = true,
    val snapV2Enabled: Boolean = true,
    val snapV3Enabled: Boolean = true,
    // Reddit
    val redditBlockPopular: Boolean = true,
    val redditBlockNews: Boolean = true,
    val redditBlockLatest: Boolean = false
)

data class DaySleepWindow(
    val dayOfWeek: Int, // 1=Mon .. 7=Sun
    val enabled: Boolean = true,
    val bedtimeMinutes: Int = 22 * 60 + 30, // 22:30
    val wakeMinutes: Int = 7 * 60 // 07:00
)

data class KidControlRule(
    val id: String,
    val title: String,
    val description: String,
    val lockedByParent: Boolean,
    val enabled: Boolean
)

/**
 * Detailed per-app timer and usage-control rule for any native Android app.
 */
data class NativeAppTimerRule(
    val packageName: String,
    val appLabel: String,
    val enabled: Boolean = true,
    val dailyLimitMinutes: Int = 30,     // 0 = unlimited
    val sessionLimitMinutes: Int = 0,    // 0 = off (continuous sitting cap)
    val cooldownMinutes: Int = 0,        // 0 = off (mandatory break after session cap)
    val maxDailyOpens: Int = 0,          // 0 = unlimited (launch count cap per day)
    val blockAllDay: Boolean = false,    // Always lock this native app
    val strictMode: Boolean = true       // Always enforce Hard Mode challenge on limit override
) {
    val hasActiveConstraint: Boolean
        get() = enabled && (
            blockAllDay ||
                dailyLimitMinutes > 0 ||
                sessionLimitMinutes > 0 ||
                maxDailyOpens > 0
            )
}
