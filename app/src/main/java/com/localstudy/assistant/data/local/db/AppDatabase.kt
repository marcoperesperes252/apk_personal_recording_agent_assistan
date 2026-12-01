package com.localstudy.assistant.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.localstudy.assistant.data.local.db.dao.DocumentDao
import com.localstudy.assistant.data.local.db.dao.QuizDao
import com.localstudy.assistant.data.local.db.dao.RecordingDao
import com.localstudy.assistant.data.local.db.dao.TranscriptDao
import com.localstudy.assistant.data.local.db.entity.DocumentEntity
import com.localstudy.assistant.data.local.db.entity.QuizEntity
import com.localstudy.assistant.data.local.db.entity.RecordingEntity
import com.localstudy.assistant.data.local.db.entity.SegmentEntity
import com.localstudy.assistant.data.local.db.entity.TranscriptEntity

@Database(
    entities = [
        RecordingEntity::class,
        TranscriptEntity::class,
        SegmentEntity::class,
        DocumentEntity::class,
        QuizEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao
    abstract fun transcriptDao(): TranscriptDao
    abstract fun documentDao(): DocumentDao
    abstract fun quizDao(): QuizDao

    companion object {
        const val NAME = "local_study.db"
    }
}
