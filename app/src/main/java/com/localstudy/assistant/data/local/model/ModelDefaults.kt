package com.localstudy.assistant.data.local.model

import com.localstudy.assistant.data.local.prefs.AppPreferences
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModelDefaults @Inject constructor(
    private val preferences: AppPreferences,
    private val advisor: ModelAdvisor,
) {

    suspend fun applyIfNeeded() {
        if (preferences.selectedSttModelId.first() == null) {
            advisor.recommendedStt()?.let { spec ->
                preferences.setSelectedSttModel(spec.id)
            }
        }
        if (preferences.selectedLlmModelId.first() == null) {
            advisor.recommendedLlm()?.let { spec ->
                preferences.setSelectedLlmModel(spec.id)
            }
        }
    }
}
