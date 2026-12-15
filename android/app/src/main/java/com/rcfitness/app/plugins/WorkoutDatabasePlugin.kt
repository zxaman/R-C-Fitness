package com.rcfitness.app.plugins

import com.getcapacitor.JSArray
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import com.rcfitness.app.data.FitnessDatabase
import com.rcfitness.app.data.repository.SettingsRepository
import com.rcfitness.app.data.repository.WorkoutRepository
import java.util.concurrent.Executors

/** Capacitor bridge for Room-backed dashboard queries and app preferences. */
@CapacitorPlugin(name = "WorkoutDatabase")
class WorkoutDatabasePlugin : Plugin() {
    private val databaseExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "RoomDatabaseBridge").apply { isDaemon = true }
    }

    @PluginMethod
    fun getRecentWorkouts(call: PluginCall) {
        val limit = call.getInt("limit") ?: DEFAULT_RECENT_LIMIT
        if (limit !in 1..WorkoutRepository.MAX_RECENT_LIMIT) {
            call.reject("Workout limit must be between 1 and ${WorkoutRepository.MAX_RECENT_LIMIT}.", "INVALID_ARGUMENT")
            return
        }

        execute(call) {
            val database = FitnessDatabase.getInstance(getContext())
            val workouts = WorkoutRepository(database).getRecent(limit)
            val rows = JSArray()
            workouts.forEach { rows.put(DatabaseJsonMapper.workoutToJson(it)) }
            JSObject().put("workouts", rows)
        }
    }

    @PluginMethod
    fun getSettings(call: PluginCall) {
        execute(call) {
            val database = FitnessDatabase.getInstance(getContext())
            val settings = SettingsRepository(database).getOrCreateDefaults()
            JSObject().put("settings", DatabaseJsonMapper.settingsToJson(settings))
        }
    }

    @PluginMethod
    fun saveSettings(call: PluginCall) {
        val settingsJson = call.getObject("settings")
        if (settingsJson == null) {
            call.reject("Settings payload is required.", "INVALID_ARGUMENT")
            return
        }

        execute(call) {
            val input = DatabaseJsonMapper.settingsFromJson(settingsJson)
            val database = FitnessDatabase.getInstance(getContext())
            val saved = SettingsRepository(database).save(input)
            JSObject().put("settings", DatabaseJsonMapper.settingsToJson(saved))
        }
    }

    private fun execute(call: PluginCall, action: () -> JSObject) {
        databaseExecutor.execute {
            try {
                call.resolve(action())
            } catch (error: IllegalArgumentException) {
                call.reject(error.message ?: "Invalid database request.", "INVALID_ARGUMENT")
            } catch (_: Exception) {
                // Avoid exposing SQL, file paths or preference values through the bridge.
                call.reject("The local database operation failed.", "DATABASE_ERROR")
            }
        }
    }

    companion object {
        private const val DEFAULT_RECENT_LIMIT = 3
    }
}
