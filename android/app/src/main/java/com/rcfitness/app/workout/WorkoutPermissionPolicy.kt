package com.rcfitness.app.workout

enum class LocationAccessLevel {
    PRECISE,
    APPROXIMATE_ONLY,
    DENIED
}

enum class WorkoutStartBlocker(val status: String) {
    LOCATION_PERMISSION_REQUIRED("locationPermissionDenied"),
    APPROXIMATE_LOCATION_ONLY("approximateLocationOnly"),
    LOCATION_SERVICES_DISABLED("locationServicesDisabled"),
    NOTIFICATION_PERMISSION_REQUIRED("notificationPermissionDenied")
}

data class WorkoutPermissionSnapshot(
    val locationAccess: LocationAccessLevel,
    val locationServicesEnabled: Boolean,
    val notificationsGranted: Boolean
) {
    fun startBlocker(): WorkoutStartBlocker? = when {
        locationAccess == LocationAccessLevel.DENIED -> WorkoutStartBlocker.LOCATION_PERMISSION_REQUIRED
        locationAccess == LocationAccessLevel.APPROXIMATE_ONLY -> WorkoutStartBlocker.APPROXIMATE_LOCATION_ONLY
        !locationServicesEnabled -> WorkoutStartBlocker.LOCATION_SERVICES_DISABLED
        !notificationsGranted -> WorkoutStartBlocker.NOTIFICATION_PERMISSION_REQUIRED
        else -> null
    }
}
