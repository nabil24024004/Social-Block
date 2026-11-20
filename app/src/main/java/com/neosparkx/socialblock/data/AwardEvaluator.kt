package com.neosparkx.socialblock.data

import com.neosparkx.socialblock.model.AwardCategory
import com.neosparkx.socialblock.model.AwardProgress
import com.neosparkx.socialblock.model.LocalAwardDef

data class EvaluatedAward(
    val def: LocalAwardDef,
    val currentValue: Int,
    val unlocked: Boolean,
    val progressFraction: Float
)

/**
 * Pure local award evaluator for the 16 non-referral SocialBlock milestones.
 */
object AwardEvaluator {

    fun evaluateAll(progress: AwardProgress): List<EvaluatedAward> {
        return LocalAwardDef.all.map { def ->
            val current = when (def.category) {
                AwardCategory.START -> if (progress.startedToday) 1 else 0
                AwardCategory.GOALS -> progress.goalDays
                AwardCategory.FOCUS -> progress.focusMinutes
                AwardCategory.SLEEP -> progress.sleepNights
            }
            val unlocked = current >= def.target
            val frac = if (def.target <= 0) 1f else (current.toFloat() / def.target.toFloat()).coerceIn(0f, 1f)
            EvaluatedAward(
                def = def,
                currentValue = current,
                unlocked = unlocked,
                progressFraction = frac
            )
        }
    }

    fun newlyUnlockedIds(progress: AwardProgress, alreadyUnlockedIds: Set<Int>): List<LocalAwardDef> {
        return evaluateAll(progress)
            .filter { it.unlocked && it.def.id !in alreadyUnlockedIds }
            .map { it.def }
    }
}
