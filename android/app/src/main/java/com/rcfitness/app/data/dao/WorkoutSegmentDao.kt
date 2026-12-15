package com.rcfitness.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.rcfitness.app.data.entities.WorkoutSegmentEntity

@Dao
interface WorkoutSegmentDao {
    @Insert
    fun insert(segment: WorkoutSegmentEntity): Long

    @Query("SELECT * FROM workout_segments WHERE workoutId = :workoutId ORDER BY startedAt ASC")
    fun getForWorkout(workoutId: String): List<WorkoutSegmentEntity>

    @Query("SELECT COUNT(*) FROM workout_segments WHERE workoutId = :workoutId")
    fun countForWorkout(workoutId: String): Int
}
