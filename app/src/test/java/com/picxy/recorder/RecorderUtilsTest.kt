package com.picxy.recorder

import com.picxy.recorder.util.RecorderUtils
import com.picxy.recorder.util.WavWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class RecorderUtilsTest {

    @Test
    fun wavHeader_isValid44ByteRiffWavePcm() {
        val pcmBytes = 88200L // 1 second @ 44.1kHz mono 16-bit
        val header = WavWriter.buildHeader(pcmBytes, sampleRate = 44100, channels = 1, bitsPerSample = 16)
        assertEquals(44, header.size)
        assertEquals("RIFF", String(header, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(header, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(header, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(header, 36, 4, Charsets.US_ASCII))

        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals((36 + pcmBytes).toInt(), bb.getInt(4))
        assertEquals(44100, bb.getInt(24))
        assertEquals(88200, bb.getInt(28)) // byteRate
        assertEquals(pcmBytes.toInt(), bb.getInt(40))
    }

    @Test
    fun durationFormatting_worksForMinutesAndHours() {
        assertEquals("00:00.0", RecorderUtils.formatTimerWithTenths(0L))
        assertEquals("01:05.4", RecorderUtils.formatTimerWithTenths(65_420L))
        assertEquals("1:01:01", RecorderUtils.formatClockDuration(3_661_000L))
    }

    @Test
    fun fileSizeFormatting_readableUnits() {
        assertEquals("512 B", RecorderUtils.formatFileSize(512L))
        assertEquals("1.0 KB", RecorderUtils.formatFileSize(1024L))
        assertEquals("2.50 MB", RecorderUtils.formatFileSize((2.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun waveformDownsampling_hitsExactTargetBars() {
        val input = List(500) { (it % 10) / 10f }
        val out = RecorderUtils.downsampleWaveform(input, targetBars = 72)
        assertEquals(72, out.size)
        assertTrue(out.all { it in 0.0f..1.0f })
    }
}
