package com.rcfitness.app.data.model

enum class ActivityType(val wireValue: String) {
    RUNNING("running"),
    WALKING("walking"),
    CYCLING("cycling");

    companion object {
        fun fromWireValue(value: String): ActivityType =
            values().firstOrNull { it.wireValue == value }
                ?: throw IllegalArgumentException("Unsupported activity type.")
    }
}

enum class WorkoutStatus(val wireValue: String) {
    IN_PROGRESS("in_progress"),
    PAUSED("paused"),
    INTERRUPTED("interrupted"),
    COMPLETED("completed"),
    DISCARDED("discarded");

    companion object {
        fun fromWireValue(value: String): WorkoutStatus =
            values().firstOrNull { it.wireValue == value }
                ?: throw IllegalArgumentException("Unsupported workout status.")
    }
}

enum class DistanceUnit(val wireValue: String) {
    KILOMETERS("kilometers"),
    MILES("miles");

    companion object {
        fun fromWireValue(value: String): DistanceUnit =
            values().firstOrNull { it.wireValue == value }
                ?: throw IllegalArgumentException("Unsupported distance unit.")
    }
}

enum class SpeedUnit(val wireValue: String) {
    KILOMETERS_PER_HOUR("kilometers-per-hour"),
    MILES_PER_HOUR("miles-per-hour");

    companion object {
        fun fromWireValue(value: String): SpeedUnit =
            values().firstOrNull { it.wireValue == value }
                ?: throw IllegalArgumentException("Unsupported speed unit.")
    }
}

enum class ThemePreference(val wireValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromWireValue(value: String): ThemePreference =
            values().firstOrNull { it.wireValue == value }
                ?: throw IllegalArgumentException("Unsupported theme preference.")
    }
}

enum class MapProvider(val wireValue: String) {
    OSM("osm"),
    MAPTILER("maptiler");

    companion object {
        fun fromWireValue(value: String): MapProvider =
            values().firstOrNull { it.wireValue == value }
                ?: throw IllegalArgumentException("Unsupported map provider.")
    }
}
