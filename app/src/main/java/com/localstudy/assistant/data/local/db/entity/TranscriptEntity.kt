package com.localstudy.assistant.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "transcripts",
    indices = [Index(value = ["recordingId"])],
    foreignKeys = [
        ForeignKey(
            entity = RecordingEntity::class,
            parentColumns = ["id"],
            childColumns = ["recordingId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class TranscriptEntity(
    @PrimaryKey val id: String,
    val recordingId: String,
    val fullText: String,
    val language: String,
    val summary: String = "",
)
