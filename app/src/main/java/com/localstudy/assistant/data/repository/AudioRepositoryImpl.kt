package com.localstudy.assistant.data.repository

import com.localstudy.assistant.data.local.db.dao.RecordingDao
import com.localstudy.assistant.data.local.db.dao.TranscriptDao
import com.localstudy.assistant.data.local.db.entity.toDomain
import com.localstudy.assistant.data.local.db.entity.toEntity
import com.localstudy.assistant.data.local.db.entity.toSegmentEntities
import com.localstudy.assistant.domain.model.Recording
import com.localstudy.assistant.domain.model.RecordingStatus
import com.localstudy.assistant.domain.model.Transcript
import com.localstudy.assistant.domain.repository.AudioRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioRepositoryImpl @Inject constructor(
    private val recordingDao: RecordingDao,
    private val transcriptDao: TranscriptDao,
) : AudioRepository {

    override fun observeRecordings(): Flow<List<Recording>> =
        recordingDao.observeAll().map { recordings -> recordings.map { it.toDomain() } }

    override fun observeRecording(recordingId: String): Flow<Recording?> =
        recordingDao.observeById(recordingId).map { it?.toDomain() }

    override fun observeTranscript(recordingId: String): Flow<Transcript?> =
        transcriptDao.observeByRecording(recordingId).map { row ->
            row?.transcript?.toDomain(row.segments)
        }

    override suspend fun saveRecording(recording: Recording) {
        recordingDao.upsert(recording.toEntity())
    }

    override suspend fun updateStatus(recordingId: String, status: RecordingStatus) {
        recordingDao.updateStatus(recordingId, status)
    }

    override suspend fun tryMarkTranscribing(recordingId: String): Boolean =
        recordingDao.updateStatusIfDifferent(recordingId, RecordingStatus.TRANSCRIBING) > 0

    override suspend fun deleteRecording(recordingId: String) {
        recordingDao.deleteById(recordingId)
    }

    override suspend fun saveTranscript(transcript: Transcript) {
        transcriptDao.save(transcript.toEntity(), transcript.toSegmentEntities())
    }
}
