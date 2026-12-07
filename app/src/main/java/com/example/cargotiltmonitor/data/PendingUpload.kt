package com.example.cargotiltmonitor.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

// Черга відправки: замір, який не вдалося надіслати в хмару (немає мережі / помилка)
@Entity(tableName = "pending_upload")
data class PendingUpload(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val x: Float,
    val y: Float,
    val z: Float,
    val tilt: Float,
    val timestamp: Long
)

@Dao
interface PendingDao {
    @Insert
    suspend fun insert(item: PendingUpload)

    @Query("SELECT * FROM pending_upload ORDER BY id ASC LIMIT :n")
    suspend fun oldest(n: Int): List<PendingUpload>

    @Query("DELETE FROM pending_upload WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM pending_upload")
    fun observeCount(): Flow<Int>

    @Query("DELETE FROM pending_upload WHERE id NOT IN (SELECT id FROM pending_upload ORDER BY id DESC LIMIT :keep)")
    suspend fun trim(keep: Int)
}