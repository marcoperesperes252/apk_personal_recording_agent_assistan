package com.localstudy.assistant.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey val id: String,
    val title: String,
    val pdfPath: String,
    val importedAt: Long,
    val text: String = "",
    val pageCount: Int = 0,
)
