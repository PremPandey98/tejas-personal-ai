package com.prem.tejas.data.local.entity

import androidx.room.Embedded
import androidx.room.Relation

data class GoalWithMilestonesRelation(
    @Embedded val goal: GoalEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "goal_id"
    )
    val milestones: List<GoalMilestoneEntity>
)

