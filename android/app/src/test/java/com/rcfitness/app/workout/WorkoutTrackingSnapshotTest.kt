package com.rcfitness.app.workout

import com.rcfitness.app.data.entities.WorkoutEntity
import com.rcfitness.app.data.entities.WorkoutLocationEntity
import com.rcfitness.app.data.entities.WorkoutSegmentEntity
import com.rcfitness.app.data.model.ActivityType
import com.rcfitness.app.data.model.WorkoutStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutTrackingSnapshotTest {
    @Test
    fun activeElapsedTimeUsesMonotonicSegmentTimeAndRoomDistanceForAverages() {
        val snapshot = WorkoutTrackingSnapshotFactory.create(
            workout = workout(status = WorkoutStatus.IN_PROGRESS, distanceMeters = 100.0),
            segments = listOf(segment(startElapsedMs = 10_000L)),
            latestLocation = null,
            latestEligibleLocation = null,
            permission = permission(),
            nowElapsedRealtimeMs = 60_000L,
            nowWallClockMs = NOW + 3_600_000L
        )

        assertEquals(50_000L, snapshot.elapsedDurationMs)
        assertEquals(2.0, snapshot.averageSpeedMetersPerSecond!!, 0.0001)
        assertEquals(500.0, snapshot.averagePaceSecondsPerKm!!, 0.0001)
        assertNull(snapshot.currentSpeedMetersPerSecond)
        assertEquals(NativeGpsStatus.SEARCHING, snapshot.gpsStatus)
    }

    @Test
    fun zeroActiveDurationDoesNotProduceAverageSpeedOrPace() {
        val snapshot = WorkoutTrackingSnapshotFactory.create(
            workout = workout(status = WorkoutStatus.IN_PROGRESS, distanceMeters = 100.0),
            segments = listOf(segment(startElapsedMs = 50_000L)),
            latestLocation = null,
            latestEligibleLocation = null,
            permission = permission(),
            nowElapsedRealtimeMs = 50_000L,
            nowWallClockMs = NOW
        )

        assertEquals(0L, snapshot.elapsedDurationMs)
        assertNull(snapshot.averageSpeedMetersPerSecond)
        assertNull(snapshot.averagePaceSecondsPerKm)
    }

    @Test
    fun pausedTimeIsExcludedBySummingOnlyClosedMonotonicSegments() {
        val snapshot = WorkoutTrackingSnapshotFactory.create(
            workout = workout(status = WorkoutStatus.PAUSED, distanceMeters = 34.0),
            segments = listOf(
                segment(startElapsedMs = 2_000L, endElapsedMs = 12_000L),
                segment(startElapsedMs = 80_000L, endElapsedMs = 87_000L)
            ),
            latestLocation = null,
            latestEligibleLocation = null,
            permission = permission(),
            nowElapsedRealtimeMs = 1_000_000L,
            nowWallClockMs = NOW + 10_000_000L
        )

        assertEquals(17_000L, snapshot.elapsedDurationMs)
        assertEquals(2.0, snapshot.averageSpeedMetersPerSecond!!, 0.0001)
        assertEquals(500.0, snapshot.averagePaceSecondsPerKm!!, 0.0001)
    }

    @Test
    fun currentSpeedAndAccuracyComeOnlyFromPersistedNativeFixes() {
        val eligible = location(recordedAt = NOW - 500L, accuracy = 6.0, speed = 3.5, eligible = true)
        val snapshot = WorkoutTrackingSnapshotFactory.create(
            workout = workout(status = WorkoutStatus.IN_PROGRESS, distanceMeters = 20.0),
            segments = listOf(segment(startElapsedMs = 10_000L)),
            latestLocation = eligible,
            latestEligibleLocation = eligible,
            permission = permission(),
            nowElapsedRealtimeMs = 20_000L,
            nowWallClockMs = NOW
        )

        assertEquals(3.5, snapshot.currentSpeedMetersPerSecond!!, 0.0)
        assertEquals(6.0, snapshot.accuracyMeters!!, 0.0)
        assertEquals(NOW - 500L, snapshot.lastLocationAt)
        assertEquals(NativeGpsStatus.FIX, snapshot.gpsStatus)
    }

    @Test
    fun gpsStatusDistinguishesPermissionServiceSearchAccuracyAndLostFix() {
        val activeWorkout = workout(status = WorkoutStatus.IN_PROGRESS)
        val openSegment = listOf(segment(startElapsedMs = 10_000L))

        assertEquals(
            NativeGpsStatus.PERMISSION_DENIED,
            snapshot(activeWorkout, openSegment, permission = permission(access = LocationAccessLevel.DENIED)).gpsStatus
        )
        assertEquals(
            NativeGpsStatus.APPROXIMATE_ONLY,
            snapshot(activeWorkout, openSegment, permission = permission(access = LocationAccessLevel.APPROXIMATE_ONLY)).gpsStatus
        )
        assertEquals(
            NativeGpsStatus.SERVICES_DISABLED,
            snapshot(activeWorkout, openSegment, permission = permission(servicesEnabled = false)).gpsStatus
        )
        assertEquals(
            NativeGpsStatus.POOR_ACCURACY,
            snapshot(
                activeWorkout,
                openSegment,
                latest = location(recordedAt = NOW, accuracy = MAXIMUM_GPS_ACCURACY_METERS + 1.0)
            ).gpsStatus
        )
        assertEquals(
            NativeGpsStatus.LOST,
            snapshot(
                activeWorkout,
                openSegment,
                latest = location(recordedAt = NOW - WorkoutTrackingSnapshotFactory.GPS_LOST_TIMEOUT_MILLIS)
            ).gpsStatus
        )
    }

    private fun snapshot(
        workout: WorkoutEntity,
        segments: List<WorkoutSegmentEntity>,
        permission: WorkoutPermissionSnapshot = permission(),
        latest: WorkoutLocationEntity? = null
    ) = WorkoutTrackingSnapshotFactory.create(
        workout = workout,
        segments = segments,
        latestLocation = latest,
        latestEligibleLocation = latest?.takeIf { it.distanceEligible },
        permission = permission,
        nowElapsedRealtimeMs = 50_000L,
        nowWallClockMs = NOW
    )

    private fun permission(
        access: LocationAccessLevel = LocationAccessLevel.PRECISE,
        servicesEnabled: Boolean = true
    ) = WorkoutPermissionSnapshot(
        locationAccess = access,
        locationServicesEnabled = servicesEnabled,
        notificationsGranted = true
    )

    private fun workout(
        status: WorkoutStatus,
        distanceMeters: Double = 0.0
    ) = WorkoutEntity(
        id = "native-workout",
        activityType = ActivityType.RUNNING,
        startTime = NOW,
        endTime = null,
        durationSeconds = 0L,
        movingDurationSeconds = 0L,
        distanceMeters = distanceMeters,
        averageSpeed = 0.0,
        maximumSpeed = 0.0,
        averagePaceSecondsPerKm = null,
        calories = null,
        status = status,
        timeZoneId = "UTC",
        lastHeartbeatAt = NOW,
        bootCount = 1,
        bodyMassKgSnapshot = null,
        createdAt = NOW,
        updatedAt = NOW
    )

    private fun segment(
        startElapsedMs: Long,
        endElapsedMs: Long? = null
    ) = WorkoutSegmentEntity(
        id = 0L,
        workoutId = "native-workout",
        startedAt = NOW,
        endedAt = endElapsedMs?.let { NOW + (it - startElapsedMs) },
        startElapsedRealtimeMs = startElapsedMs,
        endElapsedRealtimeMs = endElapsedMs,
        bootCount = 1
    )

    private fun location(
        recordedAt: Long,
        accuracy: Double = 6.0,
        speed: Double? = null,
        eligible: Boolean = false
    ) = WorkoutLocationEntity(
        id = 0L,
        workoutId = "native-workout",
        sequenceNumber = 1,
        latitude = 0.0,
        longitude = 0.0,
        altitude = null,
        accuracy = accuracy,
        speed = speed,
        recordedAt = recordedAt,
        distanceEligible = eligible,
        rejectionReason = if (eligible) null else "inaccurate"
    )

    private companion object {
        const val NOW = 1_800_000_000_000L
    }
}
