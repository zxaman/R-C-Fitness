package com.rcfitness.app.data.repository

import com.rcfitness.app.data.FitnessDatabase
import com.rcfitness.app.data.dao.WorkoutDao
import com.rcfitness.app.data.dao.WorkoutSegmentDao
import com.rcfitness.app.data.entities.WorkoutEntity
import com.rcfitness.app.data.entities.WorkoutSegmentEntity
import com.rcfitness.app.data.model.WorkoutStatus
import java.util.concurrent.Callable

/** Application-facing workout queries and atomic parent/segment writes. */
class WorkoutRepository(
    private val database: FitnessDatabase,
    private val workouts: WorkoutDao = database.workoutDao(),
    private val segments: WorkoutSegmentDao = database.workoutSegmentDao()
) {
    private val segmentRepository = WorkoutSegmentRepository(segments)

    fun getRecent(limit: Int = 3): List<WorkoutEntity> {
        require(limit in 1..MAX_RECENT_LIMIT) { "Workout limit must be between 1 and $MAX_RECENT_LIMIT." }
        return workouts.getRecent(limit)
    }

    fun getById(id: String): WorkoutEntity? {
        require(id.isNotBlank()) { "Workout id is required." }
        return workouts.getById(id)
    }

    fun getActiveWorkouts(): List<WorkoutEntity> = workouts.getActiveWorkouts()

    fun getActiveWorkout(): WorkoutEntity? {
        val activeWorkouts = workouts.getActiveWorkouts()
        check(activeWorkouts.size <= 1) {
            "Room contains more than one active workout; refusing an ambiguous session state."
        }
        return activeWorkouts.singleOrNull()
    }

    fun save(workout: WorkoutEntity) {
        validateWorkout(workout)
        database.runInTransaction(Callable {
            requireNoOtherActiveWorkout(workout.id, workout.status)
            workouts.upsert(workout)
            Unit
        })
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
            requireNoOtherActiveWorkout(workout.id, workout.status)
            workouts.upsert(workout)
            segments.insert(segment)
            Unit
        })
    }

    /** Starts a fresh active workout and its first segment atomically. */
    fun startWorkout(workout: WorkoutEntity, firstSegment: WorkoutSegmentEntity): WorkoutEntity {
        validateWorkout(workout)
        validateSegment(firstSegment)
        require(workout.status == WorkoutStatus.IN_PROGRESS) {
            "A new workout must start in the in-progress state."
        }
        require(workout.endTime == null) { "A new workout cannot have an end time." }
        require(
            workout.durationSeconds == 0L &&
                workout.movingDurationSeconds == 0L &&
                workout.distanceMeters == 0.0 &&
                workout.averageSpeed == 0.0 &&
                workout.maximumSpeed == 0.0 &&
                workout.averagePaceSecondsPerKm == null &&
                workout.calories == null
        ) { "A new workout must start without accumulated metrics." }
        require(firstSegment.id == 0L) { "The first segment must receive a new database id." }
        require(firstSegment.workoutId == workout.id) { "The first segment must belong to its workout." }
        require(firstSegment.startedAt == workout.startTime) {
            "The first segment must start at the workout start time."
        }
        require(firstSegment.endedAt == null) { "The first segment must be open when a workout starts." }

        return database.runInTransaction(Callable {
            check(workouts.getActiveWorkouts().isEmpty()) { "Another workout is already active." }
            check(workouts.getById(workout.id) == null) { "Workout ids cannot be reused." }
            workouts.upsert(workout)
            segments.insert(firstSegment)
            workout
        })
    }

    /** Pauses the active workout, closes its open segment, and saves elapsed duration atomically. */
    fun pauseWorkout(workoutId: String, pausedAt: Long, endElapsedRealtimeMs: Long): WorkoutEntity {
        require(workoutId.isNotBlank()) { "Workout id is required." }
        require(pausedAt >= 0) { "Pause time must be non-negative." }
        require(endElapsedRealtimeMs >= 0) { "Elapsed pause time must be non-negative." }

        return database.runInTransaction(Callable {
            val current = requireActiveWorkout(workoutId)
            check(current.status == WorkoutStatus.IN_PROGRESS) { "Only an in-progress workout can be paused." }
            val requestedPausedAt = maxOf(
                pausedAt,
                current.lastHeartbeatAt ?: current.startTime,
                current.updatedAt
            )
            val closedSegment = segmentRepository.closeOpenForWorkout(
                workoutId,
                requestedPausedAt,
                endElapsedRealtimeMs
            )
            val effectivePausedAt = closedSegment.endedAt!!

            val paused = current.copy(
                durationSeconds = closedSegmentDurationSeconds(workoutId),
                status = WorkoutStatus.PAUSED,
                lastHeartbeatAt = effectivePausedAt,
                updatedAt = effectivePausedAt
            )
            validateWorkout(paused)
            workouts.upsert(paused)
            paused
        })
    }

    /** Resumes a paused workout by inserting a new open segment and changing its state atomically. */
    fun resumeWorkout(workoutId: String, nextSegment: WorkoutSegmentEntity): WorkoutEntity {
        require(workoutId.isNotBlank()) { "Workout id is required." }
        validateSegment(nextSegment)
        require(nextSegment.id == 0L) { "A resumed segment must receive a new database id." }
        require(nextSegment.workoutId == workoutId) { "The resumed segment must belong to its workout." }
        require(nextSegment.endedAt == null) { "A resumed segment must be open." }

        return database.runInTransaction(Callable {
            val current = requireActiveWorkout(workoutId)
            check(current.status == WorkoutStatus.PAUSED) { "Only a paused workout can be resumed." }
            check(segmentRepository.getOpenForWorkout(workoutId).isEmpty()) {
                "A paused workout cannot already have an open segment."
            }
            val priorSegment = segments.getForWorkout(workoutId).lastOrNull()
                ?: error("A paused workout must have a closed timing segment.")
            val priorEndElapsedRealtimeMs = priorSegment.endElapsedRealtimeMs
                ?: error("A paused workout cannot have an open timing segment.")
            val effectiveStartedAt = maxOf(
                nextSegment.startedAt,
                priorSegment.endedAt ?: error("A paused workout must have a closed timing segment."),
                current.updatedAt
            )
            val resumedSegment = nextSegment.copy(startedAt = effectiveStartedAt)
            require(resumedSegment.startElapsedRealtimeMs >= priorEndElapsedRealtimeMs) {
                "A resumed segment cannot precede the previous segment's elapsed end."
            }
            if (priorSegment.bootCount != null && resumedSegment.bootCount != null) {
                require(priorSegment.bootCount == resumedSegment.bootCount) {
                    "A workout cannot resume across a device reboot in this lifecycle API."
                }
            }

            segments.insert(resumedSegment)
            val resumed = current.copy(
                status = WorkoutStatus.IN_PROGRESS,
                lastHeartbeatAt = effectiveStartedAt,
                updatedAt = effectiveStartedAt
            )
            validateWorkout(resumed)
            workouts.upsert(resumed)
            resumed
        })
    }

    /** Finishes an active workout, closing its open segment when it is currently running. */
    fun finishWorkout(
        workoutId: String,
        finishedAt: Long,
        endElapsedRealtimeMs: Long? = null
    ): WorkoutEntity {
        require(workoutId.isNotBlank()) { "Workout id is required." }
        require(finishedAt >= 0) { "Finish time must be non-negative." }
        require(endElapsedRealtimeMs == null || endElapsedRealtimeMs >= 0) {
            "Elapsed finish time must be non-negative."
        }

        return database.runInTransaction(Callable {
            val current = requireActiveWorkout(workoutId)
            when (current.status) {
                WorkoutStatus.IN_PROGRESS -> {
                    val finishElapsedTime = requireNotNull(endElapsedRealtimeMs) {
                        "Finishing a running workout requires its elapsed-realtime end."
                    }
                    val requestedFinishedAt = maxOf(
                        finishedAt,
                        current.startTime,
                        current.lastHeartbeatAt ?: current.startTime,
                        current.updatedAt
                    )
                    segmentRepository.closeOpenForWorkout(
                        workoutId,
                        requestedFinishedAt,
                        finishElapsedTime
                    )
                }
                WorkoutStatus.PAUSED -> check(segmentRepository.getOpenForWorkout(workoutId).isEmpty()) {
                    "A paused workout cannot have an open segment."
                }
                else -> error("Workout is not active.")
            }

            val durationSeconds = closedSegmentDurationSeconds(workoutId)
            val latestSegmentEnd = segments.getForWorkout(workoutId).maxOfOrNull {
                it.endedAt ?: error("An active segment must be closed before finishing.")
            } ?: current.startTime
            val effectiveFinishedAt = maxOf(
                finishedAt,
                current.startTime,
                current.updatedAt,
                latestSegmentEnd
            )
            val completed = current.copy(
                endTime = effectiveFinishedAt,
                durationSeconds = durationSeconds,
                status = WorkoutStatus.COMPLETED,
                lastHeartbeatAt = maxOf(current.lastHeartbeatAt ?: current.startTime, effectiveFinishedAt),
                updatedAt = maxOf(current.updatedAt, effectiveFinishedAt)
            )
            validateWorkout(completed)
            workouts.upsert(completed)
            completed
        })
    }

    fun delete(id: String): Boolean {
        require(id.isNotBlank()) { "Workout id is required." }
        // The Room foreign keys cascade location and segment deletion in this
        // single SQLite statement/transaction.
        return workouts.deleteById(id) > 0
    }

    private fun requireNoOtherActiveWorkout(workoutId: String, status: WorkoutStatus) {
        if (!status.isActive()) return
        val conflictingWorkout = workouts.getActiveWorkouts().firstOrNull { it.id != workoutId }
        require(conflictingWorkout == null) { "Another workout is already active." }
    }

    private fun requireActiveWorkout(workoutId: String): WorkoutEntity {
        val activeWorkouts = workouts.getActiveWorkouts()
        check(activeWorkouts.size <= 1) {
            "Room contains more than one active workout; refusing an ambiguous session state."
        }
        val activeWorkout = activeWorkouts.singleOrNull()
            ?: error("No active workout exists.")
        check(activeWorkout.id == workoutId) { "A different workout is active." }
        return activeWorkout
    }

    private fun closedSegmentDurationSeconds(workoutId: String): Long {
        val workoutSegments = segments.getForWorkout(workoutId)
        check(workoutSegments.isNotEmpty()) { "An active workout must have at least one segment." }

        val elapsedDurationMs = workoutSegments.fold(0L) { total, segment ->
            val segmentEnd = segment.endElapsedRealtimeMs
                ?: error("An active segment must be closed before calculating saved duration.")
            val segmentDuration = segmentEnd - segment.startElapsedRealtimeMs
            check(segmentDuration >= 0) { "Segment elapsed duration cannot be negative." }
            Math.addExact(total, segmentDuration)
        }
        return elapsedDurationMs / MILLISECONDS_PER_SECOND
    }

    private fun WorkoutStatus.isActive(): Boolean =
        this == WorkoutStatus.IN_PROGRESS || this == WorkoutStatus.PAUSED

    companion object {
        const val MAX_RECENT_LIMIT = 100
        private const val MILLISECONDS_PER_SECOND = 1_000L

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
