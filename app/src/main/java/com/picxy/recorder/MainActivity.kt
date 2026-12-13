package com.picxy.recorder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.picxy.recorder.audio.AudioPlayerController
import com.picxy.recorder.audio.RecorderEngineHub
import com.picxy.recorder.audio.RecorderForegroundService
import com.picxy.recorder.data.RecorderSettings
import com.picxy.recorder.data.RecorderStorage
import com.picxy.recorder.data.RecordingItem
import com.picxy.recorder.ui.components.ProvideRecHaptics
import com.picxy.recorder.ui.screens.RecorderHomeScreen
import com.picxy.recorder.ui.screens.RecorderSettingsScreen
import com.picxy.recorder.ui.theme.PicxyRecorderTheme
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            PicxyRecorderTheme {
                PicxyRecorderApp(activity = this)
            }
        }
    }
}

@Composable
private fun PicxyRecorderApp(activity: ComponentActivity) {
    val context = LocalContext.current
    val storage = remember { RecorderStorage(context) }

    var settings by remember { mutableStateOf(storage.loadSettings()) }
    var recordings by remember { mutableStateOf(storage.loadRecordings()) }
    var showSettings by remember { mutableStateOf(false) }
    var pendingExportItem by remember { mutableStateOf<RecordingItem?>(null) }

    val liveState by RecorderEngineHub.state.collectAsState()
    val player = remember { AudioPlayerController(settings.defaultSpeed) }

    fun checkMic(): Boolean = ContextCompat.checkSelfPermission(
        context, Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    fun checkNotif(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else true

    var hasMic by remember { mutableStateOf(checkMic()) }
    var hasNotif by remember { mutableStateOf(checkNotif()) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasMic = checkMic()
        hasNotif = checkNotif()
        recordings = storage.loadRecordings()
    }

    // Refresh recordings list immediately after a recording is saved by the service
    LaunchedEffect(liveState.lastSavedId) {
        if (liveState.lastSavedId != null) {
            recordings = storage.loadRecordings()
        }
    }

    DisposableEffect(Unit) {
        onDispose { player.stopAndRelease() }
    }

    DisposableEffect(settings.keepScreenOn, liveState.isRecording) {
        if (settings.keepScreenOn && liveState.isRecording) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose { activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMic = granted
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasNotif = granted
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/*")
    ) { uri ->
        val item = pendingExportItem
        pendingExportItem = null
        if (uri != null && item != null) {
            runCatching {
                File(item.filePath).inputStream().use { input ->
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        input.copyTo(output)
                    }
                }
            }
        }
    }

    fun updateSettings(updated: RecorderSettings) {
        settings = updated
        storage.saveSettings(updated)
        player.setPlaybackSpeed(updated.defaultSpeed)
    }

    BackHandler(enabled = showSettings) { showSettings = false }

    ProvideRecHaptics(enabled = settings.hapticsEnabled) {
        AnimatedContent(
            targetState = showSettings,
            transitionSpec = {
                val offset = if (targetState) 120 else -120
                (slideInHorizontally(tween(220)) { offset } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(180)) { -offset / 2 } + fadeOut(tween(160)))
            },
            label = "rec_nav"
        ) { inSettings ->
            if (inSettings) {
                RecorderSettingsScreen(
                    settings = settings,
                    hasMicPermission = hasMic,
                    hasNotifPermission = hasNotif,
                    onRequestMic = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    onRequestNotif = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onUpdateSettings = { updateSettings(it) },
                    onBack = { showSettings = false }
                )
            } else {
                RecorderHomeScreen(
                    liveState = liveState,
                    recordings = recordings,
                    settings = settings,
                    player = player,
                    hasMicPermission = hasMic,
                    onRequestMicPermission = {
                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotif) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onStartRecording = {
                        RecorderForegroundService.sendAction(context, RecorderForegroundService.ACTION_START)
                    },
                    onPauseResumeRecording = {
                        RecorderForegroundService.sendAction(context, RecorderForegroundService.ACTION_PAUSE_RESUME)
                    },
                    onDropBookmark = {
                        RecorderForegroundService.sendAction(context, RecorderForegroundService.ACTION_BOOKMARK)
                    },
                    onStopAndSave = {
                        RecorderForegroundService.sendAction(context, RecorderForegroundService.ACTION_STOP_SAVE)
                    },
                    onCancelRecording = {
                        RecorderForegroundService.sendAction(context, RecorderForegroundService.ACTION_CANCEL)
                    },
                    onToggleFavorite = { item ->
                        val updated = recordings.map { if (it.id == item.id) it.copy(isFavorite = !it.isFavorite) else it }
                        recordings = updated
                        storage.saveRecordings(updated)
                    },
                    onRenameRecording = { item, newTitle ->
                        val updated = recordings.map { if (it.id == item.id) it.copy(title = newTitle) else it }
                        recordings = updated
                        storage.saveRecordings(updated)
                    },
                    onShareRecording = { item ->
                        runCatching {
                            val file = File(item.filePath)
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = item.format.mime
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share ${item.title}"))
                        }
                    },
                    onExportRecording = { item ->
                        pendingExportItem = item
                        val safe = item.title.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "recording" }
                        exportLauncher.launch("$safe.${item.format.ext}")
                    },
                    onDeleteRecording = { item ->
                        File(item.filePath).delete()
                        val updated = recordings.filterNot { it.id == item.id }
                        recordings = updated
                        storage.saveRecordings(updated)
                    },
                    onOpenSettings = { showSettings = true }
                )
            }
        }
    }
}
