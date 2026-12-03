package com.localstudy.assistant.data.transcription

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.localstudy.assistant.R
import com.localstudy.assistant.data.local.model.ModelCatalog
import com.localstudy.assistant.data.local.model.ModelManager
import com.localstudy.assistant.data.local.model.ModelType
import com.localstudy.assistant.data.local.prefs.AppPreferences
import com.localstudy.assistant.domain.model.RecordingStatus
import com.localstudy.assistant.domain.model.Transcript
import com.localstudy.assistant.domain.model.TranscriptSegment
import com.localstudy.assistant.domain.repository.AudioRepository
import com.localstudy.assistant.engine.SummaryEngine
import com.localstudy.assistant.engine.WhisperEngine
import com.localstudy.assistant.ui.MainActivity
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

@HiltWorker
class TranscriptionWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val audioRepository: AudioRepository,
    private val modelManager: ModelManager,
    private val whisperEngine: WhisperEngine,
    private val summaryEngine: SummaryEngine,
    private val appPreferences: AppPreferences,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val recordingId = inputData.getString(KEY_RECORDING_ID) ?: return Result.failure()
        if (!appPreferences.autoTranscribe.first()) return Result.success()

        val recording = audioRepository.observeRecording(recordingId).first()
            ?: return Result.success()
        if (recording.status == RecordingStatus.TRANSCRIBING) return Result.success()
        if (recording.status == RecordingStatus.SUMMARIZED) return Result.success()

        var transcript = audioRepository.observeTranscript(recordingId).first()
        if (transcript == null) {
            if (recording.status == RecordingStatus.ERROR) return Result.success()
            val spec = runCatching {
                val modelId = appPreferences.selectedSttModelId.first()
                    ?: ModelCatalog.WHISPER_TINY.id
                ModelCatalog.byId(modelId)
                    ?.takeIf { it.type == ModelType.STT }
                    ?: ModelCatalog.WHISPER_TINY
            }.getOrDefault(ModelCatalog.WHISPER_TINY)
            val modelPath = modelManager.installedPath(spec) ?: return Result.success()

            // Evita que la transcripción manual y la automática procesen el mismo
            // audio dos veces (la segunda esperaría al motor y repetiría el trabajo).
            if (!audioRepository.tryMarkTranscribing(recordingId)) return Result.success()

            createChannel()
            setForeground(foregroundInfo(recording.title, 0))

            try {
                whisperEngine.loadModel(modelPath, language = "es")
                var lastProgress = -1
                val result = whisperEngine.transcribe(recording.audioPath) { progress ->
                    val percent = (progress.coerceIn(0f, 1f) * 100).toInt()
                    if (percent >= lastProgress + 5 || percent == 100) {
                        lastProgress = percent
                        notifyProgress(recording.title, percent)
                    }
                }
                if (result.text.isBlank()) {
                    audioRepository.updateStatus(recordingId, RecordingStatus.ERROR)
                    cancelNotification()
                    return Result.success()
                }
                transcript = Transcript(
                    id = "transcript-$recordingId",
                    recordingId = recordingId,
                    language = result.language,
                    fullText = result.text,
                    segments = result.segments.map {
                        TranscriptSegment(it.startMs, it.endMs, it.text)
                    },
                )
                audioRepository.saveTranscript(transcript)
                audioRepository.updateStatus(recordingId, RecordingStatus.TRANSCRIBED)
            } catch (error: CancellationException) {
                withContext(NonCancellable) {
                    audioRepository.updateStatus(recordingId, RecordingStatus.RECORDED)
                }
                cancelNotification()
                throw error
            } catch (error: Exception) {
                audioRepository.updateStatus(recordingId, RecordingStatus.ERROR)
                cancelNotification()
                return Result.failure()
            }
        }

        if (transcript.summary.isBlank() && appPreferences.autoSummary.first()) {
            val summary = runCatching {
                summaryEngine.summarize(transcript.fullText).text
            }.getOrDefault("")
            if (summary.isNotBlank()) {
                transcript = transcript.copy(summary = summary)
                audioRepository.saveTranscript(transcript)
            }
            audioRepository.updateStatus(
                recordingId,
                if (transcript.summary.isBlank()) {
                    RecordingStatus.TRANSCRIBED
                } else {
                    RecordingStatus.SUMMARIZED
                },
            )
        } else if (transcript.summary.isNotBlank()) {
            audioRepository.updateStatus(recordingId, RecordingStatus.SUMMARIZED)
        }

        cancelNotification()
        return Result.success()
    }

    private fun foregroundInfo(title: String, progress: Int): ForegroundInfo {
        val notification = buildNotification(title, progress)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(title: String, progress: Int): android.app.Notification {
        val contentIntent = PendingIntent.getActivity(
            applicationContext,
            0,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle("Transcribiendo en el dispositivo")
            .setContentText(title)
            .setSmallIcon(R.drawable.ic_mic_notification)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setSilent(true)
            .setProgress(100, progress, progress <= 0)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun notifyProgress(title: String, progress: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            NotificationManagerCompat.from(applicationContext)
                .notify(NOTIFICATION_ID, buildNotification(title, progress))
        }
    }

    private fun cancelNotification() {
        runCatching {
            NotificationManagerCompat.from(applicationContext).cancel(NOTIFICATION_ID)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Transcripción automática",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Progreso del procesamiento local de las grabaciones"
            setShowBadge(false)
        }
        applicationContext.getSystemService(NotificationManager::class.java)
            ?.createNotificationChannel(channel)
    }

    companion object {
        const val KEY_RECORDING_ID = "recording_id"
        private const val CHANNEL_ID = "transcription"
        private const val NOTIFICATION_ID = 2001
    }
}
