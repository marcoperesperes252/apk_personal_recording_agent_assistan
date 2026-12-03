package com.localstudy.assistant.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    version = 3,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao
    abstract fun transcriptDao(): TranscriptDao
    abstract fun documentDao(): DocumentDao
    abstract fun quizDao(): QuizDao

    companion object {
        const val NAME = "local_study.db"

        /** Añade el resumen de transcripciones y el texto extraído de los PDF. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE transcripts ADD COLUMN summary TEXT NOT NULL DEFAULT ''",
                )
                database.execSQL(
                    "ALTER TABLE documents ADD COLUMN text TEXT NOT NULL DEFAULT ''",
                )
                database.execSQL(
                    "ALTER TABLE documents ADD COLUMN pageCount INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        /** Permite que un cuestionario use uno o varios PDFs como fuente. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE quizzes ADD COLUMN documentIdsJson TEXT NOT NULL DEFAULT '[]'",
                )
                database.execSQL(
                    "UPDATE quizzes SET documentIdsJson = '[\"' || documentId || '\"]'",
                )
            }
        }
    }
}
