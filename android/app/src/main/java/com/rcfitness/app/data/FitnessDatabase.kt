package com.rcfitness.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.rcfitness.app.data.converters.DatabaseConverters
import com.rcfitness.app.data.dao.AppSettingsDao
import com.rcfitness.app.data.dao.WorkoutDao
import com.rcfitness.app.data.dao.WorkoutLocationDao
import com.rcfitness.app.data.dao.WorkoutSegmentDao
import com.rcfitness.app.data.entities.AppSettingsEntity
import com.rcfitness.app.data.entities.WorkoutEntity
import com.rcfitness.app.data.entities.WorkoutLocationEntity
import com.rcfitness.app.data.entities.WorkoutSegmentEntity

@Database(
    entities = [
        WorkoutEntity::class,
        WorkoutLocationEntity::class,
        WorkoutSegmentEntity::class,
        AppSettingsEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(DatabaseConverters::class)
abstract class FitnessDatabase : RoomDatabase() {
    abstract fun workoutDao(): WorkoutDao
    abstract fun workoutLocationDao(): WorkoutLocationDao
    abstract fun workoutSegmentDao(): WorkoutSegmentDao
    abstract fun appSettingsDao(): AppSettingsDao

    companion object {
        const val DATABASE_NAME = "r_c_fitness.db"

        @Volatile
        private var instance: FitnessDatabase? = null

        fun getInstance(context: Context): FitnessDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                FitnessDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_0_1)
                .addCallback(object : RoomDatabase.Callback() {
                    override fun onCreate(database: SupportSQLiteDatabase) {
                        DatabaseIntegrity.install(database)
                    }

                    override fun onOpen(database: SupportSQLiteDatabase) {
                        // Keep SQLite-side guards present after a safe upgrade or restored DB.
                        DatabaseIntegrity.install(database)
                    }
                })
                // Intentionally no fallbackToDestructiveMigration(): app data is never dropped
                // to recover from an unknown schema version.
                .build()
                .also { instance = it }
        }
    }
}
