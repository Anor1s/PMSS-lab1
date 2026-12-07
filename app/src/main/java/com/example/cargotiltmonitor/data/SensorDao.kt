package com.example.cargotiltmonitor.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SensorDao {
    @Insert
    suspend fun insert(record: SensorRecord)

    @Query("SELECT * FROM sensor_record ORDER BY id DESC LIMIT :n")
    fun observeLast(n: Int): Flow<List<SensorRecord>>

    // Залишає лише keep найновіших записів (захист від переповнення пам'яті телефону)
    @Query("DELETE FROM sensor_record WHERE id NOT IN (SELECT id FROM sensor_record ORDER BY id DESC LIMIT :keep)")
    suspend fun trim(keep: Int)

    @Query("DELETE FROM sensor_record")
    suspend fun clear()
}