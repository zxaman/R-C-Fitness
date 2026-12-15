package com.rcfitness.app.workout

import com.rcfitness.app.data.entities.WorkoutEntity
import com.rcfitness.app.data.entities.WorkoutLocationEntity
import com.rcfitness.app.data.entities.WorkoutSegmentEntity
import com.rcfitness.app.data.model.WorkoutStatus

internal enum class NativeGpsStatus(val wireValue: String) {
    PERMISSION_DENIED("permissionDenied"),
    APPROXIMATE_ONLY("approximateOnly"),
    SERVICES_DISABLED("servicesDisabled"),
    SEARCHING("searching"),
    FIX("fix"),
    POOR_ACCURACY("poorAccuracy"),
    LOST("lost")
}

/** Metrics are projected from Room rows; elapsed time uses Android's monotonic elapsedRealtime clock. */
internal data class WorkoutTrackingSnapshot(
    val id: String,
    val activityType: String,
    val status: String,
    val startTime: Long,
    val elapsedDurationMs: Long,
    val distanceMeters: Double,
    val currentSpeedMetersPerSecond: Double?,
    val averageSpeedMetersPerSecond: Double?,
    val averagePaceSecondsPerKm: Double?,
    val accuracyMeters: Double?,
    val lastLocationAt: Long?,
    val gpsStatus: NativeGpsStatus
)

/** Pure projection kept separate so monotonic timing and GPS-state rules can be JVM tested. */
internal object WorkoutTrackingSnapshotFactory {
    const val GPS_LOST_TIMEOUT_MILLIS = 15_000L

    fun create(
        workout: WorkoutEntity,
        segments: List<WorkoutSegmentEntity>,
        latestLocation: WorkoutLocationEntity?,
        latestEligibleLocation: WorkoutLocationEntity?,
        permission: WorkoutPermissionSnapshot,
        nowElapsedRealtimeMs: Long,
        nowWallClockMs: Long
    ): WorkoutTrackingSnapshot {
        require(workout.status == WorkoutStatus.IN_PROGRESS || workout.status == WorkoutStatus.PAUSED) {
            "Only an active Room workout can be projected as a tracking snapshot."
        }
        require(nowElapsedRealtimeMs >= 0L) { "Elapsed realtime must be non-negative." }
        require(nowWallClockMs >= 0L) { "Wall-clock time must be non-negative." }
        require(segments.isNotEmpty()) { "An active workout must have at least one timing segment." }

        val openSegments = segments.filter { it.endElapsedRealtimeMs == null || it.endedAt == null }
        val expectedOpenSegments = if (workout.status == WorkoutStatus.IN_PROGRESS) 1 else 0
        check(openSegments.size == expectedOpenSegments) {
            "An in-progress workout must have one open segment and a paused workout none."
        }

        val elapsedDurationMs = segments.fold(0L) { total, segment ->
            require(segment.workoutId == workout.id) { "Every timing segment must belong to the active workout." }
            check((segment.endedAt == null) == (segment.endElapsedRealtimeMs == null)) {
                "Segment wall-clock and elapsed end values must both be set or both be null."
            }
            val endElapsedRealtimeMs = segment.endElapsedRealtimeMs ?: nowElapsedRealtimeMs
            val duration = endElapsedRealtimeMs - segment.startElapsedRealtimeMs
            check(duration >= 0L) { "A segment cannot end before its monotonic start." }
            Math.addExact(total, duration)
        }

        latestLocation?.let { require(it.workoutId == workout.id) { "Latest GPS fix belongs to a different workout." } }
        latestEligibleLocation?.let {
            require(it.workoutId == workout.id && it.distanceEligible) {
                "Current speed must come from a distance-eligible GPS fix for this workout."
            }
        }
        require(workout.distanceMeters.isFinite() && workout.distanceMeters >= 0.0) {
            "Persisted workout distance must be finite and non-negative."
        }

        val averageSpeed = if (elapsedDurationMs > 0L && workout.distanceMeters > 0.0) {
            (workout.distanceMeters / (elapsedDurationMs / MILLIS_PER_SECOND))
                .takeIf { it.isFinite() && it >= 0.0 }
        } else {
            null
        }
        val averagePace = if (elapsedDurationMs > 0L && workout.distanceMeters > 0.0) {
            (elapsedDurationMs / workout.distanceMeters).takeIf { it.isFinite() && it >= 0.0 }
        } else {
            null
        }
        val currentSpeed = latestEligibleLocation
            ?.takeIf { ageMillis(it.recordedAt, nowWallClockMs) < GPS_LOST_TIMEOUT_MILLIS }
            ?.speed
            ?.takeIf { it.isFinite() && it >= 0.0 }

        return WorkoutTrackingSnapshot(
            id = workout.id,
            activityType = workout.activityType.wireValue,
            status = workout.status.wireValue,
            startTime = workout.startTime,
            elapsedDurationMs = elapsedDurationMs,
            distanceMeters = workout.distanceMeters,
            currentSpeedMetersPerSecond = currentSpeed,
            averageSpeedMetersPerSecond = averageSpeed,
            averagePaceSecondsPerKm = averagePace,
            accuracyMeters = latestLocation?.accuracy,
            lastLocationAt = latestLocation?.recordedAt,
            gpsStatus = gpsStatus(permission, latestLocation, nowWallClockMs)
        )
    }

    private fun gpsStatus(
        permission: WorkoutPermissionSnapshot,
        latestLocation: WorkoutLocationEntity?,
        nowWallClockMs: Long
    ): NativeGpsStatus = when {
        permission.locationAccess == LocationAccessLevel.DENIED -> NativeGpsStatus.PERMISSION_DENIED
        permission.locationAccess == LocationAccessLevel.APPROXIMATE_ONLY -> NativeGpsStatus.APPROXIMATE_ONLY
        !permission.locationServicesEnabled -> NativeGpsStatus.SERVICES_DISABLED
        latestLocation == null -> NativeGpsStatus.SEARCHING
        ageMillis(latestLocation.recordedAt, nowWallClockMs) >= GPS_LOST_TIMEOUT_MILLIS -> NativeGpsStatus.LOST
        !latestLocation.accuracy.isFinite() || latestLocation.accuracy < 0.0 ||
            latestLocation.accuracy > MAXIMUM_GPS_ACCURACY_METERS -> NativeGpsStatus.POOR_ACCURACY
        else -> NativeGpsStatus.FIX
    }

    private fun ageMillis(recordedAt: Long, nowWallClockMs: Long): Long =
        if (recordedAt >= nowWallClockMs) 0L else nowWallClockMs - recordedAt

    private const val MILLIS_PER_SECOND = 1_000.0
}
