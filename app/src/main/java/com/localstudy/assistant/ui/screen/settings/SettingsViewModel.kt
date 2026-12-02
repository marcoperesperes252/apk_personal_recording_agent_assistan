package com.localstudy.assistant.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localstudy.assistant.data.local.model.ModelCatalog
import com.localstudy.assistant.data.local.model.ModelManager
import com.localstudy.assistant.data.local.model.ModelSpec
import com.localstudy.assistant.data.local.model.ModelState
import com.localstudy.assistant.data.local.prefs.AppPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val modelManager: ModelManager,
    private val appPreferences: AppPreferences,
) : ViewModel() {

    /** Catálogo de modelos disponibles para descargar. */
    val catalog: List<ModelSpec> = ModelCatalog.entries

    /** Estado de descarga de cada modelo, indexado por su id. */
    val modelStates: StateFlow<Map<String, ModelState>> = modelManager.states

    /** Último error de descarga, para mostrarlo como aviso. */
    val error: StateFlow<String?> = modelManager.error

    fun clearError() = modelManager.clearError()

    /** Duración máxima de grabación, en minutos. */
    val maxRecordingMinutes: StateFlow<Int> = appPreferences.maxRecordingMinutes
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 120,
        )

    /** Modelo de transcripción elegido por la persona usuaria. */
    val selectedSttModelId: StateFlow<String?> = appPreferences.selectedSttModelId
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    /** Modelo de lenguaje elegido por la persona usuaria. */
    val selectedLlmModelId: StateFlow<String?> = appPreferences.selectedLlmModelId
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    fun stateOf(spec: ModelSpec): ModelState =
        modelStates.value[spec.id] ?: ModelState.NotDownloaded

    fun download(spec: ModelSpec) = modelManager.startDownload(spec)

    fun pause(spec: ModelSpec) = modelManager.pauseDownload(spec)

    fun delete(spec: ModelSpec) = modelManager.deleteModel(spec)

    fun selectSttModel(modelId: String?) {
        viewModelScope.launch { appPreferences.setSelectedSttModel(modelId) }
    }

    fun selectLlmModel(modelId: String?) {
        viewModelScope.launch { appPreferences.setSelectedLlmModel(modelId) }
    }

    fun setMaxRecordingMinutes(minutes: Int) {
        viewModelScope.launch { appPreferences.setMaxRecordingMinutes(minutes) }
    }
}
