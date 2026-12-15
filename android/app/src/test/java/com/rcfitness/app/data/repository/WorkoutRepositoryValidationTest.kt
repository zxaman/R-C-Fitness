package com.rcfitness.app.data.repository

import com.rcfitness.app.data.entities.WorkoutEntity
import com.rcfitness.app.data.entities.WorkoutSegmentEntity
import com.rcfitness.app.data.model.ActivityType
import com.rcfitness.app.data.model.WorkoutStatus
import org.junit.Assert.assertThrows
import org.junit.Test

class WorkoutRepositoryValidationTest {
    @Test
    fun acceptsAConsistentWorkoutRecord() {
        WorkoutRepository.validateWorkout(workout())
    }

    @Test
    fun rejectsNegativeAndNonFiniteMeasurements() {
        assertThrows(IllegalArgumentException::class.java) {
            WorkoutRepository.validateWorkout(workout().copy(distanceMeters = -0.01))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WorkoutRepository.validateWorkout(workout().copy(averageSpeed = Double.NaN))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WorkoutRepository.validateWorkout(workout().copy(maximumSpeed = Double.POSITIVE_INFINITY))
        }
    }

    @Test
    fun rejectsInconsistentWorkoutTimesAndDurations() {
        assertThrows(IllegalArgumentException::class.java) {
            WorkoutRepository.validateWorkout(workout().copy(endTime = 999L))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WorkoutRepository.validateWorkout(workout().copy(movingDurationSeconds = 101L))
        }
    }

    @Test
    fun rejectsMismatchedSegmentEndMarkers() {
        val segment = WorkoutSegmentEntity(
            id = 0L,
            workoutId = "workout-validation",
            startedAt = 10_000L,
            endedAt = 12_000L,
            startElapsedRealtimeMs = 1_000L,
            endElapsedRealtimeMs = null,
            bootCount = 1
        )

        assertThrows(IllegalArgumentException::class.java) {
            WorkoutRepository.validateSegment(segment)
        }
    }

    private fun workout(): WorkoutEntity = WorkoutEntity(
        id = "workout-validation",
        activityType = ActivityType.RUNNING,
        startTime = 1_000L,
        endTime = 11_000L,
        durationSeconds = 100L,
        movingDurationSeconds = 90L,
        distanceMeters = 250.0,
        averageSpeed = 2.5,
        maximumSpeed = 3.2,
        averagePaceSecondsPerKm = 400.0,
        calories = null,
        status = WorkoutStatus.COMPLETED,
        timeZoneId = "UTC",
        lastHeartbeatAt = null,
        bootCount = 1,
        bodyMassKgSnapshot = null,
        createdAt = 1_000L,
        updatedAt = 11_000L
    )
}
