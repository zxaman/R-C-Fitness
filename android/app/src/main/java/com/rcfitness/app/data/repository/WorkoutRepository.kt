package com.rcfitness.app.data.repository

import com.rcfitness.app.data.FitnessDatabase
import com.rcfitness.app.data.dao.WorkoutDao
import com.rcfitness.app.data.dao.WorkoutLocationDao
import com.rcfitness.app.data.dao.WorkoutSegmentDao
import com.rcfitness.app.data.entities.WorkoutEntity
import com.rcfitness.app.data.entities.WorkoutSegmentEntity
import java.util.concurrent.Callable

/** Application-facing workout queries and atomic parent/segment writes. */
class WorkoutRepository(
    private val database: FitnessDatabase,
    private val workouts: WorkoutDao = database.workoutDao(),
    private val segments: WorkoutSegmentDao = database.workoutSegmentDao()
) {
    fun getRecent(limit: Int = 3): List<WorkoutEntity> {
        require(limit in 1..MAX_RECENT_LIMIT) { "Workout limit must be between 1 and $MAX_RECENT_LIMIT." }
        return workouts.getRecent(limit)
    }

    fun getById(id: String): WorkoutEntity? {
        require(id.isNotBlank()) { "Workout id is required." }
        return workouts.getById(id)
    }

    fun save(workout: WorkoutEntity) {
        validateWorkout(workout)
        workouts.upsert(workout)
    }

    /**
     * Writes the parent and its first timing segment as one transaction. A
     * failed segment insert rolls the workout insert back with it.
     */
    fun insertWithFirstSegment(workout: WorkoutEntity, segment: WorkoutSegmentEntity) {
        validateWorkout(workout)
        validateSegment(segment)
        require(segment.workoutId == workout.id) { "The first segment must belong to its workout." }

        database.runInTransaction(Callable {
            workouts.upsert(workout)
            segments.insert(segment)
            Unit
        })
    }

    fun delete(id: String): Boolean {
        require(id.isNotBlank()) { "Workout id is required." }
        // The Room foreign keys cascade location and segment deletion in this
        // single SQLite statement/transaction.
        return workouts.deleteById(id) > 0
    }

    companion object {
        const val MAX_RECENT_LIMIT = 100

        internal fun validateWorkout(workout: WorkoutEntity) {
            require(workout.id.isNotBlank()) { "Workout id is required." }
            require(workout.startTime >= 0) { "Workout start time must be non-negative." }
            require(workout.endTime == null || workout.endTime >= workout.startTime) {
                "Workout end time cannot precede its start time."
            }
            require(workout.durationSeconds >= 0) { "Workout duration must be non-negative." }
            require(workout.movingDurationSeconds in 0..workout.durationSeconds) {
                "Moving duration must be within the workout duration."
            }
            requireFiniteNonNegative(workout.distanceMeters, "Distance")
            requireFiniteNonNegative(workout.averageSpeed, "Average speed")
            requireFiniteNonNegative(workout.maximumSpeed, "Maximum speed")
            workout.averagePaceSecondsPerKm?.let { requireFiniteNonNegative(it, "Average pace") }
            workout.calories?.let { requireFiniteNonNegative(it, "Calories") }
            workout.bodyMassKgSnapshot?.let { requireBodyMass(it) }
            require(workout.timeZoneId.isNotBlank()) { "Workout time zone is required." }
            require(workout.lastHeartbeatAt == null || workout.lastHeartbeatAt >= 0) {
                "Workout heartbeat must be non-negative."
            }
            require(workout.bootCount == null || workout.bootCount >= 0) {
                "Boot count must be non-negative."
            }
        }

        internal fun validateSegment(segment: WorkoutSegmentEntity) {
            require(segment.workoutId.isNotBlank()) { "Workout id is required for a segment." }
            require(segment.startedAt >= 0) { "Segment start time must be non-negative." }
            require(segment.endedAt == null || segment.endedAt >= segment.startedAt) {
                "Segment end time cannot precede its start time."
            }
            require(segment.startElapsedRealtimeMs >= 0) { "Elapsed start must be non-negative." }
            require(
                segment.endElapsedRealtimeMs == null ||
                    segment.endElapsedRealtimeMs >= segment.startElapsedRealtimeMs
            ) { "Elapsed end cannot precede elapsed start." }
            require((segment.endedAt == null) == (segment.endElapsedRealtimeMs == null)) {
                "Segment wall-clock and elapsed end values must both be set or both be null."
            }
            require(segment.bootCount == null || segment.bootCount >= 0) {
                "Boot count must be non-negative."
            }
        }

        internal fun requireFiniteNonNegative(value: Double, label: String) {
            require(value.isFinite() && value >= 0.0) { "$label must be finite and non-negative." }
        }

        internal fun requireBodyMass(value: Double) {
            require(value.isFinite() && value in 0.0..MAX_BODY_MASS_KG && value > 0.0) {
                "Body mass must be greater than 0 and no more than $MAX_BODY_MASS_KG kg."
            }
        }

        const val MAX_BODY_MASS_KG = 500.0
    }
}
