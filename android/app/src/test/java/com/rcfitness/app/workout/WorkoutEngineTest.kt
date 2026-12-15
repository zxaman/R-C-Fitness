package com.rcfitness.app.workout

import com.rcfitness.app.data.model.ActivityType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutEngineTest {
    @Test
    fun acceptsAccurateOrderedPointsAndAddsOnlyHaversineDistance() {
        val engine = WorkoutEngine(ActivityType.RUNNING)
        val first = sample(longitude = 0.0, recordedAt = BASE_TIME, elapsedRealtime = 1_000L)
        val second = sample(longitude = 0.0009, recordedAt = BASE_TIME + 10_000L, elapsedRealtime = 11_000L)

        val firstDecision = engine.process(first, currentTimeMillis = BASE_TIME)
        val secondDecision = engine.process(second, currentTimeMillis = BASE_TIME + 10_000L)

        assertTrue(firstDecision.accepted)
        assertTrue(firstDecision.distanceEligible)
        assertEquals(0.0, firstDecision.distanceDeltaMeters, 0.0)
        assertTrue(secondDecision.accepted)
        assertEquals(
            WorkoutEngine.haversineDistanceMeters(0.0, 0.0, 0.0, 0.0009),
            secondDecision.distanceDeltaMeters,
            0.0001
        )
        assertEquals(secondDecision.distanceDeltaMeters, engine.distanceMeters, 0.0001)
    }

    @Test
    fun rejectsPoorAccuracyAndKeepsPreviousEligiblePointAsDistanceBaseline() {
        val engine = WorkoutEngine(ActivityType.RUNNING)
        engine.process(sample(0.0, BASE_TIME, 1_000L), currentTimeMillis = BASE_TIME)

        val inaccurate = engine.process(
            sample(0.0005, BASE_TIME + 5_000L, 6_000L, accuracy = 80.0),
            currentTimeMillis = BASE_TIME + 5_000L
        )
        val nextEligible = engine.process(
            sample(0.0009, BASE_TIME + 10_000L, 11_000L),
            currentTimeMillis = BASE_TIME + 10_000L
        )

        assertRejected(inaccurate, LocationRejectionReason.INACCURATE, persistable = true)
        assertTrue(nextEligible.accepted)
        assertEquals(
            WorkoutEngine.haversineDistanceMeters(0.0, 0.0, 0.0, 0.0009),
            nextEligible.distanceDeltaMeters,
            0.0001
        )
    }

    @Test
    fun rejectsInvalidCoordinatesAccuracyAndElapsedTimestamp() {
        val engine = WorkoutEngine(ActivityType.RUNNING)

        assertRejected(
            engine.process(sample(0.0, BASE_TIME, 1_000L).copy(latitude = 90.1), BASE_TIME),
            LocationRejectionReason.INVALID_COORDINATES,
            persistable = false
        )
        assertRejected(
            engine.process(sample(0.0, BASE_TIME, 1_000L).copy(accuracyMeters = Double.NaN), BASE_TIME),
            LocationRejectionReason.INVALID_ACCURACY,
            persistable = false
        )
        assertRejected(
            engine.process(sample(0.0, BASE_TIME, 1_000L).copy(elapsedRealtimeMillis = 0L), BASE_TIME),
            LocationRejectionReason.INVALID_ELAPSED_REALTIME,
            persistable = true
        )
        assertRejected(
            engine.process(
                sample(0.0, BASE_TIME, 10_000L),
                currentTimeMillis = BASE_TIME,
                currentElapsedRealtimeMillis = 1_000L
            ),
            LocationRejectionReason.FUTURE_ELAPSED_REALTIME,
            persistable = true
        )
    }

    @Test
    fun rejectsMockStaleFutureAndOutOfOrderSamples() {
        val engine = WorkoutEngine(ActivityType.RUNNING)
        assertRejected(
            engine.process(sample(0.0, BASE_TIME, 1_000L).copy(isMock = true), BASE_TIME),
            LocationRejectionReason.MOCK_LOCATION,
            persistable = false
        )
        assertRejected(
            engine.process(sample(0.0, BASE_TIME - 31_000L, 1_000L), BASE_TIME),
            LocationRejectionReason.STALE_TIMESTAMP,
            persistable = true
        )
        assertRejected(
            engine.process(sample(0.0, BASE_TIME + 6_000L, 1_000L), BASE_TIME),
            LocationRejectionReason.FUTURE_TIMESTAMP,
            persistable = true
        )

        val first = sample(0.0, BASE_TIME, 1_000L)
        assertTrue(engine.process(first, BASE_TIME).accepted)
        assertRejected(
            engine.process(sample(0.0001, BASE_TIME, 2_000L), BASE_TIME + 1_000L),
            LocationRejectionReason.OUT_OF_ORDER,
            persistable = true
        )
    }

    @Test
    fun rejectsImplausibleJumpsWithoutAddingTheirDistance() {
        val engine = WorkoutEngine(ActivityType.WALKING)
        engine.process(sample(0.0, BASE_TIME, 1_000L), currentTimeMillis = BASE_TIME)

        val decision = engine.process(
            sample(0.1, BASE_TIME + 1_000L, 2_000L),
            currentTimeMillis = BASE_TIME + 1_000L
        )

        assertRejected(decision, LocationRejectionReason.IMPLAUSIBLE_MOVEMENT, persistable = true)
        assertEquals(0.0, engine.distanceMeters, 0.0)
    }

    @Test
    fun resetAfterPausePreventsDistanceAcrossPausedTime() {
        val engine = WorkoutEngine(ActivityType.RUNNING)
        engine.process(sample(0.0, BASE_TIME, 1_000L), currentTimeMillis = BASE_TIME)
        engine.process(
            sample(0.0005, BASE_TIME + 10_000L, 11_000L),
            currentTimeMillis = BASE_TIME + 10_000L
        )
        val savedDistance = engine.distanceMeters

        engine.resetLocationBaseline()
        val firstAfterResume = engine.process(
            sample(1.0, BASE_TIME + 3_600_000L, 3_601_000L),
            currentTimeMillis = BASE_TIME + 3_600_000L
        )

        assertTrue(firstAfterResume.accepted)
        assertEquals(0.0, firstAfterResume.distanceDeltaMeters, 0.0)
        assertEquals(savedDistance, engine.distanceMeters, 0.0)
    }

    @Test
    fun haversineUsesGreatCircleMetersAcrossTheEquator() {
        assertEquals(
            111_194.9,
            WorkoutEngine.haversineDistanceMeters(0.0, 0.0, 0.0, 1.0),
            1.0
        )
        assertFalse(WorkoutEngine.haversineDistanceMeters(0.0, 0.0, 0.0, 1.0).isNaN())
    }

    private fun assertRejected(
        decision: LocationDecision,
        reason: LocationRejectionReason,
        persistable: Boolean
    ) {
        assertFalse(decision.accepted)
        assertFalse(decision.distanceEligible)
        assertEquals(0.0, decision.distanceDeltaMeters, 0.0)
        assertEquals(reason, decision.rejectionReason)
        assertEquals(persistable, decision.persistable)
    }

    private fun sample(
        longitude: Double,
        recordedAt: Long,
        elapsedRealtime: Long,
        accuracy: Double = 3.0
    ) = GpsLocationSample(
        latitude = 0.0,
        longitude = longitude,
        accuracyMeters = accuracy,
        recordedAtMillis = recordedAt,
        elapsedRealtimeMillis = elapsedRealtime
    )

    private companion object {
        const val BASE_TIME = 1_800_000_000_000L
    }
}
