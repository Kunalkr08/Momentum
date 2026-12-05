package com.momentum.app.data.local.entity

import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation

data class GoalWithRelations(
    @Embedded val goal: GoalEntity,
    @Relation(parentColumn = "id", entityColumn = "goalId")
    val milestones: List<GoalMilestoneEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = GoalHabitCrossRef::class,
            parentColumn = "goalId",
            entityColumn = "habitId",
        ),
    )
    val habits: List<HabitEntity>,
)
