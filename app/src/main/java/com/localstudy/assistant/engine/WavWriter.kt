package com.localstudy.assistant.engine

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile

/**
 * Escritor de archivos WAV PCM 16 bits mono.
 *
 * El formato es el que espera whisper.cpp: cabecera RIFF/WAVE de 44 bytes seguida de
 * las muestras en crudo. La cabecera se escribe al abrir el archivo con tamaño de datos
 * cero y se reescribe en [finalize] cuando ya se conoce el tamaño real.
 */
class WavWriter(
    private val file: File,
    private val sampleRate: Int,
) : Closeable {

    private val out = RandomAccessFile(file, "rw")
    private var dataBytes = 0L
    private var finalized = false

    init {
        out.setLength(0L)
        writeHeader(dataSize = 0)
    }

    /** Añade muestras PCM en crudo (little endian, 16 bits, mono). */
    fun write(buffer: ByteArray, length: Int) {
        require(length >= 0) { "La longitud no puede ser negativa" }
        if (length == 0) return
        out.write(buffer, 0, length)
        dataBytes += length
    }

    /** Reescribe la cabecera con el tamaño real y cierra el archivo. */
    fun finalize() {
        if (finalized) return
        finalized = true
        out.seek(0)
        writeHeader(dataSize = dataBytes)
        out.fd.sync()
        out.close()
    }

    override fun close() {
        if (!finalized) finalize()
    }

    /** Tamaño en bytes de los datos de audio escritos hasta ahora. */
    val writtenBytes: Long get() = dataBytes

    private fun writeHeader(dataSize: Long) {
        val channels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val riffSize = 36L + dataSize

        out.writeBytes("RIFF")
        out.writeLeInt(riffSize.toInt())
        out.writeBytes("WAVE")
        out.writeBytes("fmt ")
        out.writeLeInt(16) // Tamaño del sub-bloque fmt
        out.writeLeShort(1) // AudioFormat: PCM sin compresión
        out.writeLeShort(channels)
        out.writeLeInt(sampleRate)
        out.writeLeInt(byteRate)
        out.writeLeShort(blockAlign)
        out.writeLeShort(bitsPerSample)
        out.writeBytes("data")
        out.writeLeInt(dataSize.toInt())
    }
}

private fun RandomAccessFile.writeLeInt(value: Int) {
    write(value and 0xFF)
    write((value ushr 8) and 0xFF)
    write((value ushr 16) and 0xFF)
    write((value ushr 24) and 0xFF)
}

private fun RandomAccessFile.writeLeShort(value: Int) {
    write(value and 0xFF)
    write((value ushr 8) and 0xFF)
}
