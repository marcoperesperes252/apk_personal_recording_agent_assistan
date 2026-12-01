package com.localstudy.assistant.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.localstudy.assistant.domain.model.RecordingStatus

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long,
    val durationMs: Long,
    val audioPath: String,
    val status: RecordingStatus,
)
