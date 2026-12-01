package com.localstudy.assistant.data.local.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.localstudy.assistant.data.local.db.entity.RecordingEntity
import com.localstudy.assistant.data.local.db.entity.SegmentEntity
import com.localstudy.assistant.data.local.db.entity.TranscriptEntity
import com.localstudy.assistant.domain.model.RecordingStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseTest {

    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun savingTranscriptPersistsSegments() = runBlocking {
        database.recordingDao().upsert(
            RecordingEntity(
                id = "rec-1",
                title = "Clase de prueba",
                createdAt = 1L,
                durationMs = 1_000L,
                audioPath = "/data/rec-1.wav",
                status = RecordingStatus.RECORDED,
            ),
        )

        database.transcriptDao().save(
            TranscriptEntity(
                id = "tr-1",
                recordingId = "rec-1",
                fullText = "Hola, mundo.",
                language = "es",
            ),
            listOf(
                SegmentEntity(
                    transcriptId = "tr-1",
                    startMs = 0,
                    endMs = 500,
                    text = "Hola,",
                ),
                SegmentEntity(
                    transcriptId = "tr-1",
                    startMs = 500,
                    endMs = 1_000,
                    text = "mundo.",
                ),
            ),
        )

        val row = database.transcriptDao().observeByRecording("rec-1").first()

        assertEquals("Hola, mundo.", row?.transcript?.fullText)
        assertEquals(2, row?.segments?.size)
    }

    @Test
    fun deletingRecordingCascadesToTranscriptAndSegments() = runBlocking {
        database.recordingDao().upsert(
            RecordingEntity(
                id = "rec-1",
                title = "Clase de prueba",
                createdAt = 1L,
                durationMs = 1_000L,
                audioPath = "/data/rec-1.wav",
                status = RecordingStatus.TRANSCRIBED,
            ),
        )
        database.transcriptDao().save(
            TranscriptEntity(
                id = "tr-1",
                recordingId = "rec-1",
                fullText = "Hola.",
                language = "es",
            ),
            listOf(
                SegmentEntity(
                    transcriptId = "tr-1",
                    startMs = 0,
                    endMs = 1_000,
                    text = "Hola.",
                ),
            ),
        )

        database.recordingDao().deleteById("rec-1")

        assertNull(database.transcriptDao().observeByRecording("rec-1").first())
        assertEquals(0, database.recordingDao().observeAll().first().size)
    }
}
