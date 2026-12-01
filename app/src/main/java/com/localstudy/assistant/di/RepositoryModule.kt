package com.localstudy.assistant.di

import com.localstudy.assistant.data.repository.AudioRepositoryImpl
import com.localstudy.assistant.data.repository.DocumentRepositoryImpl
import com.localstudy.assistant.data.repository.QuizRepositoryImpl
import com.localstudy.assistant.domain.repository.AudioRepository
import com.localstudy.assistant.domain.repository.DocumentRepository
import com.localstudy.assistant.domain.repository.QuizRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    abstract fun bindAudioRepository(implementation: AudioRepositoryImpl): AudioRepository

    @Binds
    abstract fun bindDocumentRepository(implementation: DocumentRepositoryImpl): DocumentRepository

    @Binds
    abstract fun bindQuizRepository(implementation: QuizRepositoryImpl): QuizRepository
}
