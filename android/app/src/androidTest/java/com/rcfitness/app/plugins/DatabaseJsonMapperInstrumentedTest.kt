package com.rcfitness.app.plugins

import com.getcapacitor.JSObject
import com.rcfitness.app.data.model.ActivityType
import com.rcfitness.app.data.model.DistanceUnit
import com.rcfitness.app.data.model.MapProvider
import com.rcfitness.app.data.model.SpeedUnit
import com.rcfitness.app.data.model.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseJsonMapperInstrumentedTest {
    @Test
    fun settingsJsonRoundTripsEveryPersistedPreferenceAndNullableValue() {
        val payload = JSObject()
            .put("distanceUnit", "miles")
            .put("speedUnit", "miles-per-hour")
            .put("theme", "dark")
            .put("audioFeedbackEnabled", true)
            .put("defaultActivity", "cycling")
            .put("mapProvider", "maptiler")
            .put("mapStyleId", "outdoors-v2")
            .put("bodyMassKg", 68.5)
            .put("updatedAt", 1L)

        val mapped = DatabaseJsonMapper.settingsFromJson(payload)
        assertEquals(DistanceUnit.MILES, mapped.distanceUnit)
        assertEquals(SpeedUnit.MILES_PER_HOUR, mapped.speedUnit)
        assertEquals(ThemePreference.DARK, mapped.theme)
        assertTrue(mapped.audioFeedbackEnabled)
        assertEquals(ActivityType.CYCLING, mapped.defaultActivity)
        assertEquals(MapProvider.MAPTILER, mapped.mapProvider)
        assertEquals("outdoors-v2", mapped.mapStyleId)
        assertEquals(68.5, mapped.bodyMassKg!!, 0.0)

        val json = DatabaseJsonMapper.settingsToJson(mapped.copy(updatedAt = 123L))
        assertEquals("miles", json.getString("distanceUnit"))
        assertEquals("maptiler", json.getString("mapProvider"))
        assertEquals(68.5, json.getDouble("bodyMassKg"), 0.0)
        assertEquals(123L, json.getLong("updatedAt"))

        val nullable = DatabaseJsonMapper.settingsToJson(mapped.copy(mapStyleId = null, bodyMassKg = null))
        assertTrue(nullable.isNull("mapStyleId"))
        assertTrue(nullable.isNull("bodyMassKg"))
    }

    @Test
    fun unsupportedEnumValuesAreRejectedAtTheNativeBridge() {
        val payload = JSObject()
            .put("distanceUnit", "nautical-miles")
            .put("speedUnit", "kilometers-per-hour")
            .put("theme", "system")
            .put("audioFeedbackEnabled", false)
            .put("defaultActivity", "running")
            .put("mapProvider", "osm")
            .put("mapStyleId", org.json.JSONObject.NULL)
            .put("bodyMassKg", org.json.JSONObject.NULL)

        assertThrows(IllegalArgumentException::class.java) {
            DatabaseJsonMapper.settingsFromJson(payload)
        }
    }
}
