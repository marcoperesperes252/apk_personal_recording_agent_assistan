package com.localstudy.assistant.data.local.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private object PrefKeys {
    val MAX_RECORDING_MINUTES = intPreferencesKey("max_recording_minutes")
    val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    val SELECTED_STT_MODEL = stringPreferencesKey("selected_stt_model")
    val SELECTED_LLM_MODEL = stringPreferencesKey("selected_llm_model")
    val SELECTED_TTS_MODEL = stringPreferencesKey("selected_tts_model")
    val SELECTED_VAD_MODEL = stringPreferencesKey("selected_vad_model")
    val AUTO_TRANSCRIBE = booleanPreferencesKey("auto_transcribe")
    val AUTO_SUMMARY = booleanPreferencesKey("auto_summary")
}

@Singleton
class AppPreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val maxRecordingMinutes: Flow<Int> = dataStore.data.map { prefs ->
        prefs[PrefKeys.MAX_RECORDING_MINUTES] ?: DEFAULT_MAX_RECORDING_MINUTES
    }

    val onboardingCompleted: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[PrefKeys.ONBOARDING_COMPLETED] ?: false
    }

    val selectedSttModelId: Flow<String?> = dataStore.data.map { prefs ->
        prefs[PrefKeys.SELECTED_STT_MODEL]
    }

    val selectedLlmModelId: Flow<String?> = dataStore.data.map { prefs ->
        prefs[PrefKeys.SELECTED_LLM_MODEL]
    }

    val selectedTtsModelId: Flow<String?> = dataStore.data.map { prefs ->
        prefs[PrefKeys.SELECTED_TTS_MODEL]
    }

    val selectedVadModelId: Flow<String?> = dataStore.data.map { prefs ->
        prefs[PrefKeys.SELECTED_VAD_MODEL]
    }

    val autoTranscribe: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[PrefKeys.AUTO_TRANSCRIBE] ?: true
    }

    val autoSummary: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[PrefKeys.AUTO_SUMMARY] ?: true
    }

    suspend fun setAutoTranscribe(value: Boolean) {
        dataStore.edit { prefs -> prefs[PrefKeys.AUTO_TRANSCRIBE] = value }
    }

    suspend fun setAutoSummary(value: Boolean) {
        dataStore.edit { prefs -> prefs[PrefKeys.AUTO_SUMMARY] = value }
    }

    suspend fun setMaxRecordingMinutes(value: Int) {
        require(value > 0) { "La duración máxima debe ser positiva" }
        dataStore.edit { prefs -> prefs[PrefKeys.MAX_RECORDING_MINUTES] = value }
    }

    suspend fun setOnboardingCompleted(value: Boolean) {
        dataStore.edit { prefs -> prefs[PrefKeys.ONBOARDING_COMPLETED] = value }
    }

    suspend fun setSelectedSttModel(modelId: String?) {
        dataStore.edit { prefs ->
            if (modelId == null) prefs.remove(PrefKeys.SELECTED_STT_MODEL)
            else prefs[PrefKeys.SELECTED_STT_MODEL] = modelId
        }
    }

    suspend fun setSelectedLlmModel(modelId: String?) {
        dataStore.edit { prefs ->
            if (modelId == null) prefs.remove(PrefKeys.SELECTED_LLM_MODEL)
            else prefs[PrefKeys.SELECTED_LLM_MODEL] = modelId
        }
    }

    suspend fun setSelectedTtsModel(modelId: String?) {
        dataStore.edit { prefs ->
            if (modelId == null) prefs.remove(PrefKeys.SELECTED_TTS_MODEL)
            else prefs[PrefKeys.SELECTED_TTS_MODEL] = modelId
        }
    }

    suspend fun setSelectedVadModel(modelId: String?) {
        dataStore.edit { prefs ->
            if (modelId == null) prefs.remove(PrefKeys.SELECTED_VAD_MODEL)
            else prefs[PrefKeys.SELECTED_VAD_MODEL] = modelId
        }
    }

    private companion object {
        const val DEFAULT_MAX_RECORDING_MINUTES = 120
    }
}
