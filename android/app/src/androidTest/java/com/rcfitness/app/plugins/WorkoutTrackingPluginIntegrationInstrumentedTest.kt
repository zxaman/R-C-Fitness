package com.rcfitness.app.plugins

import android.os.SystemClock
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.getcapacitor.Bridge
import com.getcapacitor.JSObject
import com.getcapacitor.MessageHandler
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginResult
import com.rcfitness.app.MainActivity
import com.rcfitness.app.data.FitnessDatabase
import com.rcfitness.app.data.entities.WorkoutEntity
import com.rcfitness.app.data.entities.WorkoutLocationEntity
import com.rcfitness.app.data.entities.WorkoutSegmentEntity
import com.rcfitness.app.data.model.ActivityType
import com.rcfitness.app.data.model.WorkoutStatus
import com.rcfitness.app.data.repository.WorkoutExecutionRepository
import com.rcfitness.app.data.repository.WorkoutRepository
import com.rcfitness.app.workout.WorkoutTrackingEvents
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkoutTrackingPluginIntegrationInstrumentedTest {
    @Test
    fun mainActivityRegistersTrackingCommandsAndReturnsPermissionAndEmptySessionState() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = memoryDatabase(context)
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        val handlerRef = AtomicReference<CapturingMessageHandler?>(null)

        try {
            scenario.onActivity { activity ->
                val bridge = activity.bridge
                val handle = bridge.getPlugin(PLUGIN_ID)
                assertTrue("MainActivity must register WorkoutTracking", handle != null)
                val registeredMethods = handle!!.methods.map { it.name }.toSet()
                assertTrue(
                    "Missing tracking methods: ${TRACKING_METHODS - registeredMethods}",
                    registeredMethods.containsAll(TRACKING_METHODS)
                )
                (handle.instance as WorkoutTrackingPlugin).databaseProvider = { database }

                val messageHandler = CapturingMessageHandler(bridge)
                handlerRef.set(messageHandler)
                bridge.callPluginMethod(
                    PLUGIN_ID,
                    "getPermissionStatus",
                    PluginCall(
                        messageHandler,
                        PLUGIN_ID,
                        PERMISSION_CALLBACK_ID,
                        "getPermissionStatus",
                        JSObject()
                    )
                )
            }

            val messageHandler = requireNotNull(handlerRef.get())
            val permissionResponse = messageHandler.await(PERMISSION_CALLBACK_ID)
            assertNull(permissionResponse.error)
            val permissionState = JSONObject(permissionResponse.success!!.toString())
            assertTrue(permissionState.getString("locationAccess") in setOf("precise", "approximate", "denied"))
            assertTrue(permissionState.has("locationServicesEnabled"))
            assertTrue(
                permissionState.getString("notificationPermission") in
                    setOf("granted", "denied", "notRequired")
            )

            scenario.onActivity { activity ->
                activity.bridge.callPluginMethod(
                    PLUGIN_ID,
                    "getActiveWorkoutState",
                    PluginCall(
                        messageHandler,
                        PLUGIN_ID,
                        EMPTY_STATE_CALLBACK_ID,
                        "getActiveWorkoutState",
                        JSObject()
                    )
                )
            }
            val emptyStateResponse = messageHandler.await(EMPTY_STATE_CALLBACK_ID)
            assertNull(emptyStateResponse.error)
            assertTrue(JSONObject(emptyStateResponse.success!!.toString()).isNull("workout"))
        } finally {
            scenario.close()
            database.close()
        }
    }

    @Test
    fun persistedSessionQueryReturnsRoomMetricsAndEventOnlyInvalidatesTheSnapshot() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = memoryDatabase(context)
        val now = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val segmentStartElapsed = (nowElapsed - 1_000L).coerceAtLeast(0L)
        val workout = WorkoutEntity(
            id = "persisted-native-workout",
            activityType = ActivityType.CYCLING,
            startTime = now - (nowElapsed - segmentStartElapsed),
            endTime = null,
            durationSeconds = 0L,
            movingDurationSeconds = 0L,
            distanceMeters = 0.0,
            averageSpeed = 0.0,
            maximumSpeed = 0.0,
            averagePaceSecondsPerKm = null,
            calories = null,
            status = WorkoutStatus.IN_PROGRESS,
            timeZoneId = "UTC",
            lastHeartbeatAt = now,
            bootCount = null,
            bodyMassKgSnapshot = null,
            createdAt = now,
            updatedAt = now
        )
        WorkoutRepository(database).startWorkout(
            workout,
            WorkoutSegmentEntity(
                workoutId = workout.id,
                startedAt = workout.startTime,
                endedAt = null,
                startElapsedRealtimeMs = segmentStartElapsed,
                endElapsedRealtimeMs = null,
                bootCount = null
            )
        )
        WorkoutExecutionRepository(database).recordLocation(
            workoutId = workout.id,
            location = WorkoutLocationEntity(
                id = 0L,
                workoutId = workout.id,
                sequenceNumber = 0,
                latitude = 18.5204,
                longitude = 73.8567,
                altitude = null,
                accuracy = 7.0,
                speed = 4.2,
                recordedAt = now,
                distanceEligible = true,
                rejectionReason = null
            ),
            distanceDeltaMeters = 123.0
        )

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        val handlerRef = AtomicReference<CapturingMessageHandler?>(null)
        try {
            scenario.onActivity { activity ->
                val bridge = activity.bridge
                val handle = bridge.getPlugin(PLUGIN_ID)
                assertNotNull(handle)
                (handle!!.instance as WorkoutTrackingPlugin).databaseProvider = { database }
                val messageHandler = CapturingMessageHandler(bridge)
                handlerRef.set(messageHandler)

                bridge.callPluginMethod(
                    PLUGIN_ID,
                    "getActiveWorkoutState",
                    PluginCall(
                        messageHandler,
                        PLUGIN_ID,
                        ACTIVE_STATE_CALLBACK_ID,
                        "getActiveWorkoutState",
                        JSObject()
                    )
                )
                bridge.callPluginMethod(
                    PLUGIN_ID,
                    "addListener",
                    PluginCall(
                        messageHandler,
                        PLUGIN_ID,
                        EVENT_CALLBACK_ID,
                        "addListener",
                        JSObject().put("eventName", WorkoutTrackingPlugin.EVENT_WORKOUT_STATE_CHANGED)
                    )
                )
                WorkoutTrackingEvents.publishStateChanged()
            }

            val messageHandler = requireNotNull(handlerRef.get())
            val stateResponse = messageHandler.await(ACTIVE_STATE_CALLBACK_ID)
            assertNull(stateResponse.error)
            val snapshot = JSONObject(stateResponse.success!!.toString()).getJSONObject("workout")
            assertEquals(workout.id, snapshot.getString("id"))
            assertEquals("cycling", snapshot.getString("activityType"))
            assertEquals("in_progress", snapshot.getString("status"))
            assertTrue(snapshot.getLong("elapsedDurationMs") >= nowElapsed - segmentStartElapsed)
            assertEquals(123.0, snapshot.getDouble("distanceMeters"), 0.0)
            assertEquals(4.2, snapshot.getDouble("currentSpeedMetersPerSecond"), 0.0)
            assertEquals(7.0, snapshot.getDouble("accuracyMeters"), 0.0)
            assertTrue(
                snapshot.getString("gpsStatus") in setOf(
                    "permissionDenied", "approximateOnly", "servicesDisabled", "searching", "fix", "poorAccuracy", "lost"
                )
            )

            val eventResponse = messageHandler.await(EVENT_CALLBACK_ID)
            assertNull(eventResponse.error)
            assertTrue(JSONObject(eventResponse.success!!.toString()).getBoolean("changed"))
        } finally {
            scenario.close()
            database.close()
        }
    }

    private fun memoryDatabase(context: android.content.Context): FitnessDatabase =
        FitnessDatabase.configureBuilder(
            Room.inMemoryDatabaseBuilder(context, FitnessDatabase::class.java)
        )
            .allowMainThreadQueries()
            .build()

    private class CapturingMessageHandler(
        private val bridge: Bridge
    ) : MessageHandler(bridge, bridge.webView) {
        private val responses = LinkedBlockingQueue<CapturedResponse>()

        override fun sendResponseMessage(
            call: PluginCall,
            successResult: PluginResult?,
            errorResult: PluginResult?
        ) {
            responses.offer(CapturedResponse(call.callbackId, successResult, errorResult))
            call.release(bridge)
        }

        fun await(callbackId: String): CapturedResponse {
            val deferred = mutableListOf<CapturedResponse>()
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(RESPONSE_TIMEOUT_SECONDS)
            try {
                while (true) {
                    val remaining = deadline - System.nanoTime()
                    assertTrue("Timed out waiting for Capacitor callback $callbackId", remaining > 0)
                    val response = responses.poll(remaining, TimeUnit.NANOSECONDS)
                        ?: throw AssertionError("Timed out waiting for Capacitor callback $callbackId")
                    if (response.callbackId == callbackId) return response
                    deferred.add(response)
                }
            } finally {
                deferred.forEach { response -> responses.offer(response) }
            }
        }
    }

    private data class CapturedResponse(
        val callbackId: String,
        val success: PluginResult?,
        val error: PluginResult?
    )

    private companion object {
        const val PLUGIN_ID = "WorkoutTracking"
        const val PERMISSION_CALLBACK_ID = "workout-permission-status-callback"
        const val EMPTY_STATE_CALLBACK_ID = "empty-active-workout-state-callback"
        const val ACTIVE_STATE_CALLBACK_ID = "active-workout-state-callback"
        const val EVENT_CALLBACK_ID = "workout-state-event-callback"
        const val RESPONSE_TIMEOUT_SECONDS = 10L
        val TRACKING_METHODS = setOf(
            "getPermissionStatus",
            "getActiveWorkoutState",
            "startWorkout",
            "pauseWorkout",
            "resumeWorkout",
            "finishWorkout",
            "discardWorkout"
        )
    }
}
