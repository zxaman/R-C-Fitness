package com.rcfitness.app.data.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "workout_locations",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["workoutId", "recordedAt"]),
        Index(value = ["workoutId", "sequenceNumber"], unique = true),
        Index(value = ["recordedAt"])
    ]
)
data class WorkoutLocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: String,
    val sequenceNumber: Int,
    val latitude: Double,
    val longitude: Double,
    val altitude: Double?,
    val accuracy: Double,
    val speed: Double?,
    val recordedAt: Long,
    val distanceEligible: Boolean,
    val rejectionReason: String?
)
