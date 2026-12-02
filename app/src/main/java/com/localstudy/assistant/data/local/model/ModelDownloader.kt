package com.localstudy.assistant.data.local.model

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** Se lanza cuando el fichero descargado no coincide con el SHA-256 esperado. */
class IntegrityException(message: String) : IOException(message)

/**
 * Descarga reanudable de los modelos del catálogo.
 *
 * El fichero se escribe primero con extensión `.part` y solo pasa a su nombre definitivo
 * cuando el SHA-256 coincide con el del catálogo. Así, una descarga interrumpida nunca
 * deja un modelo corrupto instalado, y se puede reanudar pidiendo el rango restante
 * con la cabecera `Range`.
 */
@Singleton
class ModelDownloader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: OkHttpClient,
) {

    /** Carpeta donde viven los modelos: sobrevive a la limpieza de caché. */
    val modelsDir: File
        get() = File(
            context.getExternalFilesDir(null) ?: context.filesDir,
            MODELS_DIR,
        ).apply { mkdirs() }

    /** Ruta del fichero de un modelo ya instalado, o `null` si no está. */
    fun installedPath(spec: ModelSpec): String? {
        val target = File(modelsDir, spec.fileName)
        return if (target.exists() && target.length() == spec.sizeBytes) {
            target.absolutePath
        } else {
            null
        }
    }

    /** Descarga (o continúa la descarga) de un modelo y verifica su integridad. */
    suspend fun download(
        spec: ModelSpec,
        onProgress: suspend (downloaded: Long, total: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val target = File(modelsDir, spec.fileName)
        if (installedPath(spec) != null) return@withContext target
        if (target.exists()) target.delete()

        val partial = File(target.absolutePath + PART_SUFFIX)
        var downloaded = if (partial.exists()) partial.length() else 0L
        if (downloaded > spec.sizeBytes) {
            partial.delete()
            downloaded = 0L
        }

        val request = Request.Builder()
            .url(spec.url)
            .apply { if (downloaded > 0) header("Range", "bytes=$downloaded-") }
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful && response.code != HTTP_PARTIAL_CONTENT) {
                throw IOException("HTTP ${response.code} al descargar ${spec.id}")
            }
            val body = response.body ?: throw IOException("Respuesta vacía al descargar ${spec.id}")

            // El servidor puede ignorar el Range y devolver el fichero entero.
            val resuming = downloaded > 0 && response.code == HTTP_PARTIAL_CONTENT
            if (!resuming) downloaded = 0L

            body.byteStream().use { input ->
                RandomAccessFile(partial, "rw").use { raf ->
                    raf.setLength(downloaded)
                    raf.seek(downloaded)
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        raf.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, spec.sizeBytes)
                    }
                }
            }
        }

        val actualHash = sha256(partial)
        if (!actualHash.equals(spec.sha256, ignoreCase = true)) {
            partial.delete()
            throw IntegrityException(
                "El fichero de ${spec.id} no coincide con el SHA-256 del catálogo " +
                    "(esperado ${spec.sha256.take(12)}…, obtenido ${actualHash.take(12)}…)",
            )
        }

        if (!partial.renameTo(target)) {
            partial.copyTo(target, overwrite = true)
            partial.delete()
        }
        target
    }

    /** Elimina el modelo instalado y cualquier descarga parcial. */
    fun delete(spec: ModelSpec) {
        File(modelsDir, spec.fileName).delete()
        File(modelsDir, spec.fileName + PART_SUFFIX).delete()
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xFF) }
    }

    private companion object {
        const val MODELS_DIR = "models"
        const val PART_SUFFIX = ".part"
        const val BUFFER_SIZE = 64 * 1024
        const val HTTP_PARTIAL_CONTENT = 206
    }
}
