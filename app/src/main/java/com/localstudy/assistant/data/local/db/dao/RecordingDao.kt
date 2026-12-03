package com.localstudy.assistant.data.local.db.dao

import androidx.room.Dao
import androidx.room.Upsert
import androidx.room.Query
import com.localstudy.assistant.data.local.db.entity.RecordingEntity
import com.localstudy.assistant.domain.model.RecordingStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordingDao {

    @Query("SELECT * FROM recordings ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE id = :id")
    fun observeById(id: String): Flow<RecordingEntity?>

    @Upsert
    suspend fun upsert(recording: RecordingEntity)

    @Query("UPDATE recordings SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: RecordingStatus)

    /**
     * Marca la grabación como transcribiendo solo si nadie más lo hizo todavía.
     * Devuelve las filas modificadas: 0 significa que otra tarea ya la tomó.
     */
    @Query("UPDATE recordings SET status = :status WHERE id = :id AND status != :status")
    suspend fun updateStatusIfDifferent(id: String, status: RecordingStatus): Int

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteById(id: String)
}
