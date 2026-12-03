package com.localstudy.assistant.data.local.db.dao

import androidx.room.Dao
import androidx.room.Upsert
import androidx.room.Query
import com.localstudy.assistant.data.local.db.entity.QuizEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface QuizDao {

    @Query("SELECT * FROM quizzes ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<QuizEntity>>

    @Query(
        "SELECT * FROM quizzes WHERE documentId = :documentId " +
            "OR documentIdsJson LIKE '%\"' || :documentId || '\"%' ORDER BY createdAt DESC",
    )
    fun observeByDocument(documentId: String): Flow<List<QuizEntity>>

    @Upsert
    suspend fun upsert(quiz: QuizEntity)

    @Query("DELETE FROM quizzes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query(
        "DELETE FROM quizzes WHERE documentId = :documentId " +
            "OR documentIdsJson LIKE '%\"' || :documentId || '\"%'",
    )
    suspend fun deleteByDocument(documentId: String)
}
