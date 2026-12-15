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

/** Validates the exported v1 schema and fresh production Room database creation. */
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
    fun productionRoomCreatesFreshVersionOneDatabaseAndIntegrityTriggers() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "fitness-fresh-production-database-instrumented-test.db"
        context.deleteDatabase(databaseName)

        try {
            val database = FitnessDatabase.configureBuilder(
                Room.databaseBuilder(context, FitnessDatabase::class.java, databaseName)
            )
                .allowMainThreadQueries()
                .build()
            try {
                val sqlite = database.openHelper.writableDatabase
                assertEquals(1, sqlite.version)
                assertEquals(0, database.workoutDao().count())

                val expectedTables = setOf(
                    "workouts",
                    "workout_locations",
                    "workout_segments",
                    "app_settings"
                )
                val tableNames = sqlite.query(
                    "SELECT name FROM sqlite_master WHERE type = 'table'"
                ).use { cursor ->
                    buildSet {
                        while (cursor.moveToNext()) add(cursor.getString(0))
                    }
                }
                assertTrue(
                    "Missing fresh Room tables: ${expectedTables - tableNames}",
                    tableNames.containsAll(expectedTables)
                )

                val triggerNames = sqlite.query(
                    "SELECT name FROM sqlite_master WHERE type = 'trigger' AND tbl_name = 'workout_locations'"
                ).use { cursor ->
                    buildSet {
                        while (cursor.moveToNext()) add(cursor.getString(0))
                    }
                }
                assertTrue(triggerNames.contains("integrity_locations_insert"))
                assertTrue(triggerNames.contains("integrity_locations_update"))
            } finally {
                database.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }
}
