package com.rcfitness.app.workout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutPermissionPolicyTest {
    @Test
    fun preciseLocationGpsAndNotificationsAllowWorkoutStart() {
        assertNull(
            WorkoutPermissionSnapshot(
                locationAccess = LocationAccessLevel.PRECISE,
                locationServicesEnabled = true,
                notificationsGranted = true
            ).startBlocker()
        )
    }

    @Test
    fun approximateOnlyAccessIsReportedSeparatelyFromDenial() {
        assertEquals(
            WorkoutStartBlocker.APPROXIMATE_LOCATION_ONLY,
            snapshot(locationAccess = LocationAccessLevel.APPROXIMATE_ONLY).startBlocker()
        )
    }

    @Test
    fun permissionDenialsAndDisabledGpsBlockStarting() {
        assertEquals(
            WorkoutStartBlocker.LOCATION_PERMISSION_REQUIRED,
            snapshot(locationAccess = LocationAccessLevel.DENIED).startBlocker()
        )
        assertEquals(
            WorkoutStartBlocker.LOCATION_SERVICES_DISABLED,
            snapshot(locationServicesEnabled = false).startBlocker()
        )
        assertEquals(
            WorkoutStartBlocker.NOTIFICATION_PERMISSION_REQUIRED,
            snapshot(notificationsGranted = false).startBlocker()
        )
    }

    private fun snapshot(
        locationAccess: LocationAccessLevel = LocationAccessLevel.PRECISE,
        locationServicesEnabled: Boolean = true,
        notificationsGranted: Boolean = true
    ) = WorkoutPermissionSnapshot(locationAccess, locationServicesEnabled, notificationsGranted)
}
