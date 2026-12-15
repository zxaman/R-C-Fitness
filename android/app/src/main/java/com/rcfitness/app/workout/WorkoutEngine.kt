package com.rcfitness.app.workout

import com.rcfitness.app.data.model.ActivityType
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** An unmodified sample supplied by the Android GPS provider. */
data class GpsLocationSample(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val recordedAtMillis: Long,
    val elapsedRealtimeMillis: Long,
    val altitudeMeters: Double? = null,
    val speedMetersPerSecond: Double? = null,
    val isMock: Boolean = false
)

enum class LocationRejectionReason(val wireValue: String) {
    MOCK_LOCATION("mock_location"),
    INVALID_COORDINATES("invalid_coordinates"),
    INVALID_ACCURACY("invalid_accuracy"),
    INVALID_TIMESTAMP("invalid_timestamp"),
    INVALID_ELAPSED_REALTIME("invalid_elapsed_realtime"),
    INVALID_CLOCK("invalid_clock"),
    FUTURE_TIMESTAMP("future_timestamp"),
    FUTURE_ELAPSED_REALTIME("future_elapsed_realtime"),
    STALE_TIMESTAMP("stale_timestamp"),
    OUT_OF_ORDER("out_of_order"),
    INACCURATE("inaccurate"),
    IMPLAUSIBLE_MOVEMENT("implausible_movement")
}

data class LocationDecision(
    val accepted: Boolean,
    /** True only for samples the engine permits to participate in distance tracking. */
    val distanceEligible: Boolean,
    val distanceDeltaMeters: Double,
    val rejectionReason: LocationRejectionReason?,
    /** Invalid/mock samples are rejected but cannot safely be represented in the Room schema. */
    val persistable: Boolean
)

data class ActivityMotionLimits(
    val maximumPlausibleSpeedMetersPerSecond: Double,
    val maximumJumpMeters: Double
) {
    init {
        require(maximumPlausibleSpeedMetersPerSecond.isFinite() && maximumPlausibleSpeedMetersPerSecond > 0.0)
        require(maximumJumpMeters.isFinite() && maximumJumpMeters > 0.0)
    }
}

/** Central place for the GPS quality, freshness, and movement thresholds. */
const val MAXIMUM_GPS_ACCURACY_METERS = 35.0

data class GpsFilterConfig(
    val maximumAccuracyMeters: Double = MAXIMUM_GPS_ACCURACY_METERS,
    val maximumSampleAgeMillis: Long = 30_000L,
    val maximumFutureSkewMillis: Long = 5_000L,
    val motionLimits: Map<ActivityType, ActivityMotionLimits> = mapOf(
        ActivityType.WALKING to ActivityMotionLimits(
            maximumPlausibleSpeedMetersPerSecond = 6.0,
            maximumJumpMeters = 180.0
        ),
        ActivityType.RUNNING to ActivityMotionLimits(
            maximumPlausibleSpeedMetersPerSecond = 12.5,
            maximumJumpMeters = 300.0
        ),
        ActivityType.CYCLING to ActivityMotionLimits(
            maximumPlausibleSpeedMetersPerSecond = 45.0,
            maximumJumpMeters = 1_200.0
        )
    )
) {
    init {
        require(maximumAccuracyMeters.isFinite() && maximumAccuracyMeters >= 0.0)
        require(maximumSampleAgeMillis >= 0L)
        require(maximumFutureSkewMillis >= 0L)
        require(motionLimits.keys.containsAll(ActivityType.values().toList())) {
            "Motion limits must be defined for every supported activity."
        }
    }
}

/** Stateful GPS quality filter and distance accumulator for one workout segment. */
class WorkoutEngine(
    private val activityType: ActivityType,
    private val config: GpsFilterConfig = GpsFilterConfig()
) {
    private data class SampleOrder(val recordedAtMillis: Long, val elapsedRealtimeMillis: Long)

    private var latestObservedOrder: SampleOrder? = null
    private var previousEligibleSample: GpsLocationSample? = null

    var distanceMeters: Double = 0.0
        private set

    fun process(
        sample: GpsLocationSample,
        currentTimeMillis: Long,
        currentElapsedRealtimeMillis: Long? = null
    ): LocationDecision {
        if (sample.isMock) return reject(LocationRejectionReason.MOCK_LOCATION, persistable = false)
        if (!sample.latitude.isFinite() || sample.latitude !in -90.0..90.0 ||
            !sample.longitude.isFinite() || sample.longitude !in -180.0..180.0
        ) {
            return reject(LocationRejectionReason.INVALID_COORDINATES, persistable = false)
        }
        if (!sample.accuracyMeters.isFinite() || sample.accuracyMeters < 0.0) {
            return reject(LocationRejectionReason.INVALID_ACCURACY, persistable = false)
        }
        if (sample.recordedAtMillis <= 0L) {
            return reject(LocationRejectionReason.INVALID_TIMESTAMP, persistable = false)
        }
        if (sample.elapsedRealtimeMillis <= 0L) {
            return reject(LocationRejectionReason.INVALID_ELAPSED_REALTIME, persistable = true)
        }
        if (currentTimeMillis <= 0L || currentElapsedRealtimeMillis?.let { it <= 0L } == true) {
            return reject(LocationRejectionReason.INVALID_CLOCK, persistable = true)
        }

        val currentElapsed = currentElapsedRealtimeMillis
        if (currentElapsed != null &&
            sample.elapsedRealtimeMillis > saturatedAdd(currentElapsed, config.maximumFutureSkewMillis)
        ) {
            return reject(LocationRejectionReason.FUTURE_ELAPSED_REALTIME, persistable = true)
        }

        val latestAllowedTimestamp = saturatedAdd(currentTimeMillis, config.maximumFutureSkewMillis)
        if (sample.recordedAtMillis > latestAllowedTimestamp) {
            return reject(LocationRejectionReason.FUTURE_TIMESTAMP, persistable = true)
        }
        if (currentTimeMillis - sample.recordedAtMillis > config.maximumSampleAgeMillis) {
            return reject(LocationRejectionReason.STALE_TIMESTAMP, persistable = true)
        }

        val priorObserved = latestObservedOrder
        if (priorObserved != null &&
            (sample.recordedAtMillis <= priorObserved.recordedAtMillis ||
                sample.elapsedRealtimeMillis <= priorObserved.elapsedRealtimeMillis)
        ) {
            return reject(LocationRejectionReason.OUT_OF_ORDER, persistable = true)
        }

        // Keep an order watermark even for poor-accuracy or jump-rejected fixes so an older
        // provider callback cannot later be mistaken for a new point.
        latestObservedOrder = SampleOrder(sample.recordedAtMillis, sample.elapsedRealtimeMillis)

        if (sample.accuracyMeters > config.maximumAccuracyMeters) {
            return reject(LocationRejectionReason.INACCURATE, persistable = true)
        }

        val previous = previousEligibleSample
        var distanceDeltaMeters = 0.0
        if (previous != null) {
            val elapsedMillis = sample.elapsedRealtimeMillis - previous.elapsedRealtimeMillis
            val haversineDistanceMeters = haversineDistanceMeters(
                previous.latitude,
                previous.longitude,
                sample.latitude,
                sample.longitude
            )
            val limits = config.motionLimits.getValue(activityType)
            val uncertaintyAdjustedDistance = maxOf(
                0.0,
                haversineDistanceMeters - previous.accuracyMeters - sample.accuracyMeters
            )
            val plausibleSpeed = uncertaintyAdjustedDistance / (elapsedMillis / MILLIS_PER_SECOND)
            if (haversineDistanceMeters > limits.maximumJumpMeters ||
                plausibleSpeed > limits.maximumPlausibleSpeedMetersPerSecond
            ) {
                return reject(LocationRejectionReason.IMPLAUSIBLE_MOVEMENT, persistable = true)
            }
            distanceDeltaMeters = haversineDistanceMeters
        }

        previousEligibleSample = sample
        distanceMeters += distanceDeltaMeters
        return LocationDecision(
            accepted = true,
            distanceEligible = true,
            distanceDeltaMeters = distanceDeltaMeters,
            rejectionReason = null,
            persistable = true
        )
    }

    /** A resumed segment starts with a fresh GPS baseline; paused time adds no distance. */
    fun resetLocationBaseline() {
        latestObservedOrder = null
        previousEligibleSample = null
    }

    private fun reject(reason: LocationRejectionReason, persistable: Boolean): LocationDecision =
        LocationDecision(
            accepted = false,
            distanceEligible = false,
            distanceDeltaMeters = 0.0,
            rejectionReason = reason,
            persistable = persistable
        )

    companion object {
        private const val EARTH_RADIUS_METERS = 6_371_000.0
        private const val MILLIS_PER_SECOND = 1_000.0

        /** Great-circle distance between two coordinates, returned in meters. */
        fun haversineDistanceMeters(
            latitude1: Double,
            longitude1: Double,
            latitude2: Double,
            longitude2: Double
        ): Double {
            require(latitude1.isFinite() && latitude1 in -90.0..90.0)
            require(latitude2.isFinite() && latitude2 in -90.0..90.0)
            require(longitude1.isFinite() && longitude1 in -180.0..180.0)
            require(longitude2.isFinite() && longitude2 in -180.0..180.0)

            val latitudeDelta = Math.toRadians(latitude2 - latitude1)
            val longitudeDelta = Math.toRadians(longitude2 - longitude1)
            val latitude1Radians = Math.toRadians(latitude1)
            val latitude2Radians = Math.toRadians(latitude2)
            val haversine = sin(latitudeDelta / 2.0) * sin(latitudeDelta / 2.0) +
                cos(latitude1Radians) * cos(latitude2Radians) *
                sin(longitudeDelta / 2.0) * sin(longitudeDelta / 2.0)
            val centralAngle = 2.0 * asin(sqrt(haversine.coerceIn(0.0, 1.0)))
            return EARTH_RADIUS_METERS * centralAngle
        }

        private fun saturatedAdd(value: Long, increment: Long): Long =
            if (Long.MAX_VALUE - value < increment) Long.MAX_VALUE else value + increment
    }
}
