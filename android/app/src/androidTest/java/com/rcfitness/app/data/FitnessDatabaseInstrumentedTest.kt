package com.rcfitness.app.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rcfitness.app.data.entities.WorkoutEntity
import com.rcfitness.app.data.entities.WorkoutLocationEntity
import com.rcfitness.app.data.entities.WorkoutSegmentEntity
import com.rcfitness.app.data.model.ActivityType
import com.rcfitness.app.data.model.ThemePreference
import com.rcfitness.app.data.model.WorkoutStatus
import com.rcfitness.app.data.repository.SettingsRepository
import com.rcfitness.app.data.repository.WorkoutLocationRepository
import com.rcfitness.app.data.repository.WorkoutRepository
import com.rcfitness.app.data.repository.WorkoutSegmentRepository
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
        database = Room.inMemoryDatabaseBuilder(context, FitnessDatabase::class.java)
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
    fun databaseTriggersRejectInvalidCoordinatesEvenIfDaoIsCalledDirectly() {
        val parent = workout(id = "coordinate-parent", startTime = 40_000L)
        workouts.save(parent)
        val invalid = location(parent.id, sequence = 0).copy(latitude = 91.0)

        assertThrows(SQLiteConstraintException::class.java) {
            database.workoutLocationDao().insert(invalid)
        }
        assertEquals(0, locations.getForWorkout(parent.id).size)
    }

    @Test
    fun bootstrapMigrationIsIdempotentAndDoesNotDeleteExistingRows() {
        val parent = workout(id = "migration-preserved", startTime = 50_000L)
        workouts.save(parent)

        MIGRATION_0_1.migrate(database.openHelper.writableDatabase)

        assertNotNull(workouts.getById(parent.id))
        assertEquals(1, database.workoutDao().count())
    }

    @Test
    fun repositoryRejectsInvalidValuesBeforeTheyReachRoom() {
        val invalid = workout(id = "bad-value", startTime = 60_000L).copy(distanceMeters = -1.0)
        assertThrows(IllegalArgumentException::class.java) { workouts.save(invalid) }
        assertEquals(0, database.workoutDao().count())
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
