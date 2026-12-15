package com.rcfitness.app.data.repository

import com.rcfitness.app.data.FitnessDatabase
import com.rcfitness.app.data.dao.AppSettingsDao
import com.rcfitness.app.data.entities.AppSettingsEntity
import com.rcfitness.app.data.entities.toEntity
import com.rcfitness.app.data.entities.toModel
import com.rcfitness.app.data.model.NativeAppSettings
import java.util.concurrent.Callable

/** The only read/write path for the singleton, Room-backed app preferences row. */
class SettingsRepository(
    private val database: FitnessDatabase,
    private val settings: AppSettingsDao = database.appSettingsDao(),
    private val currentTimeMillis: () -> Long = System::currentTimeMillis
) {
    fun getOrCreateDefaults(): NativeAppSettings = database.runInTransaction(Callable {
        val stored = settings.getById(AppSettingsEntity.SINGLETON_ID)
        if (stored != null) {
            stored.toModel()
        } else {
            val defaults = NativeAppSettings.defaults(currentTimeMillis())
            settings.upsert(defaults.toEntity())
            defaults
        }
    })

    fun save(input: NativeAppSettings): NativeAppSettings {
        validate(input)
        val saved = input.copy(updatedAt = currentTimeMillis())
        database.runInTransaction(Callable {
            settings.upsert(saved.toEntity())
        })
        return saved
    }

    private fun validate(input: NativeAppSettings) {
        require(input.updatedAt >= 0) { "Settings timestamp must be non-negative." }
        input.bodyMassKg?.let { WorkoutRepository.requireBodyMass(it) }
        require(input.mapStyleId == null || input.mapStyleId.length <= MAX_MAP_STYLE_ID_LENGTH) {
            "Map style id is too long."
        }
    }

    companion object {
        private const val MAX_MAP_STYLE_ID_LENGTH = 256
    }
}
