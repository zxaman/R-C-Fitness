package com.rcfitness.app.plugins

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.getcapacitor.Bridge
import com.getcapacitor.JSObject
import com.getcapacitor.MessageHandler
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginResult
import com.rcfitness.app.MainActivity
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkoutTrackingPluginIntegrationInstrumentedTest {
    @Test
    fun mainActivityRegistersTrackingCommandsAndReturnsPermissionState() {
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

                val messageHandler = CapturingMessageHandler(bridge)
                handlerRef.set(messageHandler)
                bridge.callPluginMethod(
                    PLUGIN_ID,
                    "getPermissionStatus",
                    PluginCall(
                        messageHandler,
                        PLUGIN_ID,
                        CALLBACK_ID,
                        "getPermissionStatus",
                        JSObject()
                    )
                )
            }

            val response = requireNotNull(handlerRef.get()).await(CALLBACK_ID)
            assertNull(response.error)
            val permissionState = JSONObject(response.success!!.toString())
            assertTrue(permissionState.getString("locationAccess") in setOf("precise", "approximate", "denied"))
            assertTrue(permissionState.has("locationServicesEnabled"))
            assertTrue(
                permissionState.getString("notificationPermission") in
                    setOf("granted", "denied", "notRequired")
            )
        } finally {
            scenario.close()
        }
    }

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
            val response = responses.poll(RESPONSE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                ?: throw AssertionError("Timed out waiting for Capacitor callback $callbackId")
            assertEquals(callbackId, response.callbackId)
            return response
        }
    }

    private data class CapturedResponse(
        val callbackId: String,
        val success: PluginResult?,
        val error: PluginResult?
    )

    private companion object {
        const val PLUGIN_ID = "WorkoutTracking"
        const val CALLBACK_ID = "workout-permission-status-callback"
        const val RESPONSE_TIMEOUT_SECONDS = 10L
        val TRACKING_METHODS = setOf(
            "getPermissionStatus",
            "startWorkout",
            "pauseWorkout",
            "resumeWorkout",
            "finishWorkout",
            "discardWorkout"
        )
    }
}
