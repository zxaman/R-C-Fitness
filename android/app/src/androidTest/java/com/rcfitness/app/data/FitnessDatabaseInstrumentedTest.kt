package com.rcfitness.app.data

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rcfitness.app.data.entities.WorkoutEntity
import com.rcfitness.app.data.entities.WorkoutLocationEntity
import com.rcfitness.app.data.entities.WorkoutSegmentEntity
import com.rcfitness.app.data.model.ActivityType
import com.rcfitness.app.data.model.MapProvider
import com.rcfitness.app.data.model.NativeAppSettings
import com.rcfitness.app.data.model.ThemePreference
import com.rcfitness.app.data.model.WorkoutStatus
import com.rcfitness.app.data.repository.SettingsRepository
import com.rcfitness.app.data.repository.WorkoutExecutionRepository
import com.rcfitness.app.data.repository.WorkoutLocationRepository
import com.rcfitness.app.data.repository.WorkoutRepository
import com.rcfitness.app.data.repository.WorkoutSegmentRepository
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FitnessDatabaseInstrumentedTest {
    private lateinit var database: FitnessDatabase
    private lateinit var workouts: WorkoutRepository
    private lateinit var locations: WorkoutLocationRepository
    private lateinit var segments: WorkoutSegmentRepository
    private lateinit var settings: SettingsRepository

    @Before
    fun createDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = FitnessDatabase.configureBuilder(
            Room.inMemoryDatabaseBuilder(context, FitnessDatabase::class.java)
        )
            .allowMainThreadQueries()
            .build()
        workouts = WorkoutRepository(database)
        locations = WorkoutLocationRepository(database.workoutLocationDao())
        segments = WorkoutSegmentRepository(database.workoutSegmentDao())
        settings = SettingsRepository(database, currentTimeMillis = { 1_800_000_123_456L })
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun recentWorkoutsAreSortedAndLimitedByNativeQuery() {
        workouts.save(workout(id = "older", startTime = 1_000L))
        workouts.save(workout(id = "newer", startTime = 2_000L))
        workouts.save(workout(id = "newest", startTime = 3_000L))

        assertEquals(listOf("newest", "newer"), workouts.getRecent(2).map { it.id })
        assertEquals(3, database.workoutDao().count())
    }

    @Test
    fun defaultSettingsAreCreatedOnceAndUpdatesPersistInRoom() {
        val firstRead = settings.getOrCreateDefaults()
        assertEquals(ThemePreference.SYSTEM, firstRead.theme)
        assertEquals(1_800_000_123_456L, firstRead.updatedAt)

        val saved = settings.save(firstRead.copy(theme = ThemePreference.DARK, bodyMassKg = 68.5))
        assertEquals(ThemePreference.DARK, saved.theme)
        assertEquals(68.5, saved.bodyMassKg!!, 0.0)
        assertEquals(saved, settings.getOrCreateDefaults())
    }

    @Test
    fun workoutUpdatesPersistByIdWithoutCreatingDuplicateRows() {
        val original = workout(id = "update-persisted", startTime = 15_000L)
        workouts.save(original)

        val updated = original.copy(
            distanceMeters = 1_250.0,
            averageSpeed = 12.5,
            status = WorkoutStatus.COMPLETED,
            updatedAt = original.updatedAt + 5_000L
        )
        workouts.save(updated)

        assertEquals(updated, workouts.getById(original.id))
        assertEquals(1, database.workoutDao().count())
    }

    @Test
    fun activeWorkoutCanStartPauseResumeAndFinishWithTransactionalSegments() {
        val active = activeWorkout(id = "lifecycle-workout", startTime = 100_000L)
        val firstSegment = openSegment(
            workoutId = active.id,
            startedAt = active.startTime,
            startElapsedRealtimeMs = 10_000L
        )

        assertEquals(active, workouts.startWorkout(active, firstSegment))
        assertEquals(active, workouts.getActiveWorkout())
        assertEquals(listOf(active), workouts.getActiveWorkouts())
        assertEquals(1, segments.getOpenForWorkout(active.id).size)

        val paused = workouts.pauseWorkout(
            workoutId = active.id,
            pausedAt = 110_000L,
            endElapsedRealtimeMs = 20_000L
        )
        assertEquals(WorkoutStatus.PAUSED, paused.status)
        assertEquals(10L, paused.durationSeconds)
        assertEquals(paused, workouts.getActiveWorkout())
        assertTrue(segments.getOpenForWorkout(active.id).isEmpty())
        assertEquals(110_000L, segments.getForWorkout(active.id).single().endedAt)
        assertThrows(IllegalStateException::class.java) {
            segments.closeOpenForWorkout(active.id, endedAt = 111_000L, endElapsedRealtimeMs = 21_000L)
        }

        val resumed = workouts.resumeWorkout(
            workoutId = active.id,
            nextSegment = openSegment(
                workoutId = active.id,
                startedAt = 130_000L,
                startElapsedRealtimeMs = 40_000L
            )
        )
        assertEquals(WorkoutStatus.IN_PROGRESS, resumed.status)
        assertEquals(2, segments.getForWorkout(active.id).size)
        assertEquals(1, segments.getOpenForWorkout(active.id).size)

        val completed = workouts.finishWorkout(
            workoutId = active.id,
            finishedAt = 135_000L,
            endElapsedRealtimeMs = 45_000L
        )
        assertEquals(WorkoutStatus.COMPLETED, completed.status)
        assertEquals(135_000L, completed.endTime)
        assertEquals(15L, completed.durationSeconds)
        assertNull(workouts.getActiveWorkout())
        assertTrue(segments.getOpenForWorkout(active.id).isEmpty())
        assertEquals(listOf(110_000L, 135_000L), segments.getForWorkout(active.id).map { it.endedAt })
    }

    @Test
    fun pausedWorkoutCanFinishWithoutAnOpenElapsedSegment() {
        val active = activeWorkout(id = "finish-paused", startTime = 150_000L)
        workouts.startWorkout(
            active,
            openSegment(active.id, active.startTime, startElapsedRealtimeMs = 30_000L)
        )
        workouts.pauseWorkout(active.id, pausedAt = 154_000L, endElapsedRealtimeMs = 34_500L)

        val completed = workouts.finishWorkout(active.id, finishedAt = 160_000L)

        assertEquals(WorkoutStatus.COMPLETED, completed.status)
        assertEquals(160_000L, completed.endTime)
        assertEquals(4L, completed.durationSeconds)
        assertTrue(segments.getOpenForWorkout(active.id).isEmpty())
        assertNull(workouts.getActiveWorkout())
    }

    @Test
    fun failedResumeRollsBackWorkoutAndSegmentChanges() {
        val active = activeWorkout(id = "failed-resume", startTime = 200_000L)
        workouts.startWorkout(
            active,
            openSegment(active.id, active.startTime, startElapsedRealtimeMs = 50_000L)
        )
        workouts.pauseWorkout(active.id, pausedAt = 210_000L, endElapsedRealtimeMs = 60_000L)

        database.openHelper.writableDatabase.execSQL(
            """CREATE TRIGGER `test_abort_resume_insert`
                BEFORE INSERT ON `workouts`
                WHEN NEW.`id` = '${active.id}' AND NEW.`status` = 'in_progress'
                BEGIN SELECT RAISE(ABORT, 'Injected resume failure'); END"""
        )
        database.openHelper.writableDatabase.execSQL(
            """CREATE TRIGGER `test_abort_resume_update`
                BEFORE UPDATE ON `workouts`
                WHEN NEW.`id` = '${active.id}' AND NEW.`status` = 'in_progress'
                BEGIN SELECT RAISE(ABORT, 'Injected resume failure'); END"""
        )
        assertThrows(SQLiteConstraintException::class.java) {
            workouts.resumeWorkout(
                active.id,
                openSegment(active.id, startedAt = 220_000L, startElapsedRealtimeMs = 70_000L)
            )
        }

        assertEquals(WorkoutStatus.PAUSED, workouts.getById(active.id)?.status)
        assertEquals(1, segments.getForWorkout(active.id).size)
        assertTrue(segments.getOpenForWorkout(active.id).isEmpty())
    }

    @Test
    fun onlyOneActiveWorkoutIsAllowedByRepositoryAndDatabaseTriggers() {
        val first = activeWorkout(id = "active-first", startTime = 300_000L)
        workouts.startWorkout(
            first,
            openSegment(first.id, first.startTime, startElapsedRealtimeMs = 80_000L)
        )
        val pausedFirst = workouts.pauseWorkout(
            first.id,
            pausedAt = 310_000L,
            endElapsedRealtimeMs = 90_000L
        )

        val second = activeWorkout(id = "active-second", startTime = 400_000L)
        assertThrows(IllegalStateException::class.java) {
            workouts.startWorkout(
                second,
                openSegment(second.id, second.startTime, startElapsedRealtimeMs = 90_000L)
            )
        }
        assertThrows(SQLiteConstraintException::class.java) {
            // The SQLite trigger also protects writes made outside the repository.
            database.workoutDao().upsert(second)
        }
        assertNull(workouts.getById(second.id))
        assertEquals(first.id, workouts.getActiveWorkout()?.id)
        assertEquals(WorkoutStatus.PAUSED, workouts.getActiveWorkout()?.status)

        database.workoutDao().upsert(
            pausedFirst.copy(status = WorkoutStatus.COMPLETED, endTime = pausedFirst.updatedAt)
        )
        database.workoutDao().upsert(second)
        assertThrows(SQLiteConstraintException::class.java) {
            // A direct update cannot reactivate a second workout either.
            database.openHelper.writableDatabase.execSQL(
                "UPDATE workouts SET status = 'in_progress' WHERE id = '${first.id}'"
            )
        }
        assertEquals(second.id, workouts.getActiveWorkout()?.id)
    }

    @Test
    fun acceptedAndRejectedGpsSamplesPersistInOrderAndOnlyAcceptedDistanceAccumulates() {
        val active = activeWorkout(id = "gps-persistence", startTime = 450_000L)
        workouts.startWorkout(
            active,
            openSegment(active.id, active.startTime, startElapsedRealtimeMs = 100_000L)
        )
        val execution = WorkoutExecutionRepository(database)

        val first = execution.recordLocation(
            workoutId = active.id,
            location = location(active.id, sequence = 0).copy(
                sequenceNumber = 0,
                recordedAt = 451_000L,
                distanceEligible = true,
                rejectionReason = null
            ),
            distanceDeltaMeters = 0.0
        )
        val rejected = execution.recordLocation(
            workoutId = active.id,
            location = location(active.id, sequence = 1).copy(
                sequenceNumber = 0,
                recordedAt = 452_000L,
                distanceEligible = false,
                rejectionReason = "inaccurate"
            ),
            distanceDeltaMeters = 0.0
        )
        val nextEligible = execution.recordLocation(
            workoutId = active.id,
            location = location(active.id, sequence = 2).copy(
                sequenceNumber = 0,
                recordedAt = 453_000L,
                distanceEligible = true,
                rejectionReason = null
            ),
            distanceDeltaMeters = 12.5
        )

        assertEquals(listOf(0, 1, 2), listOf(first.sequenceNumber, rejected.sequenceNumber, nextEligible.sequenceNumber))
        assertEquals(listOf(true, false, true), locations.getForWorkout(active.id).map { it.distanceEligible })
        assertEquals(listOf(null, "inaccurate", null), locations.getForWorkout(active.id).map { it.rejectionReason })
        assertEquals(12.5, workouts.getById(active.id)!!.distanceMeters, 0.0)
    }

    @Test
    fun failedGpsMetricUpdateRollsBackItsLocationInsert() {
        val active = activeWorkout(id = "gps-transaction-rollback", startTime = 460_000L)
        workouts.startWorkout(
            active,
            openSegment(active.id, active.startTime, startElapsedRealtimeMs = 110_000L)
        )
        database.openHelper.writableDatabase.execSQL(
            """CREATE TRIGGER `test_abort_gps_workout_update`
                BEFORE UPDATE ON `workouts`
                WHEN NEW.`id` = '${active.id}'
                BEGIN SELECT RAISE(ABORT, 'Injected GPS metric failure'); END"""
        )
        database.openHelper.writableDatabase.execSQL(
            """CREATE TRIGGER `test_abort_gps_workout_insert`
                BEFORE INSERT ON `workouts`
                WHEN NEW.`id` = '${active.id}'
                BEGIN SELECT RAISE(ABORT, 'Injected GPS metric failure'); END"""
        )

        assertThrows(SQLiteConstraintException::class.java) {
            WorkoutExecutionRepository(database).recordLocation(
                workoutId = active.id,
                location = location(active.id, sequence = 0).copy(
                    sequenceNumber = 0,
                    recordedAt = 461_000L,
                    distanceEligible = true,
                    rejectionReason = null
                ),
                distanceDeltaMeters = 20.0
            )
        }

        assertTrue(locations.getForWorkout(active.id).isEmpty())
        assertEquals(active, workouts.getById(active.id))
    }

    @Test
    fun concurrentLocationSequenceAllocationIsContiguous() {
        val parent = workout(id = "sequence-parent", startTime = 500_000L)
        workouts.save(parent)

        val startGate = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(4)
        try {
            val insertions = (0 until 12).map { index ->
                executor.submit<Int> {
                    startGate.await()
                    locations.insertNext(location(parent.id, sequence = index + 100)).sequenceNumber
                }
            }
            startGate.countDown()

            val allocatedSequences = insertions.map { it.get(10, TimeUnit.SECONDS) }.sorted()
            assertEquals((0 until 12).toList(), allocatedSequences)
            assertEquals(12, locations.getForWorkout(parent.id).size)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun settingsSurviveReopeningThePersistentRoomDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "fitness-settings-reopen-instrumented-test.db"
        context.deleteDatabase(databaseName)

        try {
            val firstDatabase = FitnessDatabase.configureBuilder(
                Room.databaseBuilder(context, FitnessDatabase::class.java, databaseName)
            )
                .allowMainThreadQueries()
                .build()
            val savedSettings: NativeAppSettings
            try {
                val repository = SettingsRepository(firstDatabase, currentTimeMillis = { 1_800_000_456_789L })
                savedSettings = repository.save(
                    NativeAppSettings.defaults(1_800_000_000_000L).copy(
                        theme = ThemePreference.DARK,
                        mapProvider = MapProvider.MAPTILER,
                        mapStyleId = "outdoors-v2",
                        bodyMassKg = 68.5
                    )
                )
            } finally {
                firstDatabase.close()
            }

            val reopenedDatabase = FitnessDatabase.configureBuilder(
                Room.databaseBuilder(context, FitnessDatabase::class.java, databaseName)
            )
                .allowMainThreadQueries()
                .build()
            try {
                assertEquals(
                    savedSettings,
                    SettingsRepository(reopenedDatabase).getOrCreateDefaults()
                )
            } finally {
                reopenedDatabase.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun deletingWorkoutCascadesToLocationAndSegmentRows() {
        val parent = workout(id = "cascade-parent", startTime = 10_000L)
        workouts.save(parent)
        locations.insert(location(parent.id, sequence = 0))
        segments.insert(segment(parent.id, id = 0L))

        assertEquals(1, locations.getForWorkout(parent.id).size)
        assertEquals(1, segments.getForWorkout(parent.id).size)
        assertTrue(workouts.delete(parent.id))
        assertTrue(locations.getForWorkout(parent.id).isEmpty())
        assertTrue(segments.getForWorkout(parent.id).isEmpty())
        assertFalse(workouts.delete(parent.id))
    }

    @Test
    fun failedParentAndSegmentWriteRollsBackBothChanges() {
        val existingParent = workout(id = "existing-parent", startTime = 20_000L)
        workouts.save(existingParent)
        segments.insert(segment(existingParent.id, id = 77L))

        val newParent = workout(id = "transaction-parent", startTime = 30_000L)
        val duplicateSegmentId = segment(newParent.id, id = 77L)
        assertThrows(SQLiteConstraintException::class.java) {
            workouts.insertWithFirstSegment(newParent, duplicateSegmentId)
        }

        assertNull(workouts.getById(newParent.id))
        assertEquals(1, segments.getForWorkout(existingParent.id).size)
        assertEquals(0, segments.getForWorkout(newParent.id).size)
    }

    @Test
    fun freshDatabaseInstallsLocationIntegrityTriggers() {
        val triggerNames = locationIntegrityTriggerNames(database)

        assertTrue(triggerNames.contains("integrity_locations_insert"))
        assertTrue(triggerNames.contains("integrity_locations_update"))
    }

    @Test
    fun databaseTriggersRejectInvalidCoordinatesAndAcceptValidBoundariesThroughDao() {
        val parent = workout(id = "coordinate-parent", startTime = 40_000L)
        workouts.save(parent)

        val invalidCoordinates = listOf(
            location(parent.id, sequence = 0).copy(latitude = 90.0001),
            location(parent.id, sequence = 1).copy(latitude = -90.0001),
            location(parent.id, sequence = 2).copy(longitude = 180.0001),
            location(parent.id, sequence = 3).copy(longitude = -180.0001)
        )
        invalidCoordinates.forEach { invalid ->
            assertThrows(SQLiteConstraintException::class.java) {
                // Deliberately bypass WorkoutLocationRepository validation.
                database.workoutLocationDao().insert(invalid)
            }
        }
        assertEquals(0, locations.getForWorkout(parent.id).size)

        val validBoundaries = listOf(
            location(parent.id, sequence = 4).copy(latitude = -90.0, longitude = -180.0),
            location(parent.id, sequence = 5).copy(latitude = -90.0, longitude = 180.0),
            location(parent.id, sequence = 6).copy(latitude = 90.0, longitude = -180.0),
            location(parent.id, sequence = 7).copy(latitude = 90.0, longitude = 180.0)
        )
        validBoundaries.forEach { boundary ->
            // Boundary values are also inserted directly through the DAO.
            database.workoutLocationDao().insert(boundary)
        }
        assertEquals(4, locations.getForWorkout(parent.id).size)
    }

    @Test
    fun bootstrapMigrationPreservesRowsAndRestoresLocationTriggers() {
        val parent = workout(id = "migration-preserved", startTime = 50_000L)
        workouts.save(parent)

        val sqlite = database.openHelper.writableDatabase
        sqlite.execSQL("DROP TRIGGER IF EXISTS `integrity_locations_insert`")
        sqlite.execSQL("DROP TRIGGER IF EXISTS `integrity_locations_update`")
        assertFalse(locationIntegrityTriggerNames(database).contains("integrity_locations_insert"))
        assertFalse(locationIntegrityTriggerNames(database).contains("integrity_locations_update"))
        MIGRATION_0_1.migrate(sqlite)

        assertNotNull(workouts.getById(parent.id))
        assertEquals(1, database.workoutDao().count())
        assertTrue(locationIntegrityTriggerNames(database).contains("integrity_locations_insert"))
        assertTrue(locationIntegrityTriggerNames(database).contains("integrity_locations_update"))
        assertThrows(SQLiteConstraintException::class.java) {
            database.workoutLocationDao().insert(
                location(parent.id, sequence = 0).copy(longitude = -180.0001)
            )
        }
    }

    @Test
    fun openingExistingDatabaseRestoresTriggersWithoutDroppingWorkoutRows() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "fitness-existing-instrumented-test.db"
        context.deleteDatabase(databaseName)

        try {
            val parent = workout(id = "existing-database-row", startTime = 55_000L)
            val originalDatabase = FitnessDatabase.configureBuilder(
                Room.databaseBuilder(context, FitnessDatabase::class.java, databaseName)
            )
                .allowMainThreadQueries()
                .build()
            try {
                WorkoutRepository(originalDatabase).save(parent)
            } finally {
                originalDatabase.close()
            }

            val databaseFile = context.getDatabasePath(databaseName)
            val existingSqlite = SQLiteDatabase.openDatabase(
                databaseFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE
            )
            try {
                existingSqlite.execSQL("DROP TRIGGER IF EXISTS `integrity_locations_insert`")
                existingSqlite.execSQL("DROP TRIGGER IF EXISTS `integrity_locations_update`")
                val missingTriggers = existingSqlite.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type = 'trigger' AND tbl_name = 'workout_locations'",
                    null
                )
                missingTriggers.use { assertFalse(it.moveToFirst()) }
            } finally {
                existingSqlite.close()
            }

            val reopenedDatabase = FitnessDatabase.configureBuilder(
                Room.databaseBuilder(context, FitnessDatabase::class.java, databaseName)
            )
                .allowMainThreadQueries()
                .build()
            try {
                assertNotNull(WorkoutRepository(reopenedDatabase).getById(parent.id))
                assertEquals(1, reopenedDatabase.workoutDao().count())
                assertTrue(locationIntegrityTriggerNames(reopenedDatabase).contains("integrity_locations_insert"))
                assertThrows(SQLiteConstraintException::class.java) {
                    reopenedDatabase.workoutLocationDao().insert(
                        location(parent.id, sequence = 0).copy(latitude = -90.0001)
                    )
                }
            } finally {
                reopenedDatabase.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun repositoryRejectsInvalidValuesBeforeTheyReachRoom() {
        val invalid = workout(id = "bad-value", startTime = 60_000L).copy(distanceMeters = -1.0)
        assertThrows(IllegalArgumentException::class.java) { workouts.save(invalid) }
        assertEquals(0, database.workoutDao().count())
    }

    private fun locationIntegrityTriggerNames(database: FitnessDatabase): Set<String> {
        val cursor = database.openHelper.writableDatabase.query(
            "SELECT name FROM sqlite_master WHERE type = 'trigger' AND tbl_name = 'workout_locations'"
        )
        return cursor.use {
            buildSet {
                while (it.moveToNext()) {
                    add(it.getString(0))
                }
            }
        }
    }

    private fun workout(id: String, startTime: Long): WorkoutEntity = WorkoutEntity(
        id = id,
        activityType = ActivityType.RUNNING,
        startTime = startTime,
        endTime = startTime + 100_000L,
        durationSeconds = 100L,
        movingDurationSeconds = 90L,
        distanceMeters = 250.0,
        averageSpeed = 2.5,
        maximumSpeed = 3.2,
        averagePaceSecondsPerKm = 400.0,
        calories = null,
        status = WorkoutStatus.COMPLETED,
        timeZoneId = "UTC",
        lastHeartbeatAt = null,
        bootCount = 1,
        bodyMassKgSnapshot = null,
        createdAt = startTime,
        updatedAt = startTime
    )

    private fun activeWorkout(id: String, startTime: Long): WorkoutEntity =
        workout(id = id, startTime = startTime).copy(
            endTime = null,
            durationSeconds = 0L,
            movingDurationSeconds = 0L,
            distanceMeters = 0.0,
            averageSpeed = 0.0,
            maximumSpeed = 0.0,
            averagePaceSecondsPerKm = null,
            calories = null,
            status = WorkoutStatus.IN_PROGRESS,
            lastHeartbeatAt = startTime,
            updatedAt = startTime
        )

    private fun openSegment(
        workoutId: String,
        startedAt: Long,
        startElapsedRealtimeMs: Long
    ): WorkoutSegmentEntity = WorkoutSegmentEntity(
        workoutId = workoutId,
        startedAt = startedAt,
        endedAt = null,
        startElapsedRealtimeMs = startElapsedRealtimeMs,
        endElapsedRealtimeMs = null,
        bootCount = 1
    )

    private fun location(workoutId: String, sequence: Int): WorkoutLocationEntity = WorkoutLocationEntity(
        workoutId = workoutId,
        sequenceNumber = sequence,
        latitude = 18.5204,
        longitude = 73.8567,
        altitude = null,
        accuracy = 5.0,
        speed = null,
        recordedAt = 60_000L + sequence,
        distanceEligible = true,
        rejectionReason = null
    )

    private fun segment(workoutId: String, id: Long): WorkoutSegmentEntity = WorkoutSegmentEntity(
        id = id,
        workoutId = workoutId,
        startedAt = 70_000L,
        endedAt = null,
        startElapsedRealtimeMs = 90_000L,
        endElapsedRealtimeMs = null,
        bootCount = 1
    )
}
