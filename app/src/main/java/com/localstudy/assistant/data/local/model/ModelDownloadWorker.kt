package com.localstudy.assistant.data.local.model

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Descarga un modelo del catálogo, con barra de progreso en la notificación del sistema.
 *
 * Se ejecuta como trabajo de WorkManager para que sobreviva al cierre de la app y pueda
 * reintentarse con espera exponencial si falla la red.
 */
@HiltWorker
class ModelDownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val downloader: ModelDownloader,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val modelId = inputData.getString(KEY_MODEL_ID)
            ?: return Result.failure(workDataOf(KEY_ERROR to "Falta el identificador del modelo"))
        val spec = ModelCatalog.byId(modelId)
            ?: return Result.failure(workDataOf(KEY_ERROR to "El modelo $modelId no está en el catálogo"))

        setForeground(createForegroundInfo(spec))

        return try {
            val file = downloader.download(spec) { downloaded, total ->
                setProgress(workDataOf(KEY_DOWNLOADED to downloaded, KEY_TOTAL to total))
            }
            Result.success(workDataOf(KEY_PATH to file.absolutePath))
        } catch (integrity: IntegrityException) {
            Result.failure(workDataOf(KEY_ERROR to (integrity.message ?: "Fallo de integridad")))
        } catch (error: Exception) {
            if (runAttemptCount < MAX_ATTEMPTS) {
                Result.retry()
            } else {
                Result.failure(workDataOf(KEY_ERROR to (error.message ?: "Falló la descarga")))
            }
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val modelId = inputData.getString(KEY_MODEL_ID).orEmpty()
        val spec = ModelCatalog.byId(modelId)
        return createForegroundInfo(spec)
    }

    private fun createForegroundInfo(spec: ModelSpec?): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle("Descargando modelo")
            .setContentText(spec?.name ?: "Modelo")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        return ForegroundInfo(NOTIFICATION_ID, notification, serviceType)
    }

    companion object {
        const val KEY_MODEL_ID = "model_id"
        const val KEY_DOWNLOADED = "downloaded"
        const val KEY_TOTAL = "total"
        const val KEY_PATH = "path"
        const val KEY_ERROR = "error"

        const val CHANNEL_ID = "model_downloads"
        private const val NOTIFICATION_ID = 2001
        private const val MAX_ATTEMPTS = 3
    }
}
