package com.rcfitness.app.data.model

data class NativeAppSettings(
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
        fun defaults(nowMs: Long): NativeAppSettings = NativeAppSettings(
            distanceUnit = DistanceUnit.KILOMETERS,
            speedUnit = SpeedUnit.KILOMETERS_PER_HOUR,
            theme = ThemePreference.SYSTEM,
            audioFeedbackEnabled = false,
            defaultActivity = ActivityType.RUNNING,
            mapProvider = MapProvider.OSM,
            mapStyleId = null,
            bodyMassKg = null,
            updatedAt = nowMs
        )
    }
}
