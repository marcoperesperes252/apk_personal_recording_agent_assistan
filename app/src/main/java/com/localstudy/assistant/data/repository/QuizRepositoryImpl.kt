package com.localstudy.assistant.data.repository

import com.localstudy.assistant.data.local.db.dao.QuizDao
import com.localstudy.assistant.data.local.db.entity.toDomain
import com.localstudy.assistant.data.local.db.entity.toEntity
import com.localstudy.assistant.domain.model.Quiz
import com.localstudy.assistant.domain.repository.QuizRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class QuizRepositoryImpl @Inject constructor(
    private val quizDao: QuizDao,
) : QuizRepository {

    override fun observeQuizzes(): Flow<List<Quiz>> =
        quizDao.observeAll().map { quizzes -> quizzes.map { it.toDomain() } }

    override fun observeQuizzesForDocument(documentId: String): Flow<List<Quiz>> =
        quizDao.observeByDocument(documentId).map { quizzes -> quizzes.map { it.toDomain() } }

    override suspend fun saveQuiz(quiz: Quiz) {
        quizDao.upsert(quiz.toEntity())
    }

    override suspend fun deleteQuiz(quizId: String) {
        quizDao.deleteById(quizId)
    }

    override suspend fun deleteQuizzesForDocument(documentId: String) {
        quizDao.deleteByDocument(documentId)
    }
}
