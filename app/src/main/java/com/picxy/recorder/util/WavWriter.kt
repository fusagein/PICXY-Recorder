package com.picxy.recorder.util

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

object WavWriter {

    /**
     * Generates a standard 44-byte RIFF/WAVE PCM header (16-bit signed little-endian).
     */
    fun buildHeader(pcmDataBytes: Long, sampleRate: Int, channels: Int = 1, bitsPerSample: Int = 16): ByteArray {
        val byteRate = sampleRate.toLong() * channels * (bitsPerSample / 8)
        val blockAlign = (channels * (bitsPerSample / 8)).toShort()
        val riffChunkSize = (36L + pcmDataBytes).toInt()
        val dataChunkSize = pcmDataBytes.toInt()

        val buffer = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt(riffChunkSize)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(16) // Subchunk1Size for PCM
        buffer.putShort(1) // AudioFormat = 1 (PCM)
        buffer.putShort(channels.toShort())
        buffer.putInt(sampleRate)
        buffer.putInt(byteRate.toInt())
        buffer.putShort(blockAlign)
        buffer.putShort(bitsPerSample.toShort())
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(dataChunkSize)
        return buffer.array()
    }

    fun writeFinalHeader(wavFile: File, pcmBytes: Long, sampleRate: Int, channels: Int = 1) {
        RandomAccessFile(wavFile, "rw").use { raf ->
            raf.seek(0L)
            raf.write(buildHeader(pcmBytes, sampleRate, channels, 16))
        }
    }
}
