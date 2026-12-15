package com.rcfitness.app.data.repository

import com.rcfitness.app.data.FitnessDatabase
import com.rcfitness.app.data.dao.WorkoutDao
import com.rcfitness.app.data.dao.WorkoutLocationDao
import com.rcfitness.app.data.entities.WorkoutLocationEntity
import com.rcfitness.app.data.model.WorkoutStatus
import java.util.concurrent.Callable

/** Atomically persists a GPS decision and its accepted distance increment. */
class WorkoutExecutionRepository(
    private val database: FitnessDatabase,
    private val workouts: WorkoutDao = database.workoutDao(),
    private val locations: WorkoutLocationDao = database.workoutLocationDao()
) {
    fun recordLocation(
        workoutId: String,
        location: WorkoutLocationEntity,
        distanceDeltaMeters: Double
    ): WorkoutLocationEntity {
        require(workoutId.isNotBlank()) { "Workout id is required." }
        require(location.id == 0L) { "A new GPS sample must receive a database id." }
        require(location.workoutId == workoutId) { "The GPS sample must belong to the active workout." }
        require(location.sequenceNumber == 0) { "The Room repository assigns the GPS sequence." }
        require(distanceDeltaMeters.isFinite() && distanceDeltaMeters >= 0.0) {
            "Distance increment must be finite and non-negative."
        }
        require(location.distanceEligible || distanceDeltaMeters == 0.0) {
            "A rejected location cannot add distance."
        }
        require(location.distanceEligible == (location.rejectionReason == null)) {
            "Eligible locations must not have a rejection reason, and rejected locations must have one."
        }
        WorkoutLocationRepository.validateLocation(location)

        return database.runInTransaction(Callable {
            val workout = workouts.getById(workoutId)
                ?: error("The workout for this GPS sample no longer exists.")
            check(workout.status == WorkoutStatus.IN_PROGRESS) {
                "GPS samples can only be recorded for an in-progress workout."
            }

            val previousSequence = locations.getLastSequenceNumber(workoutId)
            check(previousSequence < Int.MAX_VALUE) { "Workout location sequence is exhausted." }
            val sequencedLocation = location.copy(sequenceNumber = previousSequence + 1)
            val insertedId = locations.insert(sequencedLocation)

            val distanceMeters = workout.distanceMeters + distanceDeltaMeters
            require(distanceMeters.isFinite()) { "Accumulated workout distance is not finite." }
            val sampleTimestamp = location.recordedAt
            val updatedWorkout = workout.copy(
                distanceMeters = distanceMeters,
                lastHeartbeatAt = maxOf(workout.lastHeartbeatAt ?: workout.startTime, sampleTimestamp),
                updatedAt = maxOf(workout.updatedAt, sampleTimestamp)
            )
            WorkoutRepository.validateWorkout(updatedWorkout)
            workouts.upsert(updatedWorkout)

            sequencedLocation.copy(id = insertedId)
        })
    }
}
