package com.localstudy.assistant.engine

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Resultado de importar un archivo de audio externo ya normalizado a WAV 16 kHz mono. */
data class ImportedAudio(
    val file: File,
    val displayName: String,
    val durationMs: Long,
)

/**
 * Convierte cualquier audio que el usuario seleccione (MP3, M4A, OGG, FLAC, WAV…) a
 * PCM 16 bits mono a 16 kHz, el único formato que acepta whisper.cpp.
 *
 * Usa [MediaExtractor] + [MediaCodec] del sistema, de modo que no añade dependencias
 * nativas ni códecs al APK. El remuestreo final es una interpolación lineal en
 * streaming; es suficiente para voz y evita cargar la reunión entera en memoria.
 */
@Singleton
class AudioImporter @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    suspend fun import(uri: Uri): ImportedAudio = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri)
        val outputDir = File(context.filesDir, RECORDINGS_DIR).apply { mkdirs() }
        val output = File(outputDir, "${UUID.randomUUID()}.wav")

        var writer: WavWriter? = null
        var codec: MediaCodec? = null
        var extractor: MediaExtractor? = null
        var descriptor: AssetFileDescriptor? = null

        try {
            descriptor = context.contentResolver.openAssetFileDescriptor(uri, "r")
                ?: throw IllegalArgumentException("No se pudo abrir el archivo seleccionado")

            extractor = MediaExtractor()
            extractor.setDataSource(
                descriptor.fileDescriptor,
                descriptor.startOffset,
                descriptor.length,
            )

            val (trackIndex, inputFormat) = selectAudioTrack(extractor)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalArgumentException("El archivo no tiene un formato de audio válido")
            extractor.selectTrack(trackIndex)

            var channelCount = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                .coerceAtLeast(1)
            var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                .coerceAtLeast(1)
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            var resampler = LinearResampler(sampleRate, TARGET_SAMPLE_RATE)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()
            writer = WavWriter(output, TARGET_SAMPLE_RATE)

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var totalSamples = 0L

            while (!outputDone) {
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                        val size = inputBuffer?.let { extractor.readSampleData(it, 0) } ?: -1
                        if (size < 0) {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                0,
                                0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                size,
                                extractor.sampleTime,
                                0,
                            )
                            extractor.advance()
                        }
                    }
                }

                val outputIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                when {
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val format = codec.outputFormat
                        sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            .coerceAtLeast(1)
                        channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            .coerceAtLeast(1)
                        pcmEncoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            format.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else {
                            AudioFormat.ENCODING_PCM_16BIT
                        }
                        resampler = LinearResampler(sampleRate, TARGET_SAMPLE_RATE)
                    }

                    outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> Unit

                    outputIndex >= 0 -> {
                        val outputBuffer = codec.getOutputBuffer(outputIndex)
                        if (outputBuffer != null && bufferInfo.size > 0) {
                            outputBuffer.position(bufferInfo.offset)
                            outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                            val mono = decodeToMono(outputBuffer, pcmEncoding, channelCount)
                            val target = ShortArray(mono.size * 3 + 16)
                            val count = resampler.process(mono, mono.size, target)
                            if (count > 0) {
                                writer.write(target.toLittleEndian(count), count * 2)
                                totalSamples += count
                            }
                        }
                        codec.releaseOutputBuffer(outputIndex, false)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            writer.finalize()
            writer = null

            if (totalSamples == 0L) {
                throw IllegalArgumentException("El archivo no contiene audio decodificable")
            }

            ImportedAudio(
                file = output,
                displayName = displayName,
                durationMs = totalSamples * 1000L / TARGET_SAMPLE_RATE,
            )
        } catch (error: Exception) {
            runCatching { writer?.finalize() }
            output.delete()
            throw error
        } finally {
            runCatching { descriptor?.close() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor?.release() }
        }
    }

    private fun selectAudioTrack(extractor: MediaExtractor): Pair<Int, MediaFormat> {
        for (index in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(index)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return index to format
        }
        throw IllegalArgumentException("El archivo no contiene una pista de audio")
    }

    /** Mezcla los canales a mono y normaliza la representación a PCM 16 bits. */
    private fun decodeToMono(buffer: ByteBuffer, encoding: Int, channels: Int): ShortArray {
        val safeChannels = channels.coerceAtLeast(1)
        return when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val samples = buffer.asFloatBuffer()
                val frames = samples.remaining() / safeChannels
                val mono = ShortArray(frames)
                for (frame in 0 until frames) {
                    var sum = 0f
                    for (channel in 0 until safeChannels) {
                        sum += samples.get(frame * safeChannels + channel)
                    }
                    mono[frame] = ((sum / safeChannels).coerceIn(-1f, 1f) * 32767f)
                        .toInt()
                        .toShort()
                }
                mono
            }

            AudioFormat.ENCODING_PCM_8BIT -> {
                val base = buffer.position()
                val frames = buffer.remaining() / safeChannels
                val mono = ShortArray(frames)
                for (frame in 0 until frames) {
                    var sum = 0
                    for (channel in 0 until safeChannels) {
                        val unsigned = buffer.get(base + frame * safeChannels + channel)
                            .toInt() and 0xFF
                        sum += (unsigned - 128) shl 8
                    }
                    mono[frame] = (sum / safeChannels).toShort()
                }
                mono
            }

            else -> {
                val samples = buffer.asShortBuffer()
                val frames = samples.remaining() / safeChannels
                val mono = ShortArray(frames)
                for (frame in 0 until frames) {
                    var sum = 0
                    for (channel in 0 until safeChannels) {
                        sum += samples.get(frame * safeChannels + channel).toInt()
                    }
                    mono[frame] = (sum / safeChannels).toShort()
                }
                mono
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String {
        val projection = arrayOf(OpenableColumns.DISPLAY_NAME)
        try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) {
                        val name = cursor.getString(index)?.trim().orEmpty()
                        if (name.isNotEmpty()) {
                            return name.substringBeforeLast('.').ifBlank { name }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Si el proveedor no expone el nombre, se usa el valor por defecto.
        }
        return "Audio importado"
    }

    private fun ShortArray.toLittleEndian(count: Int): ByteArray {
        val bytes = ByteArray(count * 2)
        for (index in 0 until count) {
            val value = this[index].toInt()
            bytes[index * 2] = (value and 0xFF).toByte()
            bytes[index * 2 + 1] = ((value shr 8) and 0xFF).toByte()
        }
        return bytes
    }

    private companion object {
        const val RECORDINGS_DIR = "recordings"
        const val TARGET_SAMPLE_RATE = 16_000
        const val TIMEOUT_US = 10_000L
    }
}

/** Remuestreo lineal en streaming: entrada y salida son PCM 16 bits mono. */
private class LinearResampler(
    inputRate: Int,
    outputRate: Int,
) {
    private val step = inputRate.toDouble() / outputRate
    private var previous = 0.0
    private var hasPrevious = false
    private var phase = 0.0

    fun process(input: ShortArray, count: Int, output: ShortArray): Int {
        var written = 0
        for (index in 0 until count) {
            val current = input[index].toDouble()
            if (!hasPrevious) {
                previous = current
                hasPrevious = true
                if (written < output.size) output[written++] = input[index]
                phase = step
                continue
            }
            while (phase < 1.0 && written < output.size) {
                val value = previous + (current - previous) * phase
                output[written++] = value.coerceIn(-32768.0, 32767.0).toInt().toShort()
                phase += step
            }
            phase -= 1.0
            previous = current
        }
        return written
    }
}
