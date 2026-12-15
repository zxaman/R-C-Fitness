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
}
