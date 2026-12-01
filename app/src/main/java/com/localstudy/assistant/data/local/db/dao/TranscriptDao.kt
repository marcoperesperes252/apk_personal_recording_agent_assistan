package com.localstudy.assistant.data.local.db.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Upsert
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import com.localstudy.assistant.data.local.db.entity.SegmentEntity
import com.localstudy.assistant.data.local.db.entity.TranscriptEntity
import kotlinx.coroutines.flow.Flow

data class TranscriptWithSegments(
    @Embedded val transcript: TranscriptEntity,
    @Relation(parentColumn = "id", entityColumn = "transcriptId")
    val segments: List<SegmentEntity>,
)

@Dao
interface TranscriptDao {

    @Transaction
    @Query("SELECT * FROM transcripts WHERE recordingId = :recordingId LIMIT 1")
    fun observeByRecording(recordingId: String): Flow<TranscriptWithSegments?>

    @Upsert
    suspend fun upsertTranscript(transcript: TranscriptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegments(segments: List<SegmentEntity>)

    @Query("DELETE FROM segments WHERE transcriptId = :transcriptId")
    suspend fun deleteSegments(transcriptId: String)

    @Transaction
    suspend fun save(transcript: TranscriptEntity, segments: List<SegmentEntity>) {
        upsertTranscript(transcript)
        deleteSegments(transcript.id)
        insertSegments(segments)
    }
}
