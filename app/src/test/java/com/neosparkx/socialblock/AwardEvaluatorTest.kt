package com.neosparkx.socialblock

import com.neosparkx.socialblock.data.AwardEvaluator
import com.neosparkx.socialblock.model.AwardProgress
import com.neosparkx.socialblock.model.LocalAwardDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AwardEvaluatorTest {

    @Test
    fun hasExactlySixteenNonReferralAwards() {
        assertEquals(16, LocalAwardDef.all.size)
        val ids = LocalAwardDef.all.map { it.id }.toSet()
        // Referral awards #8 & #10 must be stripped
        assertFalse(8 in ids)
        assertFalse(10 in ids)
    }

    @Test
    fun unlocksMilestonesDeterministically() {
        val progress = AwardProgress(
            startedToday = true,
            goalDays = 7,
            focusMinutes = 300,
            sleepNights = 7
        )
        val evaluated = AwardEvaluator.evaluateAll(progress)
        val unlockedIds = evaluated.filter { it.unlocked }.map { it.def.id }.toSet()

        // Expected unlocked: 12 (Day One), 1 (3 goal days), 3 (7 goal days), 2 (25m focus), 4 (300m focus), 13 (7 sleep nights)
        assertEquals(setOf(12, 1, 3, 2, 4, 13), unlockedIds)

        val newly = AwardEvaluator.newlyUnlockedIds(progress, alreadyUnlockedIds = setOf(12, 1, 2))
        assertEquals(setOf(3, 4, 13), newly.map { it.id }.toSet())
        assertTrue(evaluated.first { it.def.id == 5 }.progressFraction in 0.2f..0.25f)
    }
}
