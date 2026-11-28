package com.neosparkx.socialblock.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class PlatformUsageTotal(
    val platformKey: String,
    val totalValue: Int
)

data class DailyUsageTotal(
    val dateKey: String,
    val totalValue: Int
)

data class HourlyUsageTotal(
    val hourOfDay: Int,
    val totalValue: Int
)

@Dao
interface SocialBlockDao {

    // --- Usage Events ---
    @Insert
    suspend fun insertUsageEvent(event: UsageEventEntity): Long

    @Query(
        "SELECT COALESCE(SUM(value), 0) FROM usage_events " +
            "WHERE dateKey = :dateKey AND eventType = :eventType"
    )
    fun observeDailyTotal(dateKey: String, eventType: String): Flow<Int>

    @Query(
        "SELECT COALESCE(SUM(value), 0) FROM usage_events " +
            "WHERE dateKey = :dateKey AND eventType = :eventType"
    )
    suspend fun getDailyTotal(dateKey: String, eventType: String): Int

    @Query(
        "SELECT COALESCE(SUM(value), 0) FROM usage_events " +
            "WHERE dateKey = :dateKey AND platformKey = :platformKey AND eventType = 'web_seconds'"
    )
    suspend fun getDailyPlatformSeconds(dateKey: String, platformKey: String): Int

    @Query(
        "SELECT platformKey, COALESCE(SUM(value), 0) AS totalValue FROM usage_events " +
            "WHERE dateKey = :dateKey AND eventType = 'web_seconds' GROUP BY platformKey"
    )
    fun observeDailyPlatformSeconds(dateKey: String): Flow<List<PlatformUsageTotal>>

    @Query(
        "SELECT platformKey, COALESCE(SUM(value), 0) AS totalValue FROM usage_events " +
            "WHERE dateKey = :dateKey AND eventType = 'web_seconds' GROUP BY platformKey"
    )
    suspend fun getDailyPlatformSecondsAll(dateKey: String): List<PlatformUsageTotal>

    @Query(
        "SELECT dateKey, COALESCE(SUM(value), 0) AS totalValue FROM usage_events " +
            "WHERE dateKey >= :sinceDateKey AND eventType = 'web_seconds' " +
            "GROUP BY dateKey ORDER BY dateKey ASC"
    )
    fun observeDailySecondsSince(sinceDateKey: String): Flow<List<DailyUsageTotal>>

    @Query(
        "SELECT dateKey, COALESCE(SUM(value), 0) AS totalValue FROM usage_events " +
            "WHERE dateKey >= :sinceDateKey AND eventType = 'web_seconds' " +
            "GROUP BY dateKey ORDER BY dateKey ASC"
    )
    suspend fun getDailySecondsSince(sinceDateKey: String): List<DailyUsageTotal>

    @Query(
        "SELECT hourOfDay, COALESCE(SUM(value), 0) AS totalValue FROM usage_events " +
            "WHERE dateKey >= :sinceDateKey AND eventType = 'web_seconds' " +
            "GROUP BY hourOfDay ORDER BY hourOfDay ASC"
    )
    fun observeHourlyHeatmapSince(sinceDateKey: String): Flow<List<HourlyUsageTotal>>

    @Query(
        "SELECT hourOfDay, COALESCE(SUM(value), 0) AS totalValue FROM usage_events " +
            "WHERE dateKey >= :sinceDateKey AND eventType = 'web_seconds' " +
            "GROUP BY hourOfDay ORDER BY hourOfDay ASC"
    )
    suspend fun getHourlyHeatmapSince(sinceDateKey: String): List<HourlyUsageTotal>

    @Query(
        "SELECT hourOfDay, COALESCE(SUM(value), 0) AS totalValue FROM usage_events " +
            "WHERE dateKey = :dateKey AND eventType = 'web_seconds' " +
            "GROUP BY hourOfDay ORDER BY hourOfDay ASC"
    )
    suspend fun getHourlyHeatmapForDate(dateKey: String): List<HourlyUsageTotal>

    @Query(
        "SELECT COALESCE(SUM(value), 0) FROM usage_events " +
            "WHERE eventType IN ('reel_blocked', 'app_blocked', 'door_try')"
    )
    fun observeLifetimeBlocks(): Flow<Int>

    @Query(
        "SELECT COALESCE(SUM(value), 0) FROM usage_events " +
            "WHERE dateKey = :dateKey AND eventType IN ('reel_blocked', 'app_blocked', 'door_try')"
    )
    fun observeDailyBlocks(dateKey: String): Flow<Int>

    @Query(
        "SELECT COALESCE(SUM(value), 0) FROM usage_events " +
            "WHERE dateKey = :dateKey AND eventType IN ('reel_blocked', 'app_blocked', 'door_try')"
    )
    suspend fun getDailyBlocks(dateKey: String): Int

    @Query(
        "SELECT COUNT(DISTINCT dateKey) FROM usage_events " +
            "WHERE eventType = 'web_seconds'"
    )
    suspend fun countActiveUsageDays(): Int

    @Query(
        "SELECT dateKey, COALESCE(SUM(value), 0) AS totalValue FROM usage_events " +
            "WHERE eventType = 'web_seconds' GROUP BY dateKey"
    )
    suspend fun getAllDailySeconds(): List<DailyUsageTotal>

    // --- Focus Sessions ---
    @Insert
    suspend fun insertFocusSession(session: FocusSessionEntity): Long

    @Query("SELECT * FROM focus_sessions ORDER BY startedAtMillis DESC LIMIT 50")
    fun observeRecentFocusSessions(): Flow<List<FocusSessionEntity>>

    @Query("SELECT COALESCE(SUM(durationMinutes), 0) FROM focus_sessions WHERE completed = 1")
    fun observeCompletedFocusMinutes(): Flow<Int>

    @Query("SELECT COALESCE(SUM(durationMinutes), 0) FROM focus_sessions WHERE completed = 1")
    suspend fun getCompletedFocusMinutes(): Int

    @Query("SELECT COALESCE(SUM(durationMinutes), 0) FROM focus_sessions WHERE dateKey = :dateKey AND completed = 1")
    suspend fun getTodayFocusMinutes(dateKey: String): Int

    // --- Sleep Nights ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSleepNight(night: SleepNightEntity)

    @Query("SELECT COUNT(*) FROM sleep_nights WHERE completed = 1")
    fun observeCompletedSleepNights(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sleep_nights WHERE completed = 1")
    suspend fun getCompletedSleepNights(): Int

    @Query("SELECT * FROM sleep_nights ORDER BY dateKey DESC LIMIT 30")
    fun observeRecentSleepNights(): Flow<List<SleepNightEntity>>

    // --- Local Awards ---
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAwardUnlock(unlock: AwardUnlockEntity)

    @Query("SELECT * FROM award_unlocks ORDER BY unlockedAtMillis DESC")
    fun observeAwardUnlocks(): Flow<List<AwardUnlockEntity>>

    @Query("SELECT awardId FROM award_unlocks")
    suspend fun getUnlockedAwardIds(): List<Int>

    @Query("UPDATE award_unlocks SET seenByUser = 1 WHERE awardId = :awardId")
    suspend fun markAwardSeen(awardId: Int)

    // --- Kid Profiles ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKidProfile(profile: KidProfileEntity): Long

    @Update
    suspend fun updateKidProfile(profile: KidProfileEntity)

    @Query("DELETE FROM kid_profiles WHERE id = :id")
    suspend fun deleteKidProfile(id: Long)

    @Query("SELECT * FROM kid_profiles ORDER BY createdAtMillis ASC")
    fun observeKidProfiles(): Flow<List<KidProfileEntity>>

    @Query("SELECT * FROM kid_profiles WHERE id = :id LIMIT 1")
    suspend fun getKidProfile(id: Long): KidProfileEntity?
}
