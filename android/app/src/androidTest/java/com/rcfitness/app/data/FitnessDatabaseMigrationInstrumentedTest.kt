package com.rcfitness.app.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rcfitness.app.data.repository.WorkoutRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Validates the exported v1 schema and the Room-managed 0-to-1 bootstrap migration. */
@RunWith(AndroidJUnit4::class)
class FitnessDatabaseMigrationInstrumentedTest {
    @get:Rule
    val schemaHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        FitnessDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun exportedVersionOneSchemaIsValidatedAndCanBeOpenedByProductionRoom() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "fitness-exported-schema-instrumented-test.db"

        try {
            val exportedDatabase = schemaHelper.createDatabase(databaseName, 1)
            try {
                exportedDatabase.execSQL(
                    """INSERT INTO `workouts` (
                        `id`, `activityType`, `startTime`, `endTime`, `durationSeconds`,
                        `movingDurationSeconds`, `distanceMeters`, `averageSpeed`, `maximumSpeed`,
                        `averagePaceSecondsPerKm`, `calories`, `status`, `timeZoneId`,
                        `lastHeartbeatAt`, `bootCount`, `bodyMassKgSnapshot`, `createdAt`, `updatedAt`
                    ) VALUES (
                        'exported-schema-row', 'running', 1000, 11000, 10, 9, 50.0, 5.0, 6.0,
                        200.0, NULL, 'completed', 'UTC', NULL, 1, NULL, 1000, 11000
                    )"""
                )
            } finally {
                exportedDatabase.close()
            }

            val validatedDatabase = schemaHelper.runMigrationsAndValidate(databaseName, 1, true)
            try {
                assertEquals(1, validatedDatabase.version)
                validatedDatabase.query(
                    "SELECT `distanceMeters`, `status` FROM `workouts` WHERE `id` = 'exported-schema-row'"
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(50.0, cursor.getDouble(0), 0.0)
                    assertEquals("completed", cursor.getString(1))
                    assertTrue(!cursor.moveToNext())
                }
            } finally {
                validatedDatabase.close()
            }

            val productionDatabase = FitnessDatabase.configureBuilder(
                Room.databaseBuilder(context, FitnessDatabase::class.java, databaseName)
            )
                .allowMainThreadQueries()
                .build()
            try {
                assertNotNull(WorkoutRepository(productionDatabase).getById("exported-schema-row"))
                val triggerNames = productionDatabase.openHelper.writableDatabase.query(
                    "SELECT name FROM sqlite_master WHERE type = 'trigger' AND tbl_name = 'workout_locations'"
                ).use { cursor ->
                    buildSet {
                        while (cursor.moveToNext()) add(cursor.getString(0))
                    }
                }
                assertTrue(triggerNames.contains("integrity_locations_insert"))
                assertTrue(triggerNames.contains("integrity_locations_update"))
            } finally {
                productionDatabase.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun migrationTestHelperRunsRoomBootstrapMigrationFromUnversionedLegacyFixture() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "fitness-room-bootstrap-migration-instrumented-test.db"
        context.deleteDatabase(databaseName)

        try {
            // Start from the KSP-exported v1 shape, then reduce it to a legacy unversioned
            // file: preserve one old workout table/row, remove Room metadata and tables/indexes
            // that the bootstrap migration is responsible for creating, and reset user_version.
            // There is no historical Room v0 export; this is a synthetic pre-Room fixture.
            val legacyDatabase = schemaHelper.createDatabase(databaseName, 1)
            try {
                legacyDatabase.execSQL(
                    """INSERT INTO `workouts` (
                        `id`, `activityType`, `startTime`, `endTime`, `durationSeconds`,
                        `movingDurationSeconds`, `distanceMeters`, `averageSpeed`, `maximumSpeed`,
                        `averagePaceSecondsPerKm`, `calories`, `status`, `timeZoneId`,
                        `lastHeartbeatAt`, `bootCount`, `bodyMassKgSnapshot`, `createdAt`, `updatedAt`
                    ) VALUES (
                        'legacy-room-upgrade-row', 'running', 1000, 11000, 10, 9, 50.0, 5.0, 6.0,
                        200.0, NULL, 'completed', 'UTC', NULL, 1, NULL, 1000, 11000
                    )"""
                )
                legacyDatabase.execSQL("DROP INDEX IF EXISTS `index_workouts_activityType_startTime`")
                legacyDatabase.execSQL("DROP INDEX IF EXISTS `index_workouts_startTime`")
                legacyDatabase.execSQL("DROP TABLE `workout_locations`")
                legacyDatabase.execSQL("DROP TABLE `workout_segments`")
                legacyDatabase.execSQL("DROP TABLE `app_settings`")
                legacyDatabase.execSQL("DROP TABLE `room_master_table`")
                legacyDatabase.version = 0
                assertEquals(0, legacyDatabase.version)
            } finally {
                legacyDatabase.close()
            }

            // MigrationTestHelper uses Room's migration selection/upgrade path and checks the
            // final schema against the actual exported v1 JSON.
            val migratedDatabase = schemaHelper.runMigrationsAndValidate(
                databaseName,
                1,
                true,
                MIGRATION_0_1
            )
            try {
                assertEquals(1, migratedDatabase.version)
                migratedDatabase.query(
                    "SELECT `distanceMeters`, `status` FROM `workouts` WHERE `id` = 'legacy-room-upgrade-row'"
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(50.0, cursor.getDouble(0), 0.0)
                    assertEquals("completed", cursor.getString(1))
                    assertTrue(!cursor.moveToNext())
                }
                val triggerNames = migratedDatabase.query(
                    "SELECT name FROM sqlite_master WHERE type = 'trigger' AND tbl_name = 'workout_locations'"
                ).use { cursor ->
                    buildSet {
                        while (cursor.moveToNext()) add(cursor.getString(0))
                    }
                }
                assertTrue(triggerNames.contains("integrity_locations_insert"))
                assertTrue(triggerNames.contains("integrity_locations_update"))
            } finally {
                migratedDatabase.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }
}
