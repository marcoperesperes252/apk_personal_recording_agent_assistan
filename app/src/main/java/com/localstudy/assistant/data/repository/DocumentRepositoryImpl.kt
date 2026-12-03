package com.localstudy.assistant.data.repository

import com.localstudy.assistant.data.local.db.dao.DocumentDao
import com.localstudy.assistant.data.local.db.entity.toDomain
import com.localstudy.assistant.data.local.db.entity.toEntity
import com.localstudy.assistant.domain.model.Document
import com.localstudy.assistant.domain.repository.DocumentRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DocumentRepositoryImpl @Inject constructor(
    private val documentDao: DocumentDao,
) : DocumentRepository {

    override fun observeDocuments(): Flow<List<Document>> =
        documentDao.observeAll().map { documents -> documents.map { it.toDomain() } }

    override fun observeDocument(documentId: String): Flow<Document?> =
        documentDao.observeById(documentId).map { it?.toDomain() }

    override suspend fun saveDocument(document: Document) {
        documentDao.upsert(document.toEntity())
    }

    override suspend fun deleteDocument(documentId: String) {
        documentDao.deleteById(documentId)
    }
}
