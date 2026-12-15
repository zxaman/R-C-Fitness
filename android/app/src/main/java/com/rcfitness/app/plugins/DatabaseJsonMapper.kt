package com.rcfitness.app.plugins

import com.getcapacitor.JSObject
import com.rcfitness.app.data.entities.WorkoutEntity
import com.rcfitness.app.data.model.ActivityType
import com.rcfitness.app.data.model.DistanceUnit
import com.rcfitness.app.data.model.MapProvider
import com.rcfitness.app.data.model.NativeAppSettings
import com.rcfitness.app.data.model.SpeedUnit
import com.rcfitness.app.data.model.ThemePreference
import org.json.JSONObject

/** Explicit, versionable JSON mapping for the Capacitor boundary. */
internal object DatabaseJsonMapper {
    fun settingsFromJson(json: JSObject): NativeAppSettings {
        val distanceUnit = DistanceUnit.fromWireValue(requiredString(json, "distanceUnit"))
        val speedUnit = SpeedUnit.fromWireValue(requiredString(json, "speedUnit"))
        val theme = ThemePreference.fromWireValue(requiredString(json, "theme"))
        val defaultActivity = ActivityType.fromWireValue(requiredString(json, "defaultActivity"))
        val mapProvider = MapProvider.fromWireValue(requiredString(json, "mapProvider"))
        val audioFeedbackEnabled = json.getBool("audioFeedbackEnabled")
            ?: throw IllegalArgumentException("Audio feedback preference is required.")

        val mapStyleId = when (val value = json.opt("mapStyleId")) {
            null, JSONObject.NULL -> null
            is String -> value.trim().takeIf(String::isNotEmpty)
            else -> throw IllegalArgumentException("Map style id must be text or null.")
        }
        val bodyMassKg = when (val value = json.opt("bodyMassKg")) {
            null, JSONObject.NULL -> null
            is Number -> value.toDouble()
            else -> throw IllegalArgumentException("Body mass must be a number or null.")
        }

        return NativeAppSettings(
            distanceUnit = distanceUnit,
            speedUnit = speedUnit,
            theme = theme,
            audioFeedbackEnabled = audioFeedbackEnabled,
            defaultActivity = defaultActivity,
            mapProvider = mapProvider,
            mapStyleId = mapStyleId,
            bodyMassKg = bodyMassKg,
            // The repository stamps the authoritative native update time.
            updatedAt = 0
        )
    }

    fun settingsToJson(settings: NativeAppSettings): JSObject = JSObject()
        .put("distanceUnit", settings.distanceUnit.wireValue)
        .put("speedUnit", settings.speedUnit.wireValue)
        .put("theme", settings.theme.wireValue)
        .put("audioFeedbackEnabled", settings.audioFeedbackEnabled)
        .put("defaultActivity", settings.defaultActivity.wireValue)
        .put("mapProvider", settings.mapProvider.wireValue)
        .put("mapStyleId", settings.mapStyleId ?: JSONObject.NULL)
        .put("bodyMassKg", settings.bodyMassKg ?: JSONObject.NULL)
        .put("updatedAt", settings.updatedAt)

    fun workoutToJson(workout: WorkoutEntity): JSObject = JSObject()
        .put("id", workout.id)
        .put("activityType", workout.activityType.wireValue)
        .put("startTime", workout.startTime)
        .put("endTime", workout.endTime ?: JSONObject.NULL)
        .put("durationSeconds", workout.durationSeconds)
        .put("distanceMeters", workout.distanceMeters)
        .put("status", workout.status.wireValue)

    private fun requiredString(json: JSObject, field: String): String =
        json.getString(field)?.takeIf(String::isNotBlank)
            ?: throw IllegalArgumentException("$field is required.")
}
