package com.rcfitness.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.rcfitness.app.data.entities.WorkoutSegmentEntity

@Dao
interface WorkoutSegmentDao {
    @Insert
    fun insert(segment: WorkoutSegmentEntity): Long

    @Query("SELECT * FROM workout_segments WHERE workoutId = :workoutId ORDER BY startedAt ASC, id ASC")
    fun getForWorkout(workoutId: String): List<WorkoutSegmentEntity>

    @Query(
        """SELECT * FROM workout_segments
            WHERE workoutId = :workoutId
              AND endedAt IS NULL
              AND endElapsedRealtimeMs IS NULL
            ORDER BY startedAt ASC, id ASC"""
    )
    fun getOpenForWorkout(workoutId: String): List<WorkoutSegmentEntity>

    @Query(
        """UPDATE workout_segments
            SET endedAt = :endedAt,
                endElapsedRealtimeMs = :endElapsedRealtimeMs
            WHERE id = :segmentId
              AND workoutId = :workoutId
              AND endedAt IS NULL
              AND endElapsedRealtimeMs IS NULL"""
    )
    fun closeOpenSegmentIfUnchanged(
        workoutId: String,
        segmentId: Long,
        endedAt: Long,
        endElapsedRealtimeMs: Long
    ): Int

    /** Reads and closes exactly one open segment as a single transaction. */
    @Transaction
    fun closeExactlyOneOpenSegment(
        workoutId: String,
        endedAt: Long,
        endElapsedRealtimeMs: Long
    ): WorkoutSegmentEntity {
        require(workoutId.isNotBlank()) { "Workout id is required." }
        require(endedAt >= 0) { "Segment end time must be non-negative." }
        require(endElapsedRealtimeMs >= 0) { "Elapsed segment end must be non-negative." }
        val openSegments = getOpenForWorkout(workoutId)
        check(openSegments.size == 1) {
            "Expected one open segment for workout $workoutId; found ${openSegments.size}."
        }

        val openSegment = openSegments.single()
        val effectiveEndedAt = maxOf(endedAt, openSegment.startedAt)
        require(endElapsedRealtimeMs >= openSegment.startElapsedRealtimeMs) {
            "Elapsed segment end cannot precede its start."
        }
        val closedSegment = openSegment.copy(
            endedAt = effectiveEndedAt,
            endElapsedRealtimeMs = endElapsedRealtimeMs
        )
        check(
            closeOpenSegmentIfUnchanged(
                workoutId = workoutId,
                segmentId = openSegment.id,
                endedAt = effectiveEndedAt,
                endElapsedRealtimeMs = endElapsedRealtimeMs
            ) == 1
        ) { "The open segment changed before it could be closed." }

        return closedSegment
    }

    @Query("SELECT COUNT(*) FROM workout_segments WHERE workoutId = :workoutId")
    fun countForWorkout(workoutId: String): Int
}
