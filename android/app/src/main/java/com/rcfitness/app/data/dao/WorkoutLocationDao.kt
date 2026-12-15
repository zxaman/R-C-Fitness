package com.rcfitness.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.rcfitness.app.data.entities.WorkoutLocationEntity

@Dao
interface WorkoutLocationDao {
    @Insert
    fun insert(location: WorkoutLocationEntity): Long

    @Query("SELECT * FROM workout_locations WHERE workoutId = :workoutId ORDER BY sequenceNumber ASC")
    fun getForWorkout(workoutId: String): List<WorkoutLocationEntity>

    @Query("SELECT COUNT(*) FROM workout_locations WHERE workoutId = :workoutId")
    fun countForWorkout(workoutId: String): Int
}
