package com.rcfitness.app.data

import androidx.sqlite.db.SupportSQLiteDatabase

/** SQLite-level guards complement repository validation and enum converters. */
object DatabaseIntegrity {
    private val triggers = listOf(
        """CREATE TRIGGER IF NOT EXISTS `integrity_workouts_insert`
            BEFORE INSERT ON `workouts`
            WHEN NEW.`activityType` NOT IN ('running', 'walking', 'cycling')
              OR NEW.`status` NOT IN ('in_progress', 'paused', 'interrupted', 'completed', 'discarded')
              OR NEW.`startTime` < 0
              OR (NEW.`endTime` IS NOT NULL AND NEW.`endTime` < NEW.`startTime`)
              OR NEW.`durationSeconds` < 0
              OR NEW.`movingDurationSeconds` < 0
              OR NEW.`movingDurationSeconds` > NEW.`durationSeconds`
              OR NEW.`distanceMeters` < 0
              OR NEW.`averageSpeed` < 0
              OR NEW.`maximumSpeed` < 0
              OR (NEW.`averagePaceSecondsPerKm` IS NOT NULL AND NEW.`averagePaceSecondsPerKm` < 0)
              OR (NEW.`calories` IS NOT NULL AND NEW.`calories` < 0)
              OR (NEW.`bodyMassKgSnapshot` IS NOT NULL AND (NEW.`bodyMassKgSnapshot` <= 0 OR NEW.`bodyMassKgSnapshot` > 500))
            BEGIN SELECT RAISE(ABORT, 'Invalid workout row'); END""",
        """CREATE TRIGGER IF NOT EXISTS `integrity_workouts_update`
            BEFORE UPDATE ON `workouts`
            WHEN NEW.`activityType` NOT IN ('running', 'walking', 'cycling')
              OR NEW.`status` NOT IN ('in_progress', 'paused', 'interrupted', 'completed', 'discarded')
              OR NEW.`startTime` < 0
              OR (NEW.`endTime` IS NOT NULL AND NEW.`endTime` < NEW.`startTime`)
              OR NEW.`durationSeconds` < 0
              OR NEW.`movingDurationSeconds` < 0
              OR NEW.`movingDurationSeconds` > NEW.`durationSeconds`
              OR NEW.`distanceMeters` < 0
              OR NEW.`averageSpeed` < 0
              OR NEW.`maximumSpeed` < 0
              OR (NEW.`averagePaceSecondsPerKm` IS NOT NULL AND NEW.`averagePaceSecondsPerKm` < 0)
              OR (NEW.`calories` IS NOT NULL AND NEW.`calories` < 0)
              OR (NEW.`bodyMassKgSnapshot` IS NOT NULL AND (NEW.`bodyMassKgSnapshot` <= 0 OR NEW.`bodyMassKgSnapshot` > 500))
            BEGIN SELECT RAISE(ABORT, 'Invalid workout row'); END""",
        """CREATE TRIGGER IF NOT EXISTS `integrity_workouts_single_active_insert`
            BEFORE INSERT ON `workouts`
            WHEN NEW.`status` IN ('in_progress', 'paused')
              AND EXISTS (
                  SELECT 1 FROM `workouts`
                  WHERE `status` IN ('in_progress', 'paused')
                    AND `id` != NEW.`id`
              )
            BEGIN SELECT RAISE(ABORT, 'Another workout is already active'); END""",
        """CREATE TRIGGER IF NOT EXISTS `integrity_workouts_single_active_update`
            BEFORE UPDATE ON `workouts`
            WHEN NEW.`status` IN ('in_progress', 'paused')
              AND EXISTS (
                  SELECT 1 FROM `workouts`
                  WHERE `status` IN ('in_progress', 'paused')
                    AND `id` != NEW.`id`
              )
            BEGIN SELECT RAISE(ABORT, 'Another workout is already active'); END""",
        """CREATE TRIGGER IF NOT EXISTS `integrity_locations_insert`
            BEFORE INSERT ON `workout_locations`
            WHEN NEW.`sequenceNumber` < 0
              OR NEW.`latitude` < -90 OR NEW.`latitude` > 90
              OR NEW.`longitude` < -180 OR NEW.`longitude` > 180
              OR NEW.`accuracy` < 0
              OR (NEW.`altitude` IS NOT NULL AND NEW.`altitude` < -1000)
              OR (NEW.`speed` IS NOT NULL AND NEW.`speed` < 0)
              OR NEW.`recordedAt` < 0
              OR NEW.`distanceEligible` NOT IN (0, 1)
            BEGIN SELECT RAISE(ABORT, 'Invalid workout location row'); END""",
        """CREATE TRIGGER IF NOT EXISTS `integrity_locations_update`
            BEFORE UPDATE ON `workout_locations`
            WHEN NEW.`sequenceNumber` < 0
              OR NEW.`latitude` < -90 OR NEW.`latitude` > 90
              OR NEW.`longitude` < -180 OR NEW.`longitude` > 180
              OR NEW.`accuracy` < 0
              OR (NEW.`altitude` IS NOT NULL AND NEW.`altitude` < -1000)
              OR (NEW.`speed` IS NOT NULL AND NEW.`speed` < 0)
              OR NEW.`recordedAt` < 0
              OR NEW.`distanceEligible` NOT IN (0, 1)
            BEGIN SELECT RAISE(ABORT, 'Invalid workout location row'); END""",
        """CREATE TRIGGER IF NOT EXISTS `integrity_segments_insert`
            BEFORE INSERT ON `workout_segments`
            WHEN NEW.`startedAt` < 0
              OR (NEW.`endedAt` IS NOT NULL AND NEW.`endedAt` < NEW.`startedAt`)
              OR NEW.`startElapsedRealtimeMs` < 0
              OR (NEW.`endElapsedRealtimeMs` IS NOT NULL AND NEW.`endElapsedRealtimeMs` < NEW.`startElapsedRealtimeMs`)
              OR (NEW.`bootCount` IS NOT NULL AND NEW.`bootCount` < 0)
            BEGIN SELECT RAISE(ABORT, 'Invalid workout segment row'); END""",
        """CREATE TRIGGER IF NOT EXISTS `integrity_segments_update`
            BEFORE UPDATE ON `workout_segments`
            WHEN NEW.`startedAt` < 0
              OR (NEW.`endedAt` IS NOT NULL AND NEW.`endedAt` < NEW.`startedAt`)
              OR NEW.`startElapsedRealtimeMs` < 0
              OR (NEW.`endElapsedRealtimeMs` IS NOT NULL AND NEW.`endElapsedRealtimeMs` < NEW.`startElapsedRealtimeMs`)
              OR (NEW.`bootCount` IS NOT NULL AND NEW.`bootCount` < 0)
            BEGIN SELECT RAISE(ABORT, 'Invalid workout segment row'); END""",
        """CREATE TRIGGER IF NOT EXISTS `integrity_settings_insert`
            BEFORE INSERT ON `app_settings`
            WHEN NEW.`id` != 1
              OR NEW.`distanceUnit` NOT IN ('kilometers', 'miles')
              OR NEW.`speedUnit` NOT IN ('kilometers-per-hour', 'miles-per-hour')
              OR NEW.`theme` NOT IN ('system', 'light', 'dark')
              OR NEW.`defaultActivity` NOT IN ('running', 'walking', 'cycling')
              OR NEW.`mapProvider` NOT IN ('osm', 'maptiler')
              OR (NEW.`bodyMassKg` IS NOT NULL AND (NEW.`bodyMassKg` <= 0 OR NEW.`bodyMassKg` > 500))
              OR NEW.`updatedAt` < 0
            BEGIN SELECT RAISE(ABORT, 'Invalid app settings row'); END""",
        """CREATE TRIGGER IF NOT EXISTS `integrity_settings_update`
            BEFORE UPDATE ON `app_settings`
            WHEN NEW.`id` != 1
              OR NEW.`distanceUnit` NOT IN ('kilometers', 'miles')
              OR NEW.`speedUnit` NOT IN ('kilometers-per-hour', 'miles-per-hour')
              OR NEW.`theme` NOT IN ('system', 'light', 'dark')
              OR NEW.`defaultActivity` NOT IN ('running', 'walking', 'cycling')
              OR NEW.`mapProvider` NOT IN ('osm', 'maptiler')
              OR (NEW.`bodyMassKg` IS NOT NULL AND (NEW.`bodyMassKg` <= 0 OR NEW.`bodyMassKg` > 500))
              OR NEW.`updatedAt` < 0
            BEGIN SELECT RAISE(ABORT, 'Invalid app settings row'); END"""
    )

    fun install(database: SupportSQLiteDatabase) {
        triggers.forEach(database::execSQL)
    }
}
