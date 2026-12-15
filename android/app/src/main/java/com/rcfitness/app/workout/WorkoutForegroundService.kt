package com.rcfitness.app.workout

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.ResultReceiver
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import com.rcfitness.app.MainActivity
import com.rcfitness.app.R
import com.rcfitness.app.data.FitnessDatabase
import com.rcfitness.app.data.entities.WorkoutEntity
import com.rcfitness.app.data.entities.WorkoutLocationEntity
import com.rcfitness.app.data.entities.WorkoutSegmentEntity
import com.rcfitness.app.data.model.ActivityType
import com.rcfitness.app.data.model.WorkoutStatus
import com.rcfitness.app.data.repository.WorkoutExecutionRepository
import com.rcfitness.app.data.repository.WorkoutRepository
import java.time.ZoneId
import java.util.UUID

/** The only component that subscribes to Android GPS updates for an active workout. */
class WorkoutForegroundService : Service(), LocationListener {
    private lateinit var workerThread: HandlerThread
    private lateinit var worker: Handler
    private lateinit var locationManager: LocationManager
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var foregroundStarted = false

    private var activeWorkoutId: String? = null
    private var workoutEngine: WorkoutEngine? = null

    @Volatile
    private var tracking = false

    @Volatile
    private var locationUpdatesRegistered = false

    override fun onCreate() {
        super.onCreate()
        workerThread = HandlerThread(WORKER_THREAD_NAME, android.os.Process.THREAD_PRIORITY_BACKGROUND)
        workerThread.start()
        worker = Handler(workerThread.looper)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelfResult(startId)
            return START_NOT_STICKY
        }

        val action = intent.action
        val resultReceiver = resultReceiverFrom(intent)
        if (action == ACTION_START || action == ACTION_RESUME) {
            val blocker = startBlocker()
            if (blocker != null) {
                sendResult(resultReceiver, blocker.status, errorCode = blocker.status)
                if (foregroundStarted) {
                    if (blocker != WorkoutStartBlocker.NOTIFICATION_PERMISSION_REQUIRED) {
                        worker.post { pauseIfLocationUnavailable(blocker) }
                    }
                } else {
                    stopSelfResult(startId)
                }
                return START_NOT_STICKY
            }
            try {
                ensureForeground()
            } catch (error: Exception) {
                Log.e(TAG, "Could not enter the location foreground-service state.", error)
                sendResult(resultReceiver, STATUS_SERVICE_ERROR, errorCode = ERROR_FOREGROUND_START)
                stopSelfResult(startId)
                return START_NOT_STICKY
            }
        }

        worker.post {
            try {
                when (action) {
                    ACTION_START -> startWorkout(intent, resultReceiver, startId)
                    ACTION_PAUSE -> pauseWorkout(resultReceiver, startId)
                    ACTION_RESUME -> resumeWorkout(resultReceiver, startId)
                    ACTION_FINISH -> finishWorkout(resultReceiver, startId)
                    ACTION_DISCARD -> discardWorkout(resultReceiver, startId)
                    else -> {
                        sendResult(resultReceiver, STATUS_SERVICE_ERROR, errorCode = ERROR_UNKNOWN_ACTION)
                        stopService(startId)
                    }
                }
            } catch (error: Exception) {
                Log.e(TAG, "Workout command failed.", error)
                sendResult(resultReceiver, STATUS_SERVICE_ERROR, errorCode = ERROR_WORKOUT_COMMAND)
                when (action) {
                    ACTION_START, ACTION_RESUME -> {
                        stopLocationUpdates()
                        if (activeWorkoutId == null) stopService(startId)
                    }
                    ACTION_PAUSE -> {
                        pauseAfterPersistenceFailure()
                        if (!foregroundStarted) stopService(startId)
                    }
                    ACTION_FINISH, ACTION_DISCARD -> {
                        pauseAfterPersistenceFailure()
                        stopService(startId)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        tracking = false
        if (locationUpdatesRegistered) {
            try {
                locationManager.removeUpdates(this)
            } catch (_: SecurityException) {
                // The subscription is still removed when Android has revoked location permission.
            }
            locationUpdatesRegistered = false
        }
        workerThread.quitSafely()
        super.onDestroy()
    }

    override fun onLocationChanged(location: Location) {
        processGpsLocation(location)
    }

    override fun onLocationChanged(locations: MutableList<Location>) {
        locations.sortedBy { it.elapsedRealtimeNanos }.forEach(::processGpsLocation)
    }

    @Deprecated("Deprecated by Android; provider state callbacks are still used on supported devices.")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    override fun onProviderEnabled(provider: String) = Unit

    override fun onProviderDisabled(provider: String) {
        if (provider != LocationManager.GPS_PROVIDER) return
        pauseIfLocationUnavailable(WorkoutStartBlocker.LOCATION_SERVICES_DISABLED)
    }

    private fun startWorkout(intent: Intent, receiver: ResultReceiver?, startId: Int) {
        if (activeWorkoutId != null) {
            sendResult(receiver, STATUS_ACTIVE_WORKOUT_EXISTS, workoutId = activeWorkoutId)
            return
        }

        val repository = workoutRepository()
        val existingWorkout = repository.getActiveWorkout()
        if (existingWorkout != null) {
            sendResult(
                receiver,
                STATUS_ACTIVE_WORKOUT_EXISTS,
                workoutId = existingWorkout.id
            )
            stopService(startId)
            return
        }

        if (!isGpsProviderEnabled()) {
            sendResult(receiver, STATUS_LOCATION_SERVICES_DISABLED, errorCode = STATUS_LOCATION_SERVICES_DISABLED)
            stopService(startId)
            return
        }

        val activityType = try {
            ActivityType.fromWireValue(intent.getStringExtra(EXTRA_ACTIVITY_TYPE) ?: "")
        } catch (_: IllegalArgumentException) {
            sendResult(receiver, STATUS_SERVICE_ERROR, errorCode = ERROR_INVALID_ACTIVITY)
            stopService(startId)
            return
        }

        val now = System.currentTimeMillis()
        val elapsedRealtime = SystemClock.elapsedRealtime()
        val bootCount = currentBootCount()
        val workoutId = UUID.randomUUID().toString()
        val workout = WorkoutEntity(
            id = workoutId,
            activityType = activityType,
            startTime = now,
            endTime = null,
            durationSeconds = 0L,
            movingDurationSeconds = 0L,
            distanceMeters = 0.0,
            averageSpeed = 0.0,
            maximumSpeed = 0.0,
            averagePaceSecondsPerKm = null,
            calories = null,
            status = WorkoutStatus.IN_PROGRESS,
            timeZoneId = ZoneId.systemDefault().id,
            lastHeartbeatAt = now,
            bootCount = bootCount,
            bodyMassKgSnapshot = null,
            createdAt = now,
            updatedAt = now
        )
        val firstSegment = WorkoutSegmentEntity(
            workoutId = workoutId,
            startedAt = now,
            endedAt = null,
            startElapsedRealtimeMs = elapsedRealtime,
            endElapsedRealtimeMs = null,
            bootCount = bootCount
        )

        repository.startWorkout(workout, firstSegment)
        activeWorkoutId = workoutId
        workoutEngine = WorkoutEngine(activityType)
        tracking = true
        try {
            requestGpsUpdates()
        } catch (error: Exception) {
            tracking = false
            stopLocationUpdates()
            workoutEngine = null
            activeWorkoutId = null
            repository.delete(workoutId)
            Log.e(TAG, "GPS subscription could not be started; the empty workout was removed.", error)
            sendResult(receiver, STATUS_SERVICE_ERROR, errorCode = ERROR_GPS_SUBSCRIPTION)
            stopService(startId)
            return
        }

        updateNotification(getString(R.string.workout_notification_tracking))
        WorkoutTrackingEvents.publishStateChanged()
        sendResult(receiver, STATUS_STARTED, workoutId = workoutId)
    }

    private fun pauseWorkout(receiver: ResultReceiver?, startId: Int) {
        val workout = workoutRepository().getActiveWorkout()
        if (workout == null) {
            sendResult(receiver, STATUS_NO_ACTIVE_WORKOUT)
            stopService(startId)
            return
        }
        if (workout.status == WorkoutStatus.PAUSED) {
            activeWorkoutId = workout.id
            sendResult(receiver, STATUS_PAUSED, workoutId = workout.id)
            if (!foregroundStarted) stopService(startId)
            return
        }

        tracking = false
        stopLocationUpdates()
        workoutEngine?.resetLocationBaseline()
        val paused = workoutRepository().pauseWorkout(
            workoutId = workout.id,
            pausedAt = System.currentTimeMillis(),
            endElapsedRealtimeMs = SystemClock.elapsedRealtime()
        )
        activeWorkoutId = paused.id
        updateNotification(getString(R.string.workout_notification_paused))
        WorkoutTrackingEvents.publishStateChanged()
        sendResult(
            receiver,
            STATUS_PAUSED,
            workoutId = paused.id,
            durationSeconds = paused.durationSeconds,
            distanceMeters = paused.distanceMeters
        )
        if (!foregroundStarted) stopService(startId)
    }

    private fun resumeWorkout(receiver: ResultReceiver?, startId: Int) {
        val repository = workoutRepository()
        val workout = repository.getActiveWorkout()
        if (workout == null) {
            sendResult(receiver, STATUS_NO_ACTIVE_WORKOUT)
            stopService(startId)
            return
        }
        if (workout.status == WorkoutStatus.IN_PROGRESS) {
            if (activeWorkoutId == workout.id && tracking) {
                sendResult(receiver, STATUS_ALREADY_TRACKING, workoutId = workout.id)
            } else {
                sendResult(receiver, STATUS_WORKOUT_NOT_PAUSED, workoutId = workout.id)
                stopService(startId)
            }
            return
        }

        if (!isGpsProviderEnabled()) {
            sendResult(receiver, STATUS_LOCATION_SERVICES_DISABLED, errorCode = STATUS_LOCATION_SERVICES_DISABLED)
            stopService(startId)
            return
        }

        val now = System.currentTimeMillis()
        val elapsedRealtime = SystemClock.elapsedRealtime()
        val bootCount = currentBootCount()
        val resumed = repository.resumeWorkout(
            workoutId = workout.id,
            nextSegment = WorkoutSegmentEntity(
                workoutId = workout.id,
                startedAt = now,
                endedAt = null,
                startElapsedRealtimeMs = elapsedRealtime,
                endElapsedRealtimeMs = null,
                bootCount = bootCount
            )
        )
        activeWorkoutId = resumed.id
        workoutEngine = WorkoutEngine(resumed.activityType)
        tracking = true
        try {
            requestGpsUpdates()
        } catch (error: Exception) {
            tracking = false
            stopLocationUpdates()
            workoutEngine?.resetLocationBaseline()
            val paused = repository.pauseWorkout(
                workoutId = resumed.id,
                pausedAt = System.currentTimeMillis(),
                endElapsedRealtimeMs = SystemClock.elapsedRealtime()
            )
            workoutEngine = null
            updateNotification(getString(R.string.workout_notification_paused))
            WorkoutTrackingEvents.publishStateChanged()
            Log.e(TAG, "GPS subscription failed after resume; the workout was paused again.", error)
            sendResult(
                receiver,
                STATUS_SERVICE_ERROR,
                workoutId = paused.id,
                errorCode = ERROR_GPS_SUBSCRIPTION
            )
            return
        }

        updateNotification(getString(R.string.workout_notification_tracking))
        WorkoutTrackingEvents.publishStateChanged()
        sendResult(
            receiver,
            STATUS_RESUMED,
            workoutId = resumed.id,
            durationSeconds = resumed.durationSeconds,
            distanceMeters = resumed.distanceMeters
        )
    }

    private fun finishWorkout(receiver: ResultReceiver?, startId: Int) {
        val repository = workoutRepository()
        val workout = repository.getActiveWorkout()
        if (workout == null) {
            sendResult(receiver, STATUS_NO_ACTIVE_WORKOUT)
            stopService(startId)
            return
        }

        tracking = false
        stopLocationUpdates()
        val completed = repository.finishWorkout(
            workoutId = workout.id,
            finishedAt = System.currentTimeMillis(),
            endElapsedRealtimeMs = if (workout.status == WorkoutStatus.IN_PROGRESS) {
                SystemClock.elapsedRealtime()
            } else {
                null
            }
        )
        activeWorkoutId = null
        workoutEngine = null
        WorkoutTrackingEvents.publishStateChanged()
        sendResult(
            receiver,
            STATUS_FINISHED,
            workoutId = completed.id,
            durationSeconds = completed.durationSeconds,
            distanceMeters = completed.distanceMeters
        )
        stopService(startId)
    }

    private fun discardWorkout(receiver: ResultReceiver?, startId: Int) {
        val repository = workoutRepository()
        val workout = repository.getActiveWorkout()
        if (workout == null) {
            sendResult(receiver, STATUS_NO_ACTIVE_WORKOUT)
            stopService(startId)
            return
        }

        tracking = false
        stopLocationUpdates()
        val deleted = repository.delete(workout.id)
        activeWorkoutId = null
        workoutEngine = null
        if (deleted) WorkoutTrackingEvents.publishStateChanged()
        sendResult(
            receiver,
            if (deleted) STATUS_DISCARDED else STATUS_NO_ACTIVE_WORKOUT,
            workoutId = if (deleted) workout.id else null
        )
        stopService(startId)
    }

    private fun processGpsLocation(location: Location) {
        if (!tracking) return
        if (!isGpsProviderEnabled()) {
            pauseIfLocationUnavailable(WorkoutStartBlocker.LOCATION_SERVICES_DISABLED)
            return
        }
        if (!hasFineLocationPermission()) {
            pauseIfLocationUnavailable(WorkoutStartBlocker.LOCATION_PERMISSION_REQUIRED)
            return
        }

        val sample = location.toGpsSample()
        val decision = workoutEngine?.process(
            sample = sample,
            currentTimeMillis = System.currentTimeMillis(),
            currentElapsedRealtimeMillis = SystemClock.elapsedRealtime()
        ) ?: return
        if (!decision.persistable) {
            Log.w(TAG, "Rejected a GPS sample that could not be represented safely: ${decision.rejectionReason}")
            return
        }

        val workoutId = activeWorkoutId ?: return
        val entity = WorkoutLocationEntity(
            id = 0L,
            workoutId = workoutId,
            sequenceNumber = 0,
            latitude = sample.latitude,
            longitude = sample.longitude,
            altitude = sample.altitudeMeters
                ?.takeIf { it.isFinite() && it >= MIN_STORED_ALTITUDE_METERS },
            accuracy = sample.accuracyMeters,
            speed = sample.speedMetersPerSecond?.takeIf { it.isFinite() && it >= 0.0 },
            recordedAt = sample.recordedAtMillis,
            distanceEligible = decision.distanceEligible,
            rejectionReason = decision.rejectionReason?.wireValue
        )

        try {
            executionRepository().recordLocation(
                workoutId = workoutId,
                location = entity,
                distanceDeltaMeters = decision.distanceDeltaMeters
            )
            WorkoutTrackingEvents.publishStateChanged()
        } catch (error: Exception) {
            Log.e(TAG, "GPS sample persistence failed; pausing to avoid tracking unrecorded movement.", error)
            pauseAfterPersistenceFailure()
        }
    }

    private fun Location.toGpsSample(): GpsLocationSample {
        @Suppress("DEPRECATION")
        val fromMockProvider = isFromMockProvider
        return GpsLocationSample(
            latitude = latitude,
            longitude = longitude,
            accuracyMeters = if (hasAccuracy()) accuracy.toDouble() else Double.NaN,
            recordedAtMillis = time,
            elapsedRealtimeMillis = elapsedRealtimeNanos / NANOS_PER_MILLISECOND,
            altitudeMeters = if (hasAltitude()) altitude else null,
            speedMetersPerSecond = if (hasSpeed()) speed.toDouble() else null,
            isMock = fromMockProvider
        )
    }

    private fun requestGpsUpdates() {
        check(hasFineLocationPermission()) { "Precise location permission is no longer granted." }
        check(isGpsProviderEnabled()) { "GPS location services are disabled." }
        locationManager.requestLocationUpdates(
            LocationManager.GPS_PROVIDER,
            GPS_UPDATE_INTERVAL_MILLIS,
            GPS_MINIMUM_DISTANCE_METERS,
            this,
            workerThread.looper
        )
        locationUpdatesRegistered = true
    }

    private fun stopLocationUpdates() {
        tracking = false
        if (!locationUpdatesRegistered) return
        try {
            locationManager.removeUpdates(this)
        } catch (error: SecurityException) {
            Log.w(TAG, "Location permission was revoked while removing GPS updates.", error)
        } finally {
            locationUpdatesRegistered = false
        }
    }

    private fun pauseIfLocationUnavailable(blocker: WorkoutStartBlocker) {
        if (!tracking) return
        val workoutId = activeWorkoutId ?: return
        tracking = false
        stopLocationUpdates()
        workoutEngine?.resetLocationBaseline()
        updateNotification(
            if (blocker == WorkoutStartBlocker.LOCATION_SERVICES_DISABLED) {
                getString(R.string.workout_notification_gps_disabled)
            } else {
                getString(R.string.workout_notification_permission_lost)
            }
        )
        try {
            val current = workoutRepository().getActiveWorkout()
            if (current?.id == workoutId && current.status == WorkoutStatus.IN_PROGRESS) {
                val paused = workoutRepository().pauseWorkout(
                    workoutId = workoutId,
                    pausedAt = System.currentTimeMillis(),
                    endElapsedRealtimeMs = SystemClock.elapsedRealtime()
                )
                WorkoutTrackingEvents.publishStateChanged()
                Log.w(TAG, "Workout $workoutId paused: ${blocker.status}; duration=${paused.durationSeconds}s")
            }
        } catch (error: Exception) {
            Log.e(TAG, "Could not persist a safe pause after GPS became unavailable.", error)
        }
    }

    private fun pauseAfterPersistenceFailure() {
        val workoutId = activeWorkoutId ?: return
        tracking = false
        stopLocationUpdates()
        workoutEngine?.resetLocationBaseline()
        updateNotification(getString(R.string.workout_notification_storage_error))
        try {
            val current = workoutRepository().getActiveWorkout()
            if (current?.id == workoutId && current.status == WorkoutStatus.IN_PROGRESS) {
                val paused = workoutRepository().pauseWorkout(
                    workoutId = workoutId,
                    pausedAt = System.currentTimeMillis(),
                    endElapsedRealtimeMs = SystemClock.elapsedRealtime()
                )
                WorkoutTrackingEvents.publishStateChanged()
                Log.w(TAG, "Workout $workoutId paused after a storage error at ${paused.durationSeconds}s")
            }
        } catch (error: Exception) {
            Log.e(TAG, "Could not persist the pause after a GPS storage failure.", error)
        }
    }

    private fun startBlocker(): WorkoutStartBlocker? {
        val access = when {
            hasFineLocationPermission() -> LocationAccessLevel.PRECISE
            hasCoarseLocationPermission() -> LocationAccessLevel.APPROXIMATE_ONLY
            else -> LocationAccessLevel.DENIED
        }
        val notificationsGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return WorkoutPermissionSnapshot(
            locationAccess = access,
            locationServicesEnabled = isGpsProviderEnabled(),
            notificationsGranted = notificationsGranted
        ).startBlocker()
    }

    private fun ensureForeground() {
        if (foregroundStarted) return
        createNotificationChannel()
        val notification = buildNotification(getString(R.string.workout_notification_starting))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        foregroundStarted = true
    }

    private fun updateNotification(content: String) {
        if (!foregroundStarted) return
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.notify(NOTIFICATION_ID, buildNotification(content))
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            getString(R.string.workout_notification_channel),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.workout_notification_channel_description)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(content: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            NOTIFICATION_REQUEST_CODE,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(getString(R.string.workout_notification_title))
            .setContentText(content)
            .setContentIntent(contentIntent)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun stopService(startId: Int) {
        stopLocationUpdates()
        if (foregroundStarted) {
            mainHandler.post {
                if (stopSelfResult(startId)) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    foregroundStarted = false
                }
            }
        } else {
            stopSelfResult(startId)
        }
    }

    private fun workoutRepository(): WorkoutRepository = WorkoutRepository(serviceDatabase())

    private fun executionRepository(): WorkoutExecutionRepository =
        WorkoutExecutionRepository(serviceDatabase())

    private fun serviceDatabase(): FitnessDatabase =
        databaseProvider?.invoke(applicationContext) ?: FitnessDatabase.getInstance(applicationContext)

    private fun currentBootCount(): Int? = try {
        Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1).takeIf { it >= 0 }
    } catch (_: Exception) {
        null
    }

    private fun isGpsProviderEnabled(): Boolean = try {
        locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
    } catch (_: Exception) {
        false
    }

    private fun hasFineLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasCoarseLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun sendResult(
        receiver: ResultReceiver?,
        status: String,
        workoutId: String? = null,
        durationSeconds: Long? = null,
        distanceMeters: Double? = null,
        errorCode: String? = null
    ) {
        val result = Bundle().putValue(RESULT_STATUS, status)
        workoutId?.let { result.putString(RESULT_WORKOUT_ID, it) }
        durationSeconds?.let { result.putLong(RESULT_DURATION_SECONDS, it) }
        distanceMeters?.let { result.putDouble(RESULT_DISTANCE_METERS, it) }
        errorCode?.let { result.putString(RESULT_ERROR_CODE, it) }
        receiver?.send(Activity.RESULT_OK, result)
    }

    private fun resultReceiverFrom(intent: Intent): ResultReceiver? {
        @Suppress("DEPRECATION")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_RECEIVER, ResultReceiver::class.java)
        } else {
            intent.getParcelableExtra(EXTRA_RESULT_RECEIVER)
        }
    }

    private fun Bundle.putValue(key: String, value: String): Bundle = apply { putString(key, value) }

    companion object {
        /** Instrumentation-only seam; production always uses the app's singleton Room database. */
        @Volatile
        internal var databaseProvider: ((Context) -> FitnessDatabase)? = null

        const val ACTION_START = "com.rcfitness.app.workout.START"
        const val ACTION_PAUSE = "com.rcfitness.app.workout.PAUSE"
        const val ACTION_RESUME = "com.rcfitness.app.workout.RESUME"
        const val ACTION_FINISH = "com.rcfitness.app.workout.FINISH"
        const val ACTION_DISCARD = "com.rcfitness.app.workout.DISCARD"

        const val EXTRA_ACTIVITY_TYPE = "com.rcfitness.app.workout.ACTIVITY_TYPE"
        const val EXTRA_RESULT_RECEIVER = "com.rcfitness.app.workout.RESULT_RECEIVER"
        const val RESULT_STATUS = "status"
        const val RESULT_WORKOUT_ID = "workoutId"
        const val RESULT_DURATION_SECONDS = "durationSeconds"
        const val RESULT_DISTANCE_METERS = "distanceMeters"
        const val RESULT_ERROR_CODE = "code"

        const val STATUS_STARTED = "started"
        const val STATUS_PAUSED = "paused"
        const val STATUS_RESUMED = "resumed"
        const val STATUS_FINISHED = "finished"
        const val STATUS_DISCARDED = "discarded"
        const val STATUS_NO_ACTIVE_WORKOUT = "noActiveWorkout"
        const val STATUS_ACTIVE_WORKOUT_EXISTS = "activeWorkoutExists"
        const val STATUS_ALREADY_TRACKING = "alreadyTracking"
        const val STATUS_WORKOUT_NOT_PAUSED = "workoutNotPaused"
        const val STATUS_LOCATION_SERVICES_DISABLED = "locationServicesDisabled"
        const val STATUS_SERVICE_ERROR = "serviceError"

        private const val TAG = "WorkoutForegroundService"
        private const val WORKER_THREAD_NAME = "WorkoutGpsAndRoom"
        private const val NOTIFICATION_CHANNEL_ID = "active_workout_tracking"
        private const val NOTIFICATION_ID = 41
        private const val NOTIFICATION_REQUEST_CODE = 42
        private const val GPS_UPDATE_INTERVAL_MILLIS = 1_000L
        private const val GPS_MINIMUM_DISTANCE_METERS = 0f
        private const val NANOS_PER_MILLISECOND = 1_000_000L
        private const val MIN_STORED_ALTITUDE_METERS = -1_000.0

        private const val ERROR_FOREGROUND_START = "foreground_start_failed"
        private const val ERROR_GPS_SUBSCRIPTION = "gps_subscription_failed"
        private const val ERROR_INVALID_ACTIVITY = "invalid_activity_type"
        private const val ERROR_UNKNOWN_ACTION = "unknown_action"
        private const val ERROR_WORKOUT_COMMAND = "workout_command_failed"
    }
}
