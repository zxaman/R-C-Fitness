package com.rcfitness.app.data.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "workout_segments",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["workoutId", "startedAt"])]
)
data class WorkoutSegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: String,
    val startedAt: Long,
    val endedAt: Long?,
    val startElapsedRealtimeMs: Long,
    val endElapsedRealtimeMs: Long?,
    val bootCount: Int?
)
