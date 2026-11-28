package com.neosparkx.socialblock.data

import com.neosparkx.socialblock.data.db.AwardUnlockEntity
import com.neosparkx.socialblock.data.db.DailyUsageTotal
import com.neosparkx.socialblock.data.db.FocusSessionEntity
import com.neosparkx.socialblock.data.db.HourlyUsageTotal
import com.neosparkx.socialblock.data.db.KidProfileEntity
import com.neosparkx.socialblock.data.db.PlatformUsageTotal
import com.neosparkx.socialblock.data.db.SleepNightEntity
import com.neosparkx.socialblock.data.db.SocialBlockDao
import com.neosparkx.socialblock.data.db.UsageEventEntity
import com.neosparkx.socialblock.model.AwardProgress
import com.neosparkx.socialblock.model.LocalAwardDef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

class UsageRepository(
    private val dao: SocialBlockDao,
    private val settingsStore: SettingsStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun todayKey(): String = LocalDate.now().toString()
    fun thirtyDaysAgoKey(): String = LocalDate.now().minusDays(29).toString()

    fun observeTodayWebSeconds(): Flow<Int> =
        dao.observeDailyTotal(todayKey(), "web_seconds")

    fun observeTodayPlatformSeconds(): Flow<List<PlatformUsageTotal>> =
        dao.observeDailyPlatformSeconds(todayKey())

    fun observeTodayBlocks(): Flow<Int> =
        dao.observeDailyBlocks(todayKey())

    fun observeLifetimeBlocks(): Flow<Int> =
        dao.observeLifetimeBlocks()

    fun observeLast30DaysSeconds(): Flow<List<DailyUsageTotal>> =
        dao.observeDailySecondsSince(thirtyDaysAgoKey())

    fun observeLast30DaysHourlyHeatmap(): Flow<List<HourlyUsageTotal>> =
        dao.observeHourlyHeatmapSince(thirtyDaysAgoKey())

    fun observeCompletedFocusMinutes(): Flow<Int> =
        dao.observeCompletedFocusMinutes()

    fun observeRecentFocusSessions(): Flow<List<FocusSessionEntity>> =
        dao.observeRecentFocusSessions()

    fun observeCompletedSleepNights(): Flow<Int> =
        dao.observeCompletedSleepNights()

    fun observeAwardUnlocks(): Flow<List<AwardUnlockEntity>> =
        dao.observeAwardUnlocks()

    fun observeKidProfiles(): Flow<List<KidProfileEntity>> =
        dao.observeKidProfiles()

    fun recordEventAsync(platformKey: String, eventType: String, value: Int = 1) {
        scope.launch {
            recordEvent(platformKey, eventType, value)
        }
    }

    suspend fun recordEvent(platformKey: String, eventType: String, value: Int = 1) {
        dao.insertUsageEvent(
            UsageEventEntity(
                dateKey = todayKey(),
                hourOfDay = LocalTime.now().hour,
                platformKey = platformKey,
                eventType = eventType,
                value = value
            )
        )
        evaluateAndUnlockAwards()
    }

    suspend fun getTodayPlatformMinutes(platformKey: String): Int {
        return dao.getDailyPlatformSeconds(todayKey(), platformKey) / 60
    }

    suspend fun getTodayPlatformSeconds(platformKey: String): Int {
        return dao.getDailyPlatformSeconds(todayKey(), platformKey)
    }

    suspend fun getTodayPlatformSecondsAll(): List<PlatformUsageTotal> {
        return dao.getDailyPlatformSecondsAll(todayKey())
    }

    suspend fun getDailySecondsSince(sinceDateKey: String): List<DailyUsageTotal> {
        return dao.getDailySecondsSince(sinceDateKey)
    }

    suspend fun getHourlyHeatmapSince(sinceDateKey: String): List<HourlyUsageTotal> {
        return dao.getHourlyHeatmapSince(sinceDateKey)
    }

    suspend fun getTodayHourlyHeatmap(): List<HourlyUsageTotal> {
        return dao.getHourlyHeatmapForDate(todayKey())
    }

    suspend fun getTodayBlocks(): Int {
        return dao.getDailyBlocks(todayKey())
    }

    suspend fun getTodayFocusMinutes(): Int {
        return dao.getTodayFocusMinutes(todayKey())
    }

    suspend fun getCompletedFocusMinutes(): Int {
        return dao.getCompletedFocusMinutes()
    }

    suspend fun recordFocusSession(
        presetId: String,
        durationMinutes: Int,
        hardMode: Boolean,
        completed: Boolean,
        startedAtMillis: Long,
        endedAtMillis: Long = System.currentTimeMillis()
    ) {
        dao.insertFocusSession(
            FocusSessionEntity(
                dateKey = todayKey(),
                presetId = presetId,
                durationMinutes = durationMinutes,
                hardMode = hardMode,
                completed = completed,
                startedAtMillis = startedAtMillis,
                endedAtMillis = endedAtMillis
            )
        )
        evaluateAndUnlockAwards()
    }

    suspend fun recordSleepNightCompleted(bedtimeMinutes: Int, wakeMinutes: Int) {
        dao.upsertSleepNight(
            SleepNightEntity(
                dateKey = todayKey(),
                bedtimeMinutes = bedtimeMinutes,
                wakeMinutes = wakeMinutes,
                completed = true
            )
        )
        evaluateAndUnlockAwards()
    }

    suspend fun computeAwardProgress(): AwardProgress {
        val goalSec = settingsStore.current.dailyGoalMinutes * 60
        val dailyTotals = dao.getAllDailySeconds()
        val goalDays = dailyTotals.count { it.totalValue <= goalSec }
        val focusMin = dao.getCompletedFocusMinutes()
        val sleepNights = dao.getCompletedSleepNights()
        return AwardProgress(
            startedToday = settingsStore.current.onboardingDone || dailyTotals.isNotEmpty(),
            goalDays = maxOf(goalDays, if (settingsStore.current.onboardingDone) 1 else 0),
            focusMinutes = focusMin,
            sleepNights = sleepNights
        )
    }

    suspend fun evaluateAndUnlockAwards(): List<LocalAwardDef> {
        val progress = computeAwardProgress()
        val existing = dao.getUnlockedAwardIds().toSet()
        val newlyUnlocked = AwardEvaluator.newlyUnlockedIds(progress, existing)
        val now = System.currentTimeMillis()
        for (def in newlyUnlocked) {
            dao.insertAwardUnlock(AwardUnlockEntity(awardId = def.id, unlockedAtMillis = now))
        }
        return newlyUnlocked
    }

    suspend fun markAwardSeen(awardId: Int) = dao.markAwardSeen(awardId)

    suspend fun saveKidProfile(profile: KidProfileEntity): Long = dao.upsertKidProfile(profile)

    suspend fun deleteKidProfile(id: Long) = dao.deleteKidProfile(id)

    suspend fun getKidProfile(id: Long): KidProfileEntity? = dao.getKidProfile(id)
}
