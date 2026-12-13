package com.picxy.recorder.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt

object RecorderUtils {

    fun formatTimerWithTenths(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSec = safe / 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        val tenth = (safe % 1000L) / 100L
        return if (h > 0L) {
            String.format(Locale.US, "%d:%02d:%02d.%d", h, m, s, tenth)
        } else {
            String.format(Locale.US, "%02d:%02d.%d", m, s, tenth)
        }
    }

    fun formatClockDuration(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSec = safe / 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return if (h > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.2f MB", mb)
    }

    fun formatDate(timestampMs: Long): String {
        return SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.US).format(Date(timestampMs))
    }

    fun normalizeMaxAmplitude(rawAmplitude: Int): Float {
        val clamped = rawAmplitude.coerceIn(0, 32767)
        val linear = clamped / 32767f
        // Perceptual curve so quiet speech is visibly crisp on OLED
        return sqrt(linear.toDouble()).toFloat().coerceIn(0.04f, 1.0f)
    }

    fun computePcmRmsNormalized(buffer: ShortArray, readCount: Int): Float {
        if (readCount <= 0) return 0.04f
        var sumSq = 0.0
        for (i in 0 until readCount) {
            val v = buffer[i].toDouble() / 32768.0
            sumSq += v * v
        }
        val rms = sqrt(sumSq / readCount)
        return (rms * 3.2).toFloat().coerceIn(0.04f, 1.0f)
    }

    fun downsampleWaveform(samples: List<Float>, targetBars: Int = 72): List<Float> {
        if (samples.isEmpty()) return List(targetBars) { 0.08f }
        if (samples.size <= targetBars) return samples
        val result = ArrayList<Float>(targetBars)
        val step = samples.size.toFloat() / targetBars
        for (i in 0 until targetBars) {
            val start = (i * step).toInt().coerceIn(0, samples.lastIndex)
            val end = ((i + 1) * step).toInt().coerceIn(start + 1, samples.size)
            var peak = 0.05f
            for (j in start until end) {
                if (samples[j] > peak) peak = samples[j]
            }
            result.add(peak)
        }
        return result
    }
}
