package com.rcfitness.app.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Additive DDL associated with the registered Room 0-to-1 migration.
 *
 * This does not support upgrading an existing unversioned database: SQLite
 * treats `user_version` 0 as uninitialized, so production Room invokes
 * `onCreate` rather than this migration. There is no historical Room v0 schema.
 *
 * No table or user row is dropped. Future releases must add explicit
 * version-to-version migrations and must not enable destructive fallback.
 */
val MIGRATION_0_1: Migration = object : Migration(0, 1) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL(
            """CREATE TABLE IF NOT EXISTS `workouts` (
                `id` TEXT NOT NULL,
                `activityType` TEXT NOT NULL,
                `startTime` INTEGER NOT NULL,
                `endTime` INTEGER,
                `durationSeconds` INTEGER NOT NULL,
                `movingDurationSeconds` INTEGER NOT NULL,
                `distanceMeters` REAL NOT NULL,
                `averageSpeed` REAL NOT NULL,
                `maximumSpeed` REAL NOT NULL,
                `averagePaceSecondsPerKm` REAL,
                `calories` REAL,
                `status` TEXT NOT NULL,
                `timeZoneId` TEXT NOT NULL,
                `lastHeartbeatAt` INTEGER,
                `bootCount` INTEGER,
                `bodyMassKgSnapshot` REAL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )"""
        )
        database.execSQL(
            """CREATE TABLE IF NOT EXISTS `workout_locations` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `workoutId` TEXT NOT NULL,
                `sequenceNumber` INTEGER NOT NULL,
                `latitude` REAL NOT NULL,
                `longitude` REAL NOT NULL,
                `altitude` REAL,
                `accuracy` REAL NOT NULL,
                `speed` REAL,
                `recordedAt` INTEGER NOT NULL,
                `distanceEligible` INTEGER NOT NULL,
                `rejectionReason` TEXT,
                FOREIGN KEY(`workoutId`) REFERENCES `workouts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )"""
        )
        database.execSQL(
            """CREATE TABLE IF NOT EXISTS `workout_segments` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `workoutId` TEXT NOT NULL,
                `startedAt` INTEGER NOT NULL,
                `endedAt` INTEGER,
                `startElapsedRealtimeMs` INTEGER NOT NULL,
                `endElapsedRealtimeMs` INTEGER,
                `bootCount` INTEGER,
                FOREIGN KEY(`workoutId`) REFERENCES `workouts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )"""
        )
        database.execSQL(
            """CREATE TABLE IF NOT EXISTS `app_settings` (
                `id` INTEGER NOT NULL,
                `distanceUnit` TEXT NOT NULL,
                `speedUnit` TEXT NOT NULL,
                `theme` TEXT NOT NULL,
                `audioFeedbackEnabled` INTEGER NOT NULL,
                `defaultActivity` TEXT NOT NULL,
                `mapProvider` TEXT NOT NULL,
                `mapStyleId` TEXT,
                `bodyMassKg` REAL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )"""
        )
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_workouts_activityType_startTime` ON `workouts` (`activityType`, `startTime`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_workouts_startTime` ON `workouts` (`startTime`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_locations_workoutId_recordedAt` ON `workout_locations` (`workoutId`, `recordedAt`)")
        database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_workout_locations_workoutId_sequenceNumber` ON `workout_locations` (`workoutId`, `sequenceNumber`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_locations_recordedAt` ON `workout_locations` (`recordedAt`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_segments_workoutId_startedAt` ON `workout_segments` (`workoutId`, `startedAt`)")
        DatabaseIntegrity.install(database)
    }
}
