package com.localstudy.assistant.ui.screen.setup

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localstudy.assistant.data.local.model.ModelAdvisor
import com.localstudy.assistant.data.local.model.ModelManager
import com.localstudy.assistant.data.local.model.ModelSpec
import com.localstudy.assistant.data.local.model.ModelState
import com.localstudy.assistant.data.local.model.ModelType
import com.localstudy.assistant.data.local.prefs.AppPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

data class RequiredModel(
    val spec: ModelSpec,
    val label: String,
)

data class ModelSetupUiState(
    val checking: Boolean = true,
    val visible: Boolean = false,
    val required: List<RequiredModel> = emptyList(),
    val states: Map<String, ModelState> = emptyMap(),
    val installedIds: Set<String> = emptySet(),
    val started: Boolean = false,
    val error: String? = null,
) {
    val totalBytes: Long = required.sumOf { it.spec.sizeBytes }

    val downloadedBytes: Long = required.sumOf { item ->
        val id = item.spec.id
        if (id in installedIds) {
            item.spec.sizeBytes
        } else {
            when (val state = states[id]) {
                is ModelState.Downloading -> state.bytesDownloaded.coerceAtMost(item.spec.sizeBytes)
                is ModelState.Paused -> state.bytesDownloaded.coerceAtMost(item.spec.sizeBytes)
                else -> 0L
            }
        }
    }

    val progress: Float = if (totalBytes <= 0L) {
        0f
    } else {
        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    }

    val hasFailure: Boolean = required.any { states[it.spec.id] is ModelState.Failed }

    val isDownloading: Boolean = required.any { states[it.spec.id] is ModelState.Downloading }
}

@HiltViewModel
class ModelSetupViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val modelManager: ModelManager,
    private val advisor: ModelAdvisor,
    private val preferences: AppPreferences,
) : ViewModel() {

    private val requiredModels: List<RequiredModel> = buildList {
        advisor.recommendedStt()?.let { spec ->
            add(RequiredModel(spec, "Voz para transcribir"))
        }
        advisor.recommendedLlm()?.let { spec ->
            add(RequiredModel(spec, "Textos para resumir"))
        }
    }

    private val _uiState = MutableStateFlow(
        ModelSetupUiState(
            checking = true,
            required = requiredModels,
        ),
    )

    val uiState: StateFlow<ModelSetupUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val alreadyCompleted = runCatching {
                preferences.onboardingCompleted.first()
            }.getOrDefault(false)

            if (alreadyCompleted) {
                _uiState.update {
                    it.copy(
                        checking = false,
                        visible = false,
                        installedIds = installedIds(),
                    )
                }
                return@launch
            }

            val installed = installedIds()
            if (requiredModels.isEmpty() || requiredModels.all { it.spec.id in installed }) {
                markCompleted(installed)
                return@launch
            }

            _uiState.update {
                it.copy(
                    checking = false,
                    visible = true,
                    installedIds = installed,
                )
            }

            modelManager.states.collect { states ->
                val installedNow = installedIds()
                val hasActivity = requiredModels.any { item ->
                    when (states[item.spec.id]) {
                        is ModelState.Downloading,
                        is ModelState.Paused,
                        is ModelState.Failed,
                        -> true

                        else -> false
                    }
                }
                _uiState.update {
                    it.copy(
                        states = states,
                        installedIds = installedNow,
                        started = it.started || hasActivity,
                    )
                }
                if (requiredModels.all { it.spec.id in installedNow }) {
                    markCompleted(installedNow)
                }
            }
        }

        viewModelScope.launch {
            modelManager.error.collect { error ->
                if (error != null) {
                    _uiState.update {
                        it.copy(
                            error = "No se pudo completar la preparación. " +
                                "Revisa tu conexión e inténtalo de nuevo.",
                        )
                    }
                }
            }
        }
    }

    fun startSetup() {
        if (requiredModels.isEmpty()) {
            viewModelScope.launch { markCompleted(installedIds()) }
            return
        }

        if (!hasInternet()) {
            _uiState.update {
                it.copy(
                    error = "No hay conexión a internet. Conéctate a una red y " +
                        "vuelve a intentarlo.",
                )
            }
            return
        }

        val pending = requiredModels.filter {
            modelManager.installedPath(it.spec) == null
        }
        if (pending.isEmpty()) {
            viewModelScope.launch { markCompleted(installedIds()) }
            return
        }

        val requiredBytes = pending.sumOf { it.spec.sizeBytes }
        val availableBytes = advisor.device().availableStorageBytes
        if (availableBytes < requiredBytes + STORAGE_RESERVE_BYTES) {
            val missing = requiredBytes + STORAGE_RESERVE_BYTES - availableBytes
            _uiState.update {
                it.copy(
                    error = "No hay espacio suficiente. Libera al menos " +
                        "${formatMegabytes(missing)} y vuelve a intentarlo.",
                )
            }
            return
        }

        _uiState.update { it.copy(started = true, error = null) }

        viewModelScope.launch {
            requiredModels.firstOrNull { it.spec.type == ModelType.STT }?.let { item ->
                preferences.setSelectedSttModel(item.spec.id)
            }
            requiredModels.firstOrNull { it.spec.type == ModelType.LLM }?.let { item ->
                preferences.setSelectedLlmModel(item.spec.id)
            }
            pending.forEach { item ->
                if (modelManager.stateOf(item.spec) !is ModelState.Downloading) {
                    modelManager.startDownload(item.spec)
                }
            }
        }
    }

    fun cancelSetup() {
        requiredModels.forEach { item ->
            if (modelManager.installedPath(item.spec) == null) {
                modelManager.deleteModel(item.spec)
            }
        }
    }

    fun clearError() {
        modelManager.clearError()
        _uiState.update { it.copy(error = null) }
    }

    private suspend fun markCompleted(installed: Set<String>) {
        preferences.setOnboardingCompleted(true)
        _uiState.update {
            it.copy(
                checking = false,
                visible = false,
                installedIds = installed,
            )
        }
    }

    private fun installedIds(): Set<String> = requiredModels
        .mapNotNull { item ->
            if (modelManager.installedPath(item.spec) != null) item.spec.id else null
        }
        .toSet()

    private fun hasInternet(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun formatMegabytes(bytes: Long): String {
        val megabytes = (bytes / (1024.0 * 1024.0)).toLong().coerceAtLeast(1)
        return String.format(Locale.getDefault(), "%,d MB", megabytes)
    }

    private companion object {
        const val STORAGE_RESERVE_BYTES = 128L * 1024L * 1024L
    }
}
