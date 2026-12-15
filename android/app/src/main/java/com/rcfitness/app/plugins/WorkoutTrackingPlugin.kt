package com.rcfitness.app.plugins

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ResultReceiver
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import com.getcapacitor.annotation.Permission
import com.getcapacitor.annotation.PermissionCallback
import com.rcfitness.app.data.model.ActivityType
import com.rcfitness.app.workout.LocationAccessLevel
import com.rcfitness.app.workout.WorkoutForegroundService
import com.rcfitness.app.workout.WorkoutPermissionSnapshot

private const val LOCATION_PERMISSION_ALIAS = "location"
private const val NOTIFICATION_PERMISSION_ALIAS = "notifications"

/** Capacitor command boundary. GPS acquisition and all workout execution remain native. */
@CapacitorPlugin(
    name = "WorkoutTracking",
    permissions = [
        Permission(
            alias = LOCATION_PERMISSION_ALIAS,
            strings = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION]
        ),
        Permission(
            alias = NOTIFICATION_PERMISSION_ALIAS,
            strings = [Manifest.permission.POST_NOTIFICATIONS]
        )
    ]
)
class WorkoutTrackingPlugin : Plugin() {
    @PluginMethod
    fun getPermissionStatus(call: PluginCall) {
        call.resolve(permissionStatusJson())
    }

    /** Must be invoked directly from a visible app action; this plugin never starts tracking in JS. */
    @PluginMethod
    fun startWorkout(call: PluginCall) {
        val activityType = try {
            ActivityType.fromWireValue(call.getString("activityType") ?: "")
        } catch (_: IllegalArgumentException) {
            call.reject("A supported activity type is required.", "INVALID_ARGUMENT")
            return
        }
        beginStartOrResume(call, activityType)
    }

    @PluginMethod
    fun pauseWorkout(call: PluginCall) = dispatchVisibleCommand(call, WorkoutForegroundService.ACTION_PAUSE)

    @PluginMethod
    fun resumeWorkout(call: PluginCall) = beginStartOrResume(call, activityType = null)

    @PluginMethod
    fun finishWorkout(call: PluginCall) = dispatchVisibleCommand(call, WorkoutForegroundService.ACTION_FINISH)

    @PluginMethod
    fun discardWorkout(call: PluginCall) = dispatchVisibleCommand(call, WorkoutForegroundService.ACTION_DISCARD)

    @PermissionCallback
    private fun onLocationPermissionResult(call: PluginCall) {
        continueAfterLocationPermission(
            call,
            mayRequestLocation = false,
            mayRequestNotification = true
        )
    }

    @PermissionCallback
    private fun onNotificationPermissionResult(call: PluginCall) {
        if (!isActivityVisible()) {
            resolveStatus(call, STATUS_NOT_VISIBLE)
            return
        }
        if (!hasNotificationPermission()) {
            resolveStatus(call, STATUS_NOTIFICATION_PERMISSION_DENIED)
            return
        }
        continueAfterLocationPermission(
            call,
            mayRequestLocation = false,
            mayRequestNotification = false
        )
    }

    private fun beginStartOrResume(call: PluginCall, activityType: ActivityType?) {
        if (!isActivityVisible()) {
            resolveStatus(call, STATUS_NOT_VISIBLE)
            return
        }
        if (call.methodName == METHOD_START && activityType == null) {
            call.reject("A supported activity type is required.", "INVALID_ARGUMENT")
            return
        }
        continueAfterLocationPermission(
            call,
            mayRequestLocation = true,
            mayRequestNotification = true
        )
    }

    private fun continueAfterLocationPermission(
        call: PluginCall,
        mayRequestLocation: Boolean,
        mayRequestNotification: Boolean
    ) {
        if (!isActivityVisible()) {
            resolveStatus(call, STATUS_NOT_VISIBLE)
            return
        }

        when (locationAccessLevel()) {
            LocationAccessLevel.DENIED -> {
                if (mayRequestLocation) {
                    requestPermissionForAlias(LOCATION_PERMISSION_ALIAS, call, "onLocationPermissionResult")
                } else {
                    resolveStatus(call, STATUS_LOCATION_PERMISSION_DENIED)
                }
                return
            }
            LocationAccessLevel.APPROXIMATE_ONLY -> {
                resolveStatus(call, STATUS_APPROXIMATE_LOCATION_ONLY)
                return
            }
            LocationAccessLevel.PRECISE -> Unit
        }

        if (!isGpsProviderEnabled()) {
            resolveStatus(call, STATUS_LOCATION_SERVICES_DISABLED)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission()) {
            if (mayRequestNotification) {
                requestPermissionForAlias(NOTIFICATION_PERMISSION_ALIAS, call, "onNotificationPermissionResult")
            } else {
                resolveStatus(call, STATUS_NOTIFICATION_PERMISSION_DENIED)
            }
            return
        }

        dispatchWorkoutCommand(call)
    }

    private fun dispatchVisibleCommand(call: PluginCall, action: String) {
        if (!isActivityVisible()) {
            resolveStatus(call, STATUS_NOT_VISIBLE)
            return
        }
        dispatchServiceCommand(call, action)
    }

    private fun dispatchWorkoutCommand(call: PluginCall) {
        if (!isActivityVisible()) {
            resolveStatus(call, STATUS_NOT_VISIBLE)
            return
        }
        val action = if (call.methodName == METHOD_RESUME) {
            WorkoutForegroundService.ACTION_RESUME
        } else {
            WorkoutForegroundService.ACTION_START
        }
        dispatchServiceCommand(call, action)
    }

    private fun dispatchServiceCommand(call: PluginCall, action: String) {
        val intent = Intent(getContext(), WorkoutForegroundService::class.java).setAction(action)
        if (call.methodName == METHOD_START) {
            intent.putExtra(
                WorkoutForegroundService.EXTRA_ACTIVITY_TYPE,
                call.getString("activityType")
            )
        }
        intent.putExtra(
            WorkoutForegroundService.EXTRA_RESULT_RECEIVER,
            object : ResultReceiver(Handler(Looper.getMainLooper())) {
                override fun onReceiveResult(resultCode: Int, resultData: Bundle?) {
                    val response = JSObject().put(
                        "status",
                        resultData?.getString(WorkoutForegroundService.RESULT_STATUS) ?: STATUS_SERVICE_ERROR
                    )
                    resultData?.getString(WorkoutForegroundService.RESULT_WORKOUT_ID)?.let {
                        response.put("workoutId", it)
                    }
                    resultData?.getString(WorkoutForegroundService.RESULT_ERROR_CODE)?.let {
                        response.put("code", it)
                    }
                    if (resultData?.containsKey(WorkoutForegroundService.RESULT_DISTANCE_METERS) == true) {
                        response.put(
                            "distanceMeters",
                            resultData.getDouble(WorkoutForegroundService.RESULT_DISTANCE_METERS)
                        )
                    }
                    if (resultData?.containsKey(WorkoutForegroundService.RESULT_DURATION_SECONDS) == true) {
                        response.put(
                            "durationSeconds",
                            resultData.getLong(WorkoutForegroundService.RESULT_DURATION_SECONDS)
                        )
                    }
                    call.resolve(response)
                }
            }
        )

        try {
            if (action == WorkoutForegroundService.ACTION_START ||
                action == WorkoutForegroundService.ACTION_RESUME
            ) {
                ContextCompat.startForegroundService(getContext(), intent)
            } else {
                getContext().startService(intent)
            }
        } catch (_: Exception) {
            resolveStatus(call, STATUS_SERVICE_START_FAILED)
        }
    }

    private fun permissionStatusJson(): JSObject {
        val snapshot = permissionSnapshot()
        val access = when (snapshot.locationAccess) {
            LocationAccessLevel.PRECISE -> "precise"
            LocationAccessLevel.APPROXIMATE_ONLY -> "approximate"
            LocationAccessLevel.DENIED -> "denied"
        }
        val notificationStatus = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> "notRequired"
            snapshot.notificationsGranted -> "granted"
            else -> "denied"
        }
        return JSObject()
            .put("locationAccess", access)
            .put("locationServicesEnabled", snapshot.locationServicesEnabled)
            .put("notificationPermission", notificationStatus)
    }

    private fun permissionSnapshot(): WorkoutPermissionSnapshot = WorkoutPermissionSnapshot(
        locationAccess = locationAccessLevel(),
        locationServicesEnabled = isGpsProviderEnabled(),
        notificationsGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || hasNotificationPermission()
    )

    private fun locationAccessLevel(): LocationAccessLevel {
        val context = getContext()
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (fineGranted) return LocationAccessLevel.PRECISE

        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return if (coarseGranted) LocationAccessLevel.APPROXIMATE_ONLY else LocationAccessLevel.DENIED
    }

    private fun hasNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                getContext(),
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

    private fun isGpsProviderEnabled(): Boolean = try {
        val locationManager = getContext().getSystemService(Context.LOCATION_SERVICE) as LocationManager
        locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
    } catch (_: Exception) {
        false
    }

    private fun isActivityVisible(): Boolean {
        val activity: Activity = getActivity() ?: return false
        if (activity.isFinishing || activity.isDestroyed) return false
        val owner = activity as? LifecycleOwner ?: return false
        return owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    }

    private fun resolveStatus(call: PluginCall, status: String) {
        call.resolve(JSObject().put("status", status))
    }

    companion object {
        private const val METHOD_START = "startWorkout"
        private const val METHOD_RESUME = "resumeWorkout"

        const val STATUS_NOT_VISIBLE = "notVisible"
        const val STATUS_LOCATION_PERMISSION_DENIED = "locationPermissionDenied"
        const val STATUS_APPROXIMATE_LOCATION_ONLY = "approximateLocationOnly"
        const val STATUS_LOCATION_SERVICES_DISABLED = "locationServicesDisabled"
        const val STATUS_NOTIFICATION_PERMISSION_DENIED = "notificationPermissionDenied"
        const val STATUS_SERVICE_ERROR = "serviceError"
        const val STATUS_SERVICE_START_FAILED = "serviceStartFailed"
    }
}
