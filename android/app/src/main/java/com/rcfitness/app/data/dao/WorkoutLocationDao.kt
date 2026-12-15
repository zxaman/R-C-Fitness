package com.rcfitness.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.rcfitness.app.data.entities.WorkoutLocationEntity

@Dao
interface WorkoutLocationDao {
    @Insert
    fun insert(location: WorkoutLocationEntity): Long

    @Query("SELECT * FROM workout_locations WHERE workoutId = :workoutId ORDER BY sequenceNumber ASC")
    fun getForWorkout(workoutId: String): List<WorkoutLocationEntity>

    @Query("SELECT COUNT(*) FROM workout_locations WHERE workoutId = :workoutId")
    fun countForWorkout(workoutId: String): Int

    /** Helper query; sequence allocation should use the transactional insertWithNextSequence method. */
    @Query("SELECT COALESCE(MAX(sequenceNumber), -1) FROM workout_locations WHERE workoutId = :workoutId")
    fun getLastSequenceNumber(workoutId: String): Int

    /** Allocates and inserts the next point sequence under one SQLite transaction. */
    @Transaction
    fun insertWithNextSequence(location: WorkoutLocationEntity): WorkoutLocationEntity {
        val lastSequence = getLastSequenceNumber(location.workoutId)
        check(lastSequence < Int.MAX_VALUE) { "Workout location sequence is exhausted." }
        val sequencedLocation = location.copy(sequenceNumber = lastSequence + 1)
        val insertedId = insert(sequencedLocation)
        return sequencedLocation.copy(id = insertedId)
    }
}
