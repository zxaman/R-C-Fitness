package com.rcfitness.app.data.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.rcfitness.app.data.model.ActivityType
import com.rcfitness.app.data.model.WorkoutStatus

@Entity(
    tableName = "workouts",
    indices = [
        Index(value = ["activityType", "startTime"]),
        Index(value = ["startTime"])
    ]
)
data class WorkoutEntity(
    @PrimaryKey val id: String,
    val activityType: ActivityType,
    val startTime: Long,
    val endTime: Long?,
    val durationSeconds: Long,
    val movingDurationSeconds: Long,
    val distanceMeters: Double,
    val averageSpeed: Double,
    val maximumSpeed: Double,
    val averagePaceSecondsPerKm: Double?,
    val calories: Double?,
    val status: WorkoutStatus,
    val timeZoneId: String,
    val lastHeartbeatAt: Long?,
    val bootCount: Int?,
    val bodyMassKgSnapshot: Double?,
    val createdAt: Long,
    val updatedAt: Long
)
