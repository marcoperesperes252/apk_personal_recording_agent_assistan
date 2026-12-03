package com.localstudy.assistant.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.localstudy.assistant.R
import com.localstudy.assistant.data.local.prefs.AppPreferences
import com.localstudy.assistant.data.transcription.TranscriptionScheduler
import com.localstudy.assistant.domain.model.Recording
import com.localstudy.assistant.domain.model.RecordingState
import com.localstudy.assistant.domain.model.RecordingStatus
import com.localstudy.assistant.domain.repository.AudioRepository
import com.localstudy.assistant.engine.WavWriter
import com.localstudy.assistant.ui.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Servicio en primer plano que captura el micrófono y escribe un WAV PCM de 16 kHz mono.
 *
 * Se ejecuta en un servicio propio (y no en la Activity) para que la grabación sobreviva
 * al bloqueo de la pantalla y a la rotación. El audio se guarda en `filesDir/recordings`
 * y al terminar se registra en Room con estado [RecordingStatus.RECORDED].
 */
@AndroidEntryPoint
class RecordingService : Service() {

    @Inject
    lateinit var audioRepository: AudioRepository

    @Inject
    lateinit var session: RecordingSession

    @Inject
    lateinit var appPreferences: AppPreferences

    @Inject
    lateinit var transcriptionScheduler: TranscriptionScheduler

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var recordingJob: Job? = null
    private var notificationJob: Job? = null
    private var recordingCallback: AudioManager.AudioRecordingCallback? = null

    @Volatile
    private var activeRecorder: AudioRecord? = null

    @Volatile
    private var stopRequested = false

    @Volatile
    private var isForeground = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                startForegroundCompat()
                startRecording()
            }

            ACTION_STOP -> {
                if (recordingJob?.isActive == true) {
                    stopRequested = true
                    // AudioRecord.read() es bloqueante: hay que detenerlo para que el
                    // bucle salga aunque no lleguen más muestras del micrófono.
                    runCatching { activeRecorder?.stop() }
                } else {
                    stopForegroundCompat()
                    stopSelf()
                }
            }

            else -> {
                stopForegroundCompat()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Si el usuario cierra la app desde recientes, detenemos la captura para que
        // no quede una grabación ni una notificación fantasma.
        stopRequested = true
        runCatching { activeRecorder?.stop() }
        if (recordingJob?.isActive != true) {
            stopForegroundCompat()
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        stopRequested = true
        runCatching { activeRecorder?.stop() }
        recordingCallback?.let { callback ->
            runCatching {
                (getSystemService(Context.AUDIO_SERVICE) as? AudioManager)
                    ?.unregisterAudioRecordingCallback(callback)
            }
        }
        recordingCallback = null
        stopForegroundCompat()
        serviceScope.cancel()
        super.onDestroy()
    }

    // region Grabación

    private fun startRecording() {
        if (recordingJob?.isActive == true) return

        if (!hasRecordPermission()) {
            session.publish(RecordingState.Error("Falta el permiso de micrófono"))
            stopForegroundCompat()
            stopSelf()
            return
        }

        val recordingId = UUID.randomUUID().toString()
        val outputFile = File(
            File(filesDir, RECORDINGS_DIR).apply { mkdirs() },
            "$recordingId.wav",
        )
        stopRequested = false
        recordingStartedAtElapsed = SystemClock.elapsedRealtime()

        recordingJob = serviceScope.launch {
            var recorder: AudioRecord? = null
            var writer: WavWriter? = null
            var writtenBytes = 0L
            var failure: String? = null
            val startedAt = recordingStartedAtElapsed

            try {
                val maxMinutes = appPreferences.maxRecordingMinutes.first()
                val maxDurationMs = maxMinutes * 60_000L

                recorder = createAudioRecord()
                activeRecorder = recorder
                writer = WavWriter(outputFile, SAMPLE_RATE)
                recorder.startRecording()
                registerInterruptionListener()

                val minBufferSize = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    CHANNEL_CONFIG,
                    AUDIO_FORMAT,
                )
                // Un buffer de ~250 ms evita cortes sin aumentar demasiado la latencia.
                val bufferBytes = max(minBufferSize, SAMPLE_RATE * 2 / 4)
                val samples = ShortArray(bufferBytes / 2)
                val byteBuffer = ByteBuffer.allocate(bufferBytes).order(ByteOrder.LITTLE_ENDIAN)

                while (isActive && !stopRequested) {
                    val read = recorder.read(samples, 0, samples.size)
                    if (read < 0) {
                        if (!stopRequested) {
                            failure = "Error de captura de audio (código $read)"
                        }
                        break
                    }
                    if (read == 0) continue

                    byteBuffer.clear()
                    var sumOfSquares = 0.0
                    for (i in 0 until read) {
                        val sample = samples[i]
                        sumOfSquares += sample.toDouble() * sample.toDouble()
                        byteBuffer.putShort(sample)
                    }
                    writer.write(byteBuffer.array(), read * 2)
                    writtenBytes += read * 2

                    val rms = sqrt(sumOfSquares / read)
                    val amplitude = (rms / PEAK_NORMALIZATION).coerceIn(0.0, 1.0).toFloat()
                    val elapsed = SystemClock.elapsedRealtime() - startedAt

                    session.publish(
                        RecordingState.Recording(
                            recordingId = recordingId,
                            elapsedMs = elapsed,
                            amplitude = amplitude,
                            outputPath = outputFile.absolutePath,
                        ),
                    )

                    if (maxDurationMs > 0 && elapsed >= maxDurationMs) {
                        stopRequested = true
                    }
                }
            } catch (security: SecurityException) {
                failure = "Se revocó el permiso de micrófono"
            } catch (error: Exception) {
                failure = error.message ?: "Fallo inesperado al grabar"
            } finally {
                unregisterInterruptionListener()
                activeRecorder = null
                runCatching { recorder?.stop() }
                runCatching { recorder?.release() }
                runCatching { writer?.finalize() }
            }

            val elapsed = SystemClock.elapsedRealtime() - startedAt

            // NonCancellable: si el sistema destruye el servicio, el audio ya capturado
            // debe quedar registrado igualmente.
            withContext(NonCancellable) {
                if (writtenBytes > 0) {
                    persist(recordingId, outputFile, elapsed)
                } else {
                    outputFile.delete()
                }
            }

            when {
                failure != null -> session.publish(RecordingState.Error(failure))
                else -> session.publish(
                    RecordingState.Completed(
                        recordingId = recordingId,
                        durationMs = elapsed,
                        outputPath = outputFile.absolutePath,
                    ),
                )
            }

            stopForegroundCompat()
            stopSelf()
        }

        startNotificationTicker()
    }

    private fun createAudioRecord(): AudioRecord {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            throw SecurityException("Falta el permiso de micrófono")
        }
        val minBufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        if (minBufferSize <= 0) {
            throw IllegalStateException("El dispositivo no admite la captura a $SAMPLE_RATE Hz")
        }
        val bufferBytes = max(minBufferSize, SAMPLE_RATE * 2 / 4)
        return AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE,
            CHANNEL_CONFIG,
            AUDIO_FORMAT,
            bufferBytes,
        )
    }

    /**
     * Detecta que otra app o una llamada toma el micrófono. A partir de API 29 Android
     * notifica el cambio de configuración de captura; en versiones anteriores el error
     * se manifiesta como un `read` negativo, ya contemplado en el bucle principal.
     */
    private fun registerInterruptionListener() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val manager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val callback = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>) {
                if (configs.isNotEmpty() &&
                    configs.none { it.audioSource == MediaRecorder.AudioSource.MIC }
                ) {
                    stopRequested = true
                }
            }
        }
        runCatching { manager.registerAudioRecordingCallback(callback, mainHandler) }
            .onSuccess { recordingCallback = callback }
    }

    private fun unregisterInterruptionListener() {
        val callback = recordingCallback ?: return
        recordingCallback = null
        runCatching {
            (getSystemService(Context.AUDIO_SERVICE) as? AudioManager)
                ?.unregisterAudioRecordingCallback(callback)
        }
    }

    private suspend fun persist(recordingId: String, file: File, durationMs: Long) {
        val recording = Recording(
            id = recordingId,
            title = defaultTitle(),
            createdAt = System.currentTimeMillis(),
            durationMs = durationMs,
            audioPath = file.absolutePath,
            status = RecordingStatus.RECORDED,
        )
        audioRepository.saveRecording(recording)
        transcriptionScheduler.enqueue(recording.id)
    }

    private fun defaultTitle(): String {
        val stamp = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date())
        return "Reunión $stamp"
    }

    private fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    // endregion

    // region Notificación

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Grabación de reuniones",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Notificación persistente mientras se graba una reunión"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    private fun startNotificationTicker() {
        notificationJob?.cancel()
        notificationJob = serviceScope.launch {
            while (isActive && isForeground) {
                val elapsed = SystemClock.elapsedRealtime() - recordingStartedAtElapsed
                runCatching {
                    val manager = getSystemService(NotificationManager::class.java)
                    manager?.notify(NOTIFICATION_ID, buildNotification(elapsed))
                }
                delay(1_000)
            }
        }
    }

    private fun buildNotification(elapsedMs: Long): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            stopIntent(this),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_close_clear_cancel,
            "Detener",
            stopIntent,
        ).build()

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Grabando reunión")
            .setContentText(formatElapsed(elapsedMs))
            .setSmallIcon(R.drawable.ic_mic_notification)
            .setContentIntent(contentIntent)
            .addAction(stopAction)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun startForegroundCompat() {
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(0), serviceType)
        isForeground = true
    }

    private fun stopForegroundCompat() {
        // Cancelar el ticker antes de quitar la notificación evita que vuelva a
        // publicarse después de detener el servicio.
        notificationJob?.cancel()
        notificationJob = null
        val wasForeground = isForeground
        isForeground = false
        if (wasForeground) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }

    // endregion

    /** Marca de tiempo de arranque, compartida por el bucle de captura y la notificación. */
    @Volatile
    private var recordingStartedAtElapsed: Long = SystemClock.elapsedRealtime()
    companion object {
        private const val ACTION_START = "com.localstudy.assistant.action.START_RECORDING"
        private const val ACTION_STOP = "com.localstudy.assistant.action.STOP_RECORDING"
        private const val CHANNEL_ID = "recording"
        private const val NOTIFICATION_ID = 1001
        private const val RECORDINGS_DIR = "recordings"

        const val SAMPLE_RATE = 16_000
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT

        /** Normaliza el RMS de las muestras al rango 0..1 para la forma de onda. */
        private const val PEAK_NORMALIZATION = 12_000.0

        fun startIntent(context: Context): Intent =
            Intent(context, RecordingService::class.java).setAction(ACTION_START)

        fun stopIntent(context: Context): Intent =
            Intent(context, RecordingService::class.java).setAction(ACTION_STOP)

        /** Formatea una duración en milisegundos como `mm:ss` o `h:mm:ss`. */
        fun formatElapsed(elapsedMs: Long): String {
            val totalSeconds = (elapsedMs / 1_000).coerceAtLeast(0)
            val hours = totalSeconds / 3_600
            val minutes = (totalSeconds % 3_600) / 60
            val seconds = totalSeconds % 60
            return if (hours > 0) {
                String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
            }
        }
    }
}
