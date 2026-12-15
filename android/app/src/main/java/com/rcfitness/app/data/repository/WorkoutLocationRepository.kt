package com.rcfitness.app.data.repository

import com.rcfitness.app.data.dao.WorkoutLocationDao
import com.rcfitness.app.data.entities.WorkoutLocationEntity

/** Validates point rows before writing them; it does not acquire location. */
class WorkoutLocationRepository(private val locations: WorkoutLocationDao) {
    fun insert(location: WorkoutLocationEntity): Long {
        Companion.validateLocation(location)
        return locations.insert(location)
    }

    /** Allocates and inserts the next sequence through a transactional Room DAO operation. */
    fun insertNext(location: WorkoutLocationEntity): WorkoutLocationEntity {
        require(location.id == 0L) { "A new location point must receive a database id." }
        val unsequencedLocation = location.copy(sequenceNumber = 0)
        Companion.validateLocation(unsequencedLocation)
        return locations.insertWithNextSequence(unsequencedLocation)
    }

    fun getForWorkout(workoutId: String): List<WorkoutLocationEntity> {
        require(workoutId.isNotBlank()) { "Workout id is required." }
        return locations.getForWorkout(workoutId)
    }

    companion object {
        private const val MIN_ALTITUDE_METERS = -1000.0

        internal fun validateLocation(location: WorkoutLocationEntity) {
            require(location.workoutId.isNotBlank()) { "Workout id is required for a location." }
            require(location.sequenceNumber >= 0) { "Location sequence must be non-negative." }
            require(location.latitude.isFinite() && location.latitude in -90.0..90.0) {
                "Latitude must be within -90 and 90 degrees."
            }
            require(location.longitude.isFinite() && location.longitude in -180.0..180.0) {
                "Longitude must be within -180 and 180 degrees."
            }
            require(location.accuracy.isFinite() && location.accuracy >= 0.0) {
                "Location accuracy must be finite and non-negative."
            }
            location.altitude?.let {
                require(it.isFinite() && it >= MIN_ALTITUDE_METERS) {
                    "Altitude is outside the supported range."
                }
            }
            location.speed?.let {
                require(it.isFinite() && it >= 0.0) { "Location speed must be finite and non-negative." }
            }
            require(location.recordedAt >= 0) { "Location timestamp must be non-negative." }
        }
    }
}
