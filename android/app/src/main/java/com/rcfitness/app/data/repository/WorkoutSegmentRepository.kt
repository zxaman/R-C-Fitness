package com.rcfitness.app.data.repository

import com.rcfitness.app.data.dao.WorkoutSegmentDao
import com.rcfitness.app.data.entities.WorkoutSegmentEntity

class WorkoutSegmentRepository(private val segments: WorkoutSegmentDao) {
    fun insert(segment: WorkoutSegmentEntity): Long {
        WorkoutRepository.validateSegment(segment)
        return segments.insert(segment)
    }

    fun getForWorkout(workoutId: String): List<WorkoutSegmentEntity> {
        require(workoutId.isNotBlank()) { "Workout id is required." }
        return segments.getForWorkout(workoutId)
    }

    fun getOpenForWorkout(workoutId: String): List<WorkoutSegmentEntity> {
        require(workoutId.isNotBlank()) { "Workout id is required." }
        return segments.getOpenForWorkout(workoutId)
    }

    /** Closes exactly one open segment using a conditional update to prevent double-closing. */
    fun closeOpenForWorkout(
        workoutId: String,
        endedAt: Long,
        endElapsedRealtimeMs: Long
    ): WorkoutSegmentEntity {
        require(workoutId.isNotBlank()) { "Workout id is required." }
        require(endedAt >= 0) { "Segment end time must be non-negative." }
        require(endElapsedRealtimeMs >= 0) { "Elapsed segment end must be non-negative." }

        val closedSegment = segments.closeExactlyOneOpenSegment(
            workoutId = workoutId,
            endedAt = endedAt,
            endElapsedRealtimeMs = endElapsedRealtimeMs
        )
        WorkoutRepository.validateSegment(closedSegment)
        return closedSegment
    }
}
