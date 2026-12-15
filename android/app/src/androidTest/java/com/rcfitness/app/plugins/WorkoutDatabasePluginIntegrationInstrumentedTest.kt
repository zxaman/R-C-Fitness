package com.rcfitness.app.plugins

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
class WorkoutDatabasePluginIntegrationInstrumentedTest {
    @Test
    fun mainActivityRegistersPluginAndBridgeCallsPersistSettingsAndReturnRecentRows() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = FitnessDatabase.configureBuilder(
            Room.inMemoryDatabaseBuilder(context, FitnessDatabase::class.java)
        )
            .allowMainThreadQueries()
            .build()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        val messageHandlerRef = AtomicReference<CapturingMessageHandler?>(null)

        try {
            scenario.onActivity { activity ->
                val bridge = activity.bridge
                val handle = bridge.getPlugin(PLUGIN_ID)
                assertNotNull("MainActivity must register WorkoutDatabase", handle)
                assertEquals(WorkoutDatabasePlugin::class.java, handle!!.pluginClass)
                val registeredMethods = handle.methods.map { it.name }.toSet()
                assertTrue(
                    "Missing app-specific Capacitor methods: ${APPLICATION_METHODS - registeredMethods}",
                    registeredMethods.containsAll(APPLICATION_METHODS)
                )

                (handle.instance as WorkoutDatabasePlugin).databaseProvider = { database }
                val messageHandler = CapturingMessageHandler(bridge)
                messageHandlerRef.set(messageHandler)
                bridge.callPluginMethod(
                    PLUGIN_ID,
                    "saveSettings",
                    PluginCall(
                        messageHandler,
                        PLUGIN_ID,
                        "save-settings-callback",
                        "saveSettings",
                        settingsRequest()
                    )
                )
            }

            val messageHandler = requireNotNull(messageHandlerRef.get())
            val saveResponse = messageHandler.await("save-settings-callback")
            assertNull(saveResponse.error)
            val savedSettings = JSONObject(saveResponse.success!!.toString()).getJSONObject("settings")
            assertEquals("miles", savedSettings.getString("distanceUnit"))
            assertEquals("dark", savedSettings.getString("theme"))
            assertEquals("maptiler", savedSettings.getString("mapProvider"))
            assertEquals(68.5, savedSettings.getDouble("bodyMassKg"), 0.0)

            scenario.onActivity { activity ->
                activity.bridge.callPluginMethod(
                    PLUGIN_ID,
                    "getSettings",
                    PluginCall(
                        messageHandler,
                        PLUGIN_ID,
                        "get-settings-callback",
                        "getSettings",
                        JSObject()
                    )
                )
            }
            val readResponse = messageHandler.await("get-settings-callback")
            assertNull(readResponse.error)
            val readSettings = JSONObject(readResponse.success!!.toString()).getJSONObject("settings")
            assertEquals("miles", readSettings.getString("distanceUnit"))
            assertEquals("dark", readSettings.getString("theme"))
            assertEquals("outdoors-v2", readSettings.getString("mapStyleId"))

            scenario.onActivity { activity ->
                activity.bridge.callPluginMethod(
                    PLUGIN_ID,
                    "getRecentWorkouts",
                    PluginCall(
                        messageHandler,
                        PLUGIN_ID,
                        "recent-workouts-callback",
                        "getRecentWorkouts",
                        JSObject().put("limit", 3)
                    )
                )
            }
            val workoutsResponse = messageHandler.await("recent-workouts-callback")
            assertNull(workoutsResponse.error)
            assertEquals(
                0,
                JSONObject(workoutsResponse.success!!.toString()).getJSONArray("workouts").length()
            )
        } finally {
            scenario.close()
            database.close()
        }
    }

    private fun settingsRequest(): JSObject = JSObject().put(
        "settings",
        JSObject()
            .put("distanceUnit", "miles")
            .put("speedUnit", "miles-per-hour")
            .put("theme", "dark")
            .put("audioFeedbackEnabled", true)
            .put("defaultActivity", "cycling")
            .put("mapProvider", "maptiler")
            .put("mapStyleId", "outdoors-v2")
            .put("bodyMassKg", 68.5)
    )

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
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(RESPONSE_TIMEOUT_SECONDS)
            while (true) {
                val remaining = deadline - System.nanoTime()
                assertTrue("Timed out waiting for Capacitor callback $callbackId", remaining > 0)
                val response = responses.poll(remaining, TimeUnit.NANOSECONDS)
                    ?: throw AssertionError("Timed out waiting for Capacitor callback $callbackId")
                if (response.callbackId == callbackId) return response
            }
        }
    }

    private data class CapturedResponse(
        val callbackId: String,
        val success: PluginResult?,
        val error: PluginResult?
    )

    private companion object {
        const val PLUGIN_ID = "WorkoutDatabase"
        const val RESPONSE_TIMEOUT_SECONDS = 10L
        val APPLICATION_METHODS = setOf("getRecentWorkouts", "getSettings", "saveSettings")
    }
}
