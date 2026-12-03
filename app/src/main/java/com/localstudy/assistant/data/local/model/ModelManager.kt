package com.localstudy.assistant.data.local.model

import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordina la descarga de los modelos del catálogo.
 *
 * El estado de cada modelo se deriva del fichero en disco y del trabajo de WorkManager
 * asociado, de forma que la UI refleja lo que ocurre aunque la app se cierre y vuelva
 * a abrir.
 */
@Singleton
class ModelManager @Inject constructor(
    private val downloader: ModelDownloader,
    private val workManager: WorkManager,
    private val advisor: ModelAdvisor,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _states = MutableStateFlow<Map<String, ModelState>>(emptyMap())

    /** Estado actual de cada modelo del catálogo, indexado por su id. */
    val states: StateFlow<Map<String, ModelState>> = _states.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)

    /** Último error al operar con las descargas, o `null` si no hubo ninguno. */
    val error: StateFlow<String?> = _error.asStateFlow()

    init {
        scope.launch {
            try {
                workManager.getWorkInfosByTagFlow(TAG_DOWNLOAD).collect { infos ->
                    _states.value = ModelCatalog.entries.associate { spec ->
                        val info = infos.firstOrNull { work ->
                            work.tags.contains(uniqueWorkName(spec.id))
                        }
                        spec.id to resolveState(spec, info)
                    }
                }
            } catch (error: Exception) {
                _error.value = error.message ?: "No se pudo consultar el estado de las descargas"
            }
        }
    }

    /** Descarta el último error mostrado en la interfaz. */
    fun clearError() {
        _error.value = null
    }

    /** Estado de un modelo concreto. */
    fun stateOf(spec: ModelSpec): ModelState = _states.value[spec.id] ?: ModelState.NotDownloaded

    /** Encola la descarga. Si ya había una descarga pausada, continúa desde el `.part`. */
    fun startDownload(spec: ModelSpec) {
        val assessment = advisor.assess(spec)
        if (!assessment.canDownload) {
            _error.value = assessment.reason
                ?: "El modelo no es compatible con este dispositivo"
            return
        }

        val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .setInputData(workDataOf(ModelDownloadWorker.KEY_MODEL_ID to spec.id))
            .addTag(TAG_DOWNLOAD)
            .addTag(uniqueWorkName(spec.id))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        try {
            workManager.enqueueUniqueWork(
                uniqueWorkName(spec.id),
                ExistingWorkPolicy.REPLACE,
                request,
            )
        } catch (error: Exception) {
            _error.value = error.message ?: "No se pudo iniciar la descarga"
        }
    }

    /**
     * Detiene la descarga conservando el fichero parcial.
     *
     * WorkManager no tiene pausa explícita: cancelar el trabajo y volver a encolarlo
     * reanuda la descarga desde el último byte gracias a la petición `Range`.
     */
    fun pauseDownload(spec: ModelSpec) {
        try {
            workManager.cancelUniqueWork(uniqueWorkName(spec.id))
        } catch (error: Exception) {
            _error.value = error.message ?: "No se pudo pausar la descarga"
        }
    }

    /** Elimina el modelo del dispositivo y cualquier descarga parcial. */
    fun deleteModel(spec: ModelSpec) {
        try {
            workManager.cancelUniqueWork(uniqueWorkName(spec.id))
        } catch (error: Exception) {
            _error.value = error.message ?: "No se pudo cancelar la descarga"
        }
        downloader.delete(spec)
    }

    /** Ruta del modelo instalado, o `null` si todavía no está. */
    fun installedPath(spec: ModelSpec): String? = downloader.installedPath(spec)

    private fun resolveState(spec: ModelSpec, info: WorkInfo?): ModelState {
        val installed = downloader.installedPath(spec)
        if (installed != null) {
            return ModelState.Downloaded(installed, spec.sizeBytes)
        }
        if (info == null) return ModelState.NotDownloaded

        val downloaded = info.progress.getLong(ModelDownloadWorker.KEY_DOWNLOADED, 0L)
        return when (info.state) {
            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> ModelState.NotDownloaded
            WorkInfo.State.RUNNING -> ModelState.Downloading(downloaded, spec.sizeBytes)
            WorkInfo.State.SUCCEEDED -> ModelState.Failed("El modelo no está disponible en disco")
            WorkInfo.State.FAILED -> ModelState.Failed(
                info.outputData.getString(ModelDownloadWorker.KEY_ERROR) ?: "Falló la descarga",
            )
            WorkInfo.State.CANCELLED -> ModelState.Paused(downloaded)
        }
    }

    private fun uniqueWorkName(modelId: String): String = "$TAG_DOWNLOAD-$modelId"

    private companion object {
        const val TAG_DOWNLOAD = "model_download"
    }
}
