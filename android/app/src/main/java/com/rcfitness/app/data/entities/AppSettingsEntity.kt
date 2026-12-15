package com.rcfitness.app.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.rcfitness.app.data.model.ActivityType
import com.rcfitness.app.data.model.DistanceUnit
import com.rcfitness.app.data.model.MapProvider
import com.rcfitness.app.data.model.NativeAppSettings
import com.rcfitness.app.data.model.SpeedUnit
import com.rcfitness.app.data.model.ThemePreference

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val distanceUnit: DistanceUnit,
    val speedUnit: SpeedUnit,
    val theme: ThemePreference,
    val audioFeedbackEnabled: Boolean,
    val defaultActivity: ActivityType,
    val mapProvider: MapProvider,
    val mapStyleId: String?,
    val bodyMassKg: Double?,
    val updatedAt: Long
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}

fun AppSettingsEntity.toModel(): NativeAppSettings = NativeAppSettings(
    distanceUnit = distanceUnit,
    speedUnit = speedUnit,
    theme = theme,
    audioFeedbackEnabled = audioFeedbackEnabled,
    defaultActivity = defaultActivity,
    mapProvider = mapProvider,
    mapStyleId = mapStyleId,
    bodyMassKg = bodyMassKg,
    updatedAt = updatedAt
)

fun NativeAppSettings.toEntity(): AppSettingsEntity = AppSettingsEntity(
    distanceUnit = distanceUnit,
    speedUnit = speedUnit,
    theme = theme,
    audioFeedbackEnabled = audioFeedbackEnabled,
    defaultActivity = defaultActivity,
    mapProvider = mapProvider,
    mapStyleId = mapStyleId,
    bodyMassKg = bodyMassKg,
    updatedAt = updatedAt
)
