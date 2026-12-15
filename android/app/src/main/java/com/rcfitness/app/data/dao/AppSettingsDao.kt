package com.rcfitness.app.data.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.rcfitness.app.data.entities.AppSettingsEntity

@Dao
interface AppSettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = :id LIMIT 1")
    fun getById(id: Int): AppSettingsEntity?

    @Upsert
    fun upsert(settings: AppSettingsEntity)
}
