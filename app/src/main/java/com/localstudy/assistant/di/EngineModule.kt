package com.localstudy.assistant.di

import com.localstudy.assistant.engine.ExtractiveQuizGenerator
import com.localstudy.assistant.engine.ExtractiveSummaryEngine
import com.localstudy.assistant.engine.QuizGenerator
import com.localstudy.assistant.engine.SummaryEngine
import com.localstudy.assistant.engine.WhisperEngine
import com.localstudy.assistant.engine.WhisperEngineImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class EngineModule {

    @Binds
    @Singleton
    abstract fun bindWhisperEngine(implementation: WhisperEngineImpl): WhisperEngine

    @Binds
    @Singleton
    abstract fun bindSummaryEngine(implementation: ExtractiveSummaryEngine): SummaryEngine

    @Binds
    @Singleton
    abstract fun bindQuizGenerator(implementation: ExtractiveQuizGenerator): QuizGenerator
}
