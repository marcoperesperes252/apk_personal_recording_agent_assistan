package com.localstudy.assistant.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(
    tableName = "quizzes",
    indices = [Index(value = ["documentId"])],
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class QuizEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val createdAt: Long,
    val questionsJson: String,
    val documentIdsJson: String = "[]",
)

/** DTO serializable para `QuizEntity.questionsJson`. Mantiene la serialización fuera del dominio. */
@Serializable
data class QuizQuestionDto(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
)
