package com.picxy.recorder.audio

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.picxy.recorder.MainActivity
import com.picxy.recorder.R
import com.picxy.recorder.data.AudioFormatOption
import com.picxy.recorder.data.RecorderSettings
import com.picxy.recorder.data.RecorderStorage
import com.picxy.recorder.data.RecordingBookmark
import com.picxy.recorder.data.RecordingItem
import com.picxy.recorder.util.RecorderUtils
import com.picxy.recorder.util.WavWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class LiveRecordingUiState(
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val elapsedMs: Long = 0L,
    val liveBars: List<Float> = emptyList(),
    val bookmarks: List<RecordingBookmark> = emptyList(),
    val activeFormat: AudioFormatOption = AudioFormatOption.M4A,
    val activeSampleRate: Int = 44100,
    val errorMessage: String? = null,
    val lastSavedId: String? = null
)

object RecorderEngineHub {
    private val _state = MutableStateFlow(LiveRecordingUiState())
    val state: StateFlow<LiveRecordingUiState> = _state.asStateFlow()

    internal fun update(transform: (LiveRecordingUiState) -> LiveRecordingUiState) {
        _state.value = transform(_state.value)
    }

    internal fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }
}

class RecorderForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "picxy_recorder_channel"
        const val NOTIF_ID = 4401

        const val ACTION_START = "com.picxy.recorder.START"
        const val ACTION_PAUSE_RESUME = "com.picxy.recorder.PAUSE_RESUME"
        const val ACTION_BOOKMARK = "com.picxy.recorder.BOOKMARK"
        const val ACTION_STOP_SAVE = "com.picxy.recorder.STOP_SAVE"
        const val ACTION_CANCEL = "com.picxy.recorder.CANCEL"

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, RecorderForegroundService::class.java).setAction(action)
            if (action == ACTION_START) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaRecorder: MediaRecorder? = null
    private var audioRecord: AudioRecord? = null
    private var wavThreadJob: Job? = null
    private var meterJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var activeFile: File? = null
    private var activeSettings: RecorderSettings = RecorderSettings()
    private val isPausedFlag = AtomicBoolean(false)
    private val isRunningFlag = AtomicBoolean(false)

    private var accumulatedMs = 0L
    private var segmentStartMs = 0L
    private var pcmBytesWritten = 0L
    private val allSamples = ArrayList<Float>(512)
    private val liveBookmarks = ArrayList<RecordingBookmark>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startNewRecording()
            ACTION_PAUSE_RESUME -> togglePauseResume()
            ACTION_BOOKMARK -> dropBookmark()
            ACTION_STOP_SAVE -> stopAndSave()
            ACTION_CANCEL -> cancelAndDiscard()
        }
        return START_NOT_STICKY
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "PICXY Voice Recording",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active voice recording indicator"
                setSound(null, null)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tabler_microphone)
            .setContentTitle("PICXY Recorder")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .build()
    }

    private fun startForegroundSafe(statusText: String) {
        val notif = buildNotification(statusText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startNewRecording() {
        if (isRunningFlag.get()) return

        val storage = RecorderStorage(this)
        activeSettings = storage.loadSettings()
        val id = UUID.randomUUID().toString()
        val file = File(storage.recordingsDir(), "rec_${System.currentTimeMillis()}_${id.take(6)}.${activeSettings.format.ext}")
        activeFile = file

        allSamples.clear()
        liveBookmarks.clear()
        accumulatedMs = 0L
        pcmBytesWritten = 0L
        isPausedFlag.set(false)
        isRunningFlag.set(true)

        startForegroundSafe("Recording · ${activeSettings.format.label}")
        acquireWakeLock()

        try {
            if (activeSettings.format == AudioFormatOption.M4A) {
                startM4aRecorder(file, activeSettings)
            } else {
                startWavRecorder(file, activeSettings)
            }
            segmentStartMs = SystemClock.elapsedRealtime()
            RecorderEngineHub.update {
                LiveRecordingUiState(
                    isRecording = true,
                    isPaused = false,
                    elapsedMs = 0L,
                    liveBars = emptyList(),
                    bookmarks = emptyList(),
                    activeFormat = activeSettings.format,
                    activeSampleRate = activeSettings.sampleRate
                )
            }
            startMeterLoop()
        } catch (e: Exception) {
            isRunningFlag.set(false)
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            RecorderEngineHub.update {
                it.copy(isRecording = false, isPaused = false, errorMessage = e.message ?: "Unable to start microphone")
            }
            stopSelf()
        }
    }

    private fun startM4aRecorder(file: File, settings: RecorderSettings) {
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioChannels(1)
            setAudioSamplingRate(settings.sampleRate)
            setAudioEncodingBitRate(settings.bitrateKbps * 1000)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        mediaRecorder = mr
    }

    @SuppressLint("MissingPermission")
    private fun startWavRecorder(file: File, settings: RecorderSettings) {
        val sampleRate = settings.sampleRate
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val ar = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf * 2
        )
        if (ar.state != AudioRecord.STATE_INITIALIZED) {
            throw IllegalStateException("Microphone initialization failed")
        }
        audioRecord = ar
        ar.startRecording()

        wavThreadJob = scope.launch {
            BufferedOutputStream(FileOutputStream(file)).use { out ->
                // Placeholder 44-byte WAV header
                out.write(WavWriter.buildHeader(0L, sampleRate, 1, 16))
                val shortBuf = ShortArray(minBuf / 2)
                val byteBuf = ByteArray(shortBuf.size * 2)
                var lastEmit = 0L

                while (isActive && isRunningFlag.get()) {
                    if (isPausedFlag.get()) {
                        delay(40L)
                        continue
                    }
                    val read = ar.read(shortBuf, 0, shortBuf.size)
                    if (read > 0) {
                        val bb = ByteBuffer.wrap(byteBuf).order(ByteOrder.LITTLE_ENDIAN)
                        for (i in 0 until read) {
                            bb.putShort(shortBuf[i])
                        }
                        out.write(byteBuf, 0, read * 2)
                        pcmBytesWritten += (read * 2).toLong()

                        val now = SystemClock.elapsedRealtime()
                        if (now - lastEmit >= 45L) {
                            lastEmit = now
                            val amp = RecorderUtils.computePcmRmsNormalized(shortBuf, read)
                            pushSample(amp)
                        }
                    }
                }
                out.flush()
            }
            if (file.exists() && pcmBytesWritten > 0L) {
                WavWriter.writeFinalHeader(file, pcmBytesWritten, sampleRate, 1)
            }
        }
    }

    private fun startMeterLoop() {
        meterJob?.cancel()
        meterJob = scope.launch {
            var notifTick = 0
            while (isActive && isRunningFlag.get()) {
                val elapsed = currentElapsedMs()
                if (!isPausedFlag.get() && activeSettings.format == AudioFormatOption.M4A) {
                    val rawAmp = runCatching { mediaRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    pushSample(RecorderUtils.normalizeMaxAmplitude(rawAmp))
                }
                RecorderEngineHub.update {
                    it.copy(
                        elapsedMs = elapsed,
                        liveBars = synchronized(allSamples) { allSamples.takeLast(64) }
                    )
                }
                notifTick++
                if (notifTick % 20 == 0) {
                    val status = if (isPausedFlag.get()) {
                        "Paused · ${RecorderUtils.formatClockDuration(elapsed)}"
                    } else {
                        "Recording · ${RecorderUtils.formatClockDuration(elapsed)}"
                    }
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIF_ID, buildNotification(status))
                }
                delay(45L)
            }
        }
    }

    private fun pushSample(value: Float) {
        synchronized(allSamples) {
            val prev = allSamples.lastOrNull() ?: value
            val smoothed = (prev * 0.25f + value * 0.75f).coerceIn(0.05f, 1.0f)
            allSamples.add(smoothed)
        }
    }

    private fun currentElapsedMs(): Long {
        return if (!isRunningFlag.get()) 0L
        else if (isPausedFlag.get()) accumulatedMs
        else accumulatedMs + (SystemClock.elapsedRealtime() - segmentStartMs)
    }

    private fun togglePauseResume() {
        if (!isRunningFlag.get()) return
        if (isPausedFlag.get()) {
            runCatching { mediaRecorder?.resume() }
            segmentStartMs = SystemClock.elapsedRealtime()
            isPausedFlag.set(false)
            RecorderEngineHub.update { it.copy(isPaused = false) }
        } else {
            accumulatedMs += (SystemClock.elapsedRealtime() - segmentStartMs)
            isPausedFlag.set(true)
            runCatching { mediaRecorder?.pause() }
            RecorderEngineHub.update { it.copy(isPaused = true, elapsedMs = accumulatedMs) }
        }
    }

    private fun dropBookmark() {
        if (!isRunningFlag.get()) return
        val time = currentElapsedMs()
        val mark = RecordingBookmark(timeMs = time, label = "Mark ${liveBookmarks.size + 1}")
        liveBookmarks.add(mark)
        RecorderEngineHub.update { it.copy(bookmarks = liveBookmarks.toList()) }
    }

    private fun stopAndSave() {
        if (!isRunningFlag.get()) {
            stopSelf()
            return
        }
        val finalDuration = currentElapsedMs()
        isRunningFlag.set(false)
        meterJob?.cancel()

        scope.launch {
            stopHardwareSafely()
            wavThreadJob?.join()

            val file = activeFile
            var savedId: String? = null
            if (file != null && file.exists() && file.length() > 64L) {
                val storage = RecorderStorage(this@RecorderForegroundService)
                val existing = storage.loadRecordings()
                val title = storage.nextAutoTitle(activeSettings.namePrefix, existing)
                val id = UUID.randomUUID().toString()
                val waveform = synchronized(allSamples) { RecorderUtils.downsampleWaveform(allSamples, 72) }
                val newItem = RecordingItem(
                    id = id,
                    title = title,
                    filePath = file.absolutePath,
                    format = activeSettings.format,
                    sampleRate = activeSettings.sampleRate,
                    bitrateKbps = activeSettings.bitrateKbps,
                    durationMs = finalDuration.coerceAtLeast(300L),
                    fileSizeBytes = file.length(),
                    createdAt = System.currentTimeMillis(),
                    isFavorite = false,
                    waveform = waveform,
                    bookmarks = liveBookmarks.toList()
                )
                storage.saveRecordings(listOf(newItem) + existing)
                savedId = id
            }

            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            RecorderEngineHub.update {
                LiveRecordingUiState(isRecording = false, isPaused = false, lastSavedId = savedId)
            }
            stopSelf()
        }
    }

    private fun cancelAndDiscard() {
        isRunningFlag.set(false)
        meterJob?.cancel()
        scope.launch {
            stopHardwareSafely()
            wavThreadJob?.join()
            activeFile?.delete()
            activeFile = null
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            RecorderEngineHub.update { LiveRecordingUiState(isRecording = false, isPaused = false) }
            stopSelf()
        }
    }

    private fun stopHardwareSafely() {
        runCatching {
            mediaRecorder?.stop()
            mediaRecorder?.release()
        }
        mediaRecorder = null
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PICXYRecorder:MicLock").apply {
            acquire(3 * 60 * 60 * 1000L) // up to 3 hours safety cap
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    override fun onDestroy() {
        isRunningFlag.set(false)
        meterJob?.cancel()
        stopHardwareSafely()
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }
}
