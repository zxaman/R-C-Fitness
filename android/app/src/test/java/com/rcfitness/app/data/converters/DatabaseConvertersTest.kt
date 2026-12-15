package com.rcfitness.app.data.converters

import com.rcfitness.app.data.model.ActivityType
import com.rcfitness.app.data.model.DistanceUnit
import com.rcfitness.app.data.model.MapProvider
import com.rcfitness.app.data.model.SpeedUnit
import com.rcfitness.app.data.model.ThemePreference
import com.rcfitness.app.data.model.WorkoutStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DatabaseConvertersTest {
    private val converters = DatabaseConverters()

    @Test
    fun everyPersistedEnumRoundTripsItsStableWireValue() {
        ActivityType.values().forEach { value ->
            assertEquals(value, converters.activityTypeFromStorage(converters.activityTypeToStorage(value)))
        }
        WorkoutStatus.values().forEach { value ->
            assertEquals(value, converters.workoutStatusFromStorage(converters.workoutStatusToStorage(value)))
        }
        DistanceUnit.values().forEach { value ->
            assertEquals(value, converters.distanceUnitFromStorage(converters.distanceUnitToStorage(value)))
        }
        SpeedUnit.values().forEach { value ->
            assertEquals(value, converters.speedUnitFromStorage(converters.speedUnitToStorage(value)))
        }
        ThemePreference.values().forEach { value ->
            assertEquals(value, converters.themePreferenceFromStorage(converters.themePreferenceToStorage(value)))
        }
        MapProvider.values().forEach { value ->
            assertEquals(value, converters.mapProviderFromStorage(converters.mapProviderToStorage(value)))
        }
    }

    @Test
    fun unsupportedStoredEnumValuesFailInsteadOfSilentlyDefaulting() {
        assertThrows(IllegalArgumentException::class.java) {
            converters.activityTypeFromStorage("flying")
        }
        assertThrows(IllegalArgumentException::class.java) {
            converters.themePreferenceFromStorage("automatic")
        }
    }
}
