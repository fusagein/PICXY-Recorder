package com.picxy.recorder.audio

import android.media.MediaPlayer
import android.media.PlaybackParams
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.picxy.recorder.data.RecordingItem

@Stable
class AudioPlayerController(defaultSpeed: Float = 1.0f) {
    private var mediaPlayer: MediaPlayer? = null

    var activeItem by mutableStateOf<RecordingItem?>(null)
    var isPlaying by mutableStateOf(false)
    var positionMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
    var speed by mutableFloatStateOf(defaultSpeed)

    fun loadAndPlay(item: RecordingItem) {
        if (activeItem?.id == item.id && mediaPlayer != null) {
            togglePlayPause()
            return
        }
        stopAndRelease()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(item.filePath)
                prepare()
                playbackParams = PlaybackParams().setSpeed(speed)
                setOnCompletionListener {
                    this@AudioPlayerController.isPlaying = false
                    this@AudioPlayerController.positionMs = this@AudioPlayerController.durationMs
                }
                start()
            }
            mediaPlayer = mp
            activeItem = item
            durationMs = mp.duration.toLong().coerceAtLeast(item.durationMs)
            positionMs = 0L
            isPlaying = true
        } catch (_: Exception) {
            stopAndRelease()
        }
    }

    fun togglePlayPause() {
        val mp = mediaPlayer ?: return
        if (mp.isPlaying) {
            mp.pause()
            isPlaying = false
        } else {
            if (positionMs >= durationMs - 80L) {
                mp.seekTo(0)
                positionMs = 0L
            }
            runCatching { mp.playbackParams = PlaybackParams().setSpeed(speed) }
            mp.start()
            isPlaying = true
        }
    }

    fun seekTo(ms: Long) {
        val mp = mediaPlayer ?: return
        val clamped = ms.coerceIn(0L, durationMs.coerceAtLeast(1L))
        mp.seekTo(clamped.toInt())
        positionMs = clamped
    }

    fun seekFraction(fraction: Float) {
        val target = (durationMs * fraction.coerceIn(0f, 1f)).toLong()
        seekTo(target)
    }

    fun skipBy(deltaMs: Long) {
        seekTo(positionMs + deltaMs)
    }

    fun cycleSpeed() {
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val curIdx = speeds.indexOfFirst { kotlin.math.abs(it - speed) < 0.05f }
        val next = speeds[(curIdx + 1) % speeds.size]
        setPlaybackSpeed(next)
    }

    fun setPlaybackSpeed(newSpeed: Float) {
        speed = newSpeed
        val mp = mediaPlayer ?: return
        val wasPlaying = mp.isPlaying
        runCatching {
            mp.playbackParams = PlaybackParams().setSpeed(newSpeed)
            if (!wasPlaying) mp.pause()
        }
    }

    fun syncPosition() {
        val mp = mediaPlayer ?: return
        if (isPlaying) {
            runCatching { positionMs = mp.currentPosition.toLong() }
        }
    }

    fun stopIfMatching(id: String) {
        if (activeItem?.id == id) {
            stopAndRelease()
        }
    }

    fun stopAndRelease() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        activeItem = null
        isPlaying = false
        positionMs = 0L
        durationMs = 0L
    }
}
