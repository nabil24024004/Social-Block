package com.neosparkx.socialblock.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "usage_events")
data class UsageEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateKey: String,          // yyyy-MM-dd
    val hourOfDay: Int,           // 0..23
    val platformKey: String,      // instagram, youtube, etc. or packageName
    val eventType: String,        // "web_seconds", "reel_blocked", "limit_hit", "door_try", "push_redirect", "feed_open", "app_blocked"
    val value: Int = 1,
    val timestampMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "focus_sessions")
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateKey: String,
    val presetId: String,
    val durationMinutes: Int,
    val hardMode: Boolean,
    val completed: Boolean,
    val startedAtMillis: Long,
    val endedAtMillis: Long
)

@Entity(tableName = "sleep_nights")
data class SleepNightEntity(
    @PrimaryKey val dateKey: String, // yyyy-MM-dd
    val bedtimeMinutes: Int,
    val wakeMinutes: Int,
    val completed: Boolean,
    val recordedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "award_unlocks")
data class AwardUnlockEntity(
    @PrimaryKey val awardId: Int,
    val unlockedAtMillis: Long,
    val seenByUser: Boolean = false
)

@Entity(tableName = "kid_profiles")
data class KidProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val age: Int,
    val avatarColorHex: Long,
    val dailyLimitMinutes: Int,
    val bedtimeMinutes: Int,
    val wakeMinutes: Int,
    val enabledPlatformsCsv: String,
    val blockedNativePackagesCsv: String,
    val lockedRulesJson: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)
