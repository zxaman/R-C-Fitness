package com.rcfitness.app.data.converters

import androidx.room.TypeConverter
import com.rcfitness.app.data.model.ActivityType
import com.rcfitness.app.data.model.DistanceUnit
import com.rcfitness.app.data.model.MapProvider
import com.rcfitness.app.data.model.SpeedUnit
import com.rcfitness.app.data.model.ThemePreference
import com.rcfitness.app.data.model.WorkoutStatus

class DatabaseConverters {
    @TypeConverter
    fun activityTypeToStorage(value: ActivityType): String = value.wireValue

    @TypeConverter
    fun activityTypeFromStorage(value: String): ActivityType = ActivityType.fromWireValue(value)

    @TypeConverter
    fun workoutStatusToStorage(value: WorkoutStatus): String = value.wireValue

    @TypeConverter
    fun workoutStatusFromStorage(value: String): WorkoutStatus = WorkoutStatus.fromWireValue(value)

    @TypeConverter
    fun distanceUnitToStorage(value: DistanceUnit): String = value.wireValue

    @TypeConverter
    fun distanceUnitFromStorage(value: String): DistanceUnit = DistanceUnit.fromWireValue(value)

    @TypeConverter
    fun speedUnitToStorage(value: SpeedUnit): String = value.wireValue

    @TypeConverter
    fun speedUnitFromStorage(value: String): SpeedUnit = SpeedUnit.fromWireValue(value)

    @TypeConverter
    fun themePreferenceToStorage(value: ThemePreference): String = value.wireValue

    @TypeConverter
    fun themePreferenceFromStorage(value: String): ThemePreference = ThemePreference.fromWireValue(value)

    @TypeConverter
    fun mapProviderToStorage(value: MapProvider): String = value.wireValue

    @TypeConverter
    fun mapProviderFromStorage(value: String): MapProvider = MapProvider.fromWireValue(value)
}
