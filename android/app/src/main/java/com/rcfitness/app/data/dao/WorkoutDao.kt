package com.rcfitness.app.data.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.rcfitness.app.data.entities.WorkoutEntity

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM workouts ORDER BY startTime DESC, id DESC LIMIT :limit")
    fun getRecent(limit: Int): List<WorkoutEntity>

    @Query("SELECT * FROM workouts WHERE status IN ('in_progress', 'paused') ORDER BY startTime DESC, id DESC")
    fun getActiveWorkouts(): List<WorkoutEntity>

    @Query("SELECT * FROM workouts WHERE id = :id LIMIT 1")
    fun getById(id: String): WorkoutEntity?

    @Upsert
    fun upsert(workout: WorkoutEntity)

    @Query("DELETE FROM workouts WHERE id = :id")
    fun deleteById(id: String): Int

    @Query("SELECT COUNT(*) FROM workouts")
    fun count(): Int
}
