package com.picxy.recorder.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.picxy.recorder.R
import com.picxy.recorder.audio.AudioPlayerController
import com.picxy.recorder.audio.LiveRecordingUiState
import com.picxy.recorder.data.AudioFormatOption
import com.picxy.recorder.data.RecorderSettings
import com.picxy.recorder.data.RecordingItem
import com.picxy.recorder.ui.components.LiveWaveformCanvas
import com.picxy.recorder.ui.components.RecIconButton
import com.picxy.recorder.ui.components.ScrubbableWaveformCanvas
import com.picxy.recorder.ui.components.TablerIcon
import com.picxy.recorder.ui.theme.InterFontFamily
import com.picxy.recorder.ui.theme.PicxyColors
import com.picxy.recorder.util.RecorderUtils
import java.util.Locale

enum class RecorderTab(val label: String) {
    RECORD("Record"),
    LIBRARY("Library")
}

@Composable
fun RecorderHomeScreen(
    liveState: LiveRecordingUiState,
    recordings: List<RecordingItem>,
    settings: RecorderSettings,
    player: AudioPlayerController,
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onStartRecording: () -> Unit,
    onPauseResumeRecording: () -> Unit,
    onDropBookmark: () -> Unit,
    onStopAndSave: () -> Unit,
    onCancelRecording: () -> Unit,
    onToggleFavorite: (RecordingItem) -> Unit,
    onRenameRecording: (RecordingItem, String) -> Unit,
    onShareRecording: (RecordingItem) -> Unit,
    onExportRecording: (RecordingItem) -> Unit,
    onDeleteRecording: (RecordingItem) -> Unit,
    onOpenSettings: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(RecorderTab.RECORD) }

    LaunchedEffect(player.isPlaying) {
        while (player.isPlaying) {
            withFrameNanos { player.syncPosition() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PicxyColors.PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header + Minimal Segmented Pill Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("PICXY RECORDER", style = MaterialTheme.typography.labelMedium, color = PicxyColors.TextSecondary)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (selectedTab == RecorderTab.RECORD) "Studio" else "Library (${recordings.size})",
                    style = MaterialTheme.typography.headlineMedium,
                    color = PicxyColors.PureWhite
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(PicxyColors.SurfaceDark)
                        .border(1.dp, PicxyColors.Hairline, CircleShape)
                        .padding(3.dp)
                ) {
                    RecorderTab.entries.forEach { tab ->
                        val active = tab == selectedTab
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) PicxyColors.PureWhite else PicxyColors.SurfaceDark)
                                .clickable { selectedTab = tab }
                                .padding(horizontal = 13.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) PicxyColors.PureBlack else PicxyColors.TextSecondary
                            )
                        }
                    }
                }

                RecIconButton(onClick = onOpenSettings, size = 36.dp) { tint ->
                    TablerIcon(R.drawable.ic_tabler_settings, tint = tint, size = 18.dp)
                }
            }
        }

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            modifier = Modifier.weight(1f),
            label = "rec_tab_switch"
        ) { tab ->
            when (tab) {
                RecorderTab.RECORD -> RecordStudioContent(
                    liveState = liveState,
                    settings = settings,
                    hasMicPermission = hasMicPermission,
                    onRequestMicPermission = onRequestMicPermission,
                    onStart = {
                        player.stopAndRelease()
                        onStartRecording()
                    },
                    onPauseResume = onPauseResumeRecording,
                    onBookmark = onDropBookmark,
                    onStopSave = onStopAndSave,
                    onCancel = onCancelRecording
                )

                RecorderTab.LIBRARY -> LibraryContent(
                    recordings = recordings,
                    player = player,
                    onToggleFavorite = onToggleFavorite,
                    onRename = onRenameRecording,
                    onShare = onShareRecording,
                    onExport = onExportRecording,
                    onDelete = onDeleteRecording
                )
            }
        }
    }
}

@Composable
private fun RecordStudioContent(
    liveState: LiveRecordingUiState,
    settings: RecorderSettings,
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onStart: () -> Unit,
    onPauseResume: () -> Unit,
    onBookmark: () -> Unit,
    onStopSave: () -> Unit,
    onCancel: () -> Unit
) {
    val pulseTransition = rememberInfiniteTransition(label = "rec_dot_pulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "dot_a"
    )

    val specText = if (settings.format == AudioFormatOption.M4A) {
        "M4A · ${settings.sampleRate / 1000.0} kHz · ${settings.bitrateKbps} kbps"
    } else {
        "WAV 16-bit · ${settings.sampleRate / 1000.0} kHz · Lossless"
    }

    Box {
        val glassBackdrop = rememberLayerBackdrop {
            drawRect(PicxyColors.PureBlack)
            drawContent()
        }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .layerBackdrop(glassBackdrop)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Spec Pill + Live Status
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(PicxyColors.SurfaceDark)
                .border(1.dp, PicxyColors.Hairline, CircleShape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (liveState.isRecording) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .alpha(if (liveState.isPaused) 0.4f else dotAlpha)
                        .clip(CircleShape)
                        .background(PicxyColors.PureWhite)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (liveState.isPaused) "PAUSED" else "RECORDING",
                    style = MaterialTheme.typography.labelSmall,
                    color = PicxyColors.PureWhite
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Text(specText, style = MaterialTheme.typography.labelSmall, color = PicxyColors.TextSecondary)
        }

        // Hero Timer + Live 60fps Waveform
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = RecorderUtils.formatTimerWithTenths(liveState.elapsedMs),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 62.sp,
                    fontWeight = FontWeight.Light,
                    fontFeatureSettings = "tnum"
                ),
                color = if (liveState.isRecording) PicxyColors.PureWhite else PicxyColors.TextSecondary
            )

            Spacer(modifier = Modifier.height(28.dp))

            LiveWaveformCanvas(
                bars = liveState.liveBars,
                isRecording = liveState.isRecording,
                isPaused = liveState.isPaused
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Dropped Bookmarks Strip
            if (liveState.bookmarks.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    liveState.bookmarks.forEach { bm ->
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(PicxyColors.SurfaceElevated)
                                .border(1.dp, PicxyColors.Hairline, CircleShape)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TablerIcon(R.drawable.ic_tabler_flag, tint = PicxyColors.PureWhite, size = 12.dp)
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = RecorderUtils.formatClockDuration(bm.timeMs),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = PicxyColors.OffWhite
                            )
                        }
                    }
                }
            } else if (!hasMicPermission) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(PicxyColors.SurfaceElevated)
                        .border(1.dp, PicxyColors.SubtleBorder, CircleShape)
                        .clickable { onRequestMicPermission() }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TablerIcon(R.drawable.ic_tabler_alert_circle, tint = PicxyColors.PureWhite, size = 16.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Allow Microphone Access", style = MaterialTheme.typography.labelLarge, color = PicxyColors.PureWhite)
                }
            } else {
                Text(
                    text = if (liveState.isRecording) "Tap flag to mark key moments" else "Tap microphone to start capturing",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PicxyColors.TextMuted
                )
            }

            if (liveState.errorMessage != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(liveState.errorMessage, style = MaterialTheme.typography.bodyMedium, color = PicxyColors.OffWhite)
            }
        }

        // Bottom Studio Transport Controls (rendered as Liquid Glass overlay below)
        Spacer(modifier = Modifier.fillMaxWidth().height(98.dp))
    }
        // Bottom Studio Transport Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(start = 24.dp, end = 24.dp, bottom = 16.dp)
                .drawBackdrop(
                    backdrop = glassBackdrop,
                    shape = { RoundedCornerShape(28.dp) },
                    effects = {
                        vibrancy()
                        blur(6f.dp.toPx())
                        lens(14f.dp.toPx(), 28f.dp.toPx())
                    },
                    onDrawSurface = { drawRect(PicxyColors.SurfaceDark.copy(alpha = 0.6f)) }
                )
                .padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (liveState.isRecording) {
                RecIconButton(onClick = onCancel, size = 50.dp) { tint ->
                    TablerIcon(R.drawable.ic_tabler_x, tint = tint, size = 20.dp)
                }
                RecIconButton(onClick = onBookmark, size = 50.dp) { tint ->
                    TablerIcon(R.drawable.ic_tabler_flag, tint = tint, size = 19.dp)
                }
            } else {
                Spacer(modifier = Modifier.size(50.dp))
            }

            // Central Record / Pause-Resume Tactile Button
            val innerCorner by animateDpAsState(
                targetValue = if (liveState.isRecording && !liveState.isPaused) 14.dp else 30.dp,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                label = "rec_morph"
            )
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .border(2.dp, PicxyColors.PureWhite, CircleShape)
                    .clickable {
                        if (!hasMicPermission) {
                            onRequestMicPermission()
                        } else if (!liveState.isRecording) {
                            onStart()
                        } else {
                            onPauseResume()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(if (liveState.isRecording && !liveState.isPaused) 34.dp else 62.dp)
                        .clip(RoundedCornerShape(innerCorner))
                        .background(PicxyColors.PureWhite),
                    contentAlignment = Alignment.Center
                ) {
                    if (!liveState.isRecording) {
                        TablerIcon(R.drawable.ic_tabler_microphone, tint = PicxyColors.PureBlack, size = 26.dp)
                    } else if (liveState.isPaused) {
                        TablerIcon(R.drawable.ic_tabler_player_play, tint = PicxyColors.PureBlack, size = 24.dp)
                    } else {
                        TablerIcon(R.drawable.ic_tabler_player_pause, tint = PicxyColors.PureBlack, size = 18.dp)
                    }
                }
            }

            if (liveState.isRecording) {
                RecIconButton(onClick = onStopSave, filled = true, size = 50.dp) { tint ->
                    TablerIcon(R.drawable.ic_tabler_check, tint = tint, size = 21.dp)
                }
            } else {
                Spacer(modifier = Modifier.size(50.dp))
            }
        }
    }
}

@Composable
private fun LibraryContent(
    recordings: List<RecordingItem>,
    player: AudioPlayerController,
    onToggleFavorite: (RecordingItem) -> Unit,
    onRename: (RecordingItem, String) -> Unit,
    onShare: (RecordingItem) -> Unit,
    onExport: (RecordingItem) -> Unit,
    onDelete: (RecordingItem) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var renamingItem by remember { mutableStateOf<RecordingItem?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deletingItem by remember { mutableStateOf<RecordingItem?>(null) }

    val filtered = remember(recordings, search, favoritesOnly) {
        recordings.filter { item ->
            (!favoritesOnly || item.isFavorite) &&
                (search.isBlank() || item.title.contains(search.trim(), ignoreCase = true))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
    ) {
        // Search + Filter
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(PicxyColors.SurfaceDark)
                    .border(1.dp, PicxyColors.Hairline, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TablerIcon(R.drawable.ic_tabler_search, tint = PicxyColors.TextMuted, size = 17.dp)
                Spacer(modifier = Modifier.width(8.dp))
                BasicTextField(
                    value = search,
                    onValueChange = { search = it },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = InterFontFamily, fontSize = 14.sp, color = PicxyColors.PureWhite),
                    cursorBrush = SolidColor(PicxyColors.PureWhite),
                    decorationBox = { inner ->
                        if (search.isEmpty()) Text("Search recordings...", style = MaterialTheme.typography.bodyMedium, color = PicxyColors.TextMuted)
                        inner()
                    },
                    modifier = Modifier.weight(1f)
                )
                if (search.isNotEmpty()) {
                    TablerIcon(R.drawable.ic_tabler_x, tint = PicxyColors.TextSecondary, size = 15.dp, modifier = Modifier.clickable { search = "" })
                }
            }

            RecIconButton(onClick = { favoritesOnly = !favoritesOnly }, filled = favoritesOnly, size = 42.dp) { tint ->
                TablerIcon(R.drawable.ic_tabler_star, tint = tint, size = 18.dp)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TablerIcon(R.drawable.ic_tabler_wave_sine, tint = PicxyColors.TextMuted, size = 34.dp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("No recordings yet", style = MaterialTheme.typography.titleMedium, color = PicxyColors.TextSecondary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Switch to Record to capture studio audio", style = MaterialTheme.typography.bodyMedium, color = PicxyColors.TextMuted)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    val isActive = player.activeItem?.id == item.id
                    RecordingCard(
                        item = item,
                        isActive = isActive,
                        isPlaying = isActive && player.isPlaying,
                        positionMs = if (isActive) player.positionMs else 0L,
                        durationMs = if (isActive && player.durationMs > 0L) player.durationMs else item.durationMs,
                        speed = player.speed,
                        onPlayToggle = { player.loadAndPlay(item) },
                        onSeekFraction = { frac ->
                            if (!isActive) player.loadAndPlay(item)
                            player.seekFraction(frac)
                        },
                        onSeekMs = { ms ->
                            if (!isActive) player.loadAndPlay(item)
                            player.seekTo(ms)
                        },
                        onSkipBack = { player.skipBy(-10_000L) },
                        onSkipFwd = { player.skipBy(10_000L) },
                        onCycleSpeed = { player.cycleSpeed() },
                        onFavorite = { onToggleFavorite(item) },
                        onRename = {
                            renamingItem = item
                            renameText = item.title
                        },
                        onShare = { onShare(item) },
                        onExport = { onExport(item) },
                        onDelete = { deletingItem = item },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }

    if (renamingItem != null) {
        val target = renamingItem!!
        AlertDialog(
            onDismissRequest = { renamingItem = null },
            containerColor = PicxyColors.SurfaceDark,
            titleContentColor = PicxyColors.PureWhite,
            title = { Text("Rename Recording", style = MaterialTheme.typography.titleLarge) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { if (it.length <= 48) renameText = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PicxyColors.PureWhite,
                        unfocusedBorderColor = PicxyColors.Hairline,
                        focusedTextColor = PicxyColors.PureWhite,
                        unfocusedTextColor = PicxyColors.PureWhite,
                        cursorColor = PicxyColors.PureWhite
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (renameText.isNotBlank()) onRename(target, renameText.trim())
                    renamingItem = null
                }) { Text("Save", color = PicxyColors.PureWhite) }
            },
            dismissButton = {
                TextButton(onClick = { renamingItem = null }) { Text("Cancel", color = PicxyColors.TextSecondary) }
            }
        )
    }

    if (deletingItem != null) {
        val target = deletingItem!!
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            containerColor = PicxyColors.SurfaceDark,
            titleContentColor = PicxyColors.PureWhite,
            title = { Text("Delete Recording?", style = MaterialTheme.typography.titleLarge) },
            text = { Text("Permanently remove \"${target.title}\"?", color = PicxyColors.TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    player.stopIfMatching(target.id)
                    onDelete(target)
                    deletingItem = null
                }) { Text("Delete", color = PicxyColors.PureWhite) }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) { Text("Cancel", color = PicxyColors.TextSecondary) }
            }
        )
    }
}

@Composable
private fun RecordingCard(
    item: RecordingItem,
    isActive: Boolean,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    speed: Float,
    onPlayToggle: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onSeekMs: (Long) -> Unit,
    onSkipBack: () -> Unit,
    onSkipFwd: () -> Unit,
    onCycleSpeed: () -> Unit,
    onFavorite: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(PicxyColors.SurfaceDark)
            .border(1.dp, if (isActive) PicxyColors.SubtleBorder else PicxyColors.Hairline, RoundedCornerShape(22.dp))
            .clickable { onPlayToggle() }
            .padding(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                RecIconButton(onClick = onPlayToggle, filled = isActive, size = 40.dp) { tint ->
                    TablerIcon(
                        if (isPlaying) R.drawable.ic_tabler_player_pause else R.drawable.ic_tabler_player_play,
                        tint = tint,
                        size = 18.dp
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = PicxyColors.PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "${RecorderUtils.formatDate(item.createdAt)} · ${item.format.ext.uppercase(Locale.US)} · ${RecorderUtils.formatFileSize(item.fileSizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = PicxyColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = RecorderUtils.formatClockDuration(item.durationMs),
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = PicxyColors.OffWhite
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { onFavorite() },
                    contentAlignment = Alignment.Center
                ) {
                    TablerIcon(
                        R.drawable.ic_tabler_star,
                        tint = if (item.isFavorite) PicxyColors.PureWhite else PicxyColors.TextMuted,
                        size = 16.dp
                    )
                }
            }
        }

        // Expanded Interactive Waveform Player when active
        AnimatedVisibility(visible = isActive) {
            Column(modifier = Modifier.padding(top = 16.dp)) {
                val frac = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                ScrubbableWaveformCanvas(
                    bars = item.waveform,
                    progressFraction = frac,
                    durationMs = durationMs,
                    bookmarks = item.bookmarks,
                    onSeekFraction = onSeekFraction
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = RecorderUtils.formatClockDuration(positionMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = PicxyColors.PureWhite
                    )
                    Text(
                        text = RecorderUtils.formatClockDuration(durationMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = PicxyColors.TextSecondary
                    )
                }

                // Tappable Bookmark Jump Chips
                if (item.bookmarks.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item.bookmarks.forEach { bm ->
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(PicxyColors.SurfaceElevated)
                                    .border(1.dp, PicxyColors.Hairline, CircleShape)
                                    .clickable { onSeekMs(bm.timeMs) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TablerIcon(R.drawable.ic_tabler_flag, tint = PicxyColors.PureWhite, size = 11.dp)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = RecorderUtils.formatClockDuration(bm.timeMs),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = PicxyColors.OffWhite
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Transport + Action Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(PicxyColors.SurfaceElevated)
                                .border(1.dp, PicxyColors.Hairline, CircleShape)
                                .clickable { onCycleSpeed() }
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.2gx", speed),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = PicxyColors.PureWhite
                            )
                        }
                        RecIconButton(onClick = onSkipBack, size = 34.dp) { tint ->
                            TablerIcon(R.drawable.ic_tabler_rewind_backward_10, tint = tint, size = 16.dp)
                        }
                        RecIconButton(onClick = onSkipFwd, size = 34.dp) { tint ->
                            TablerIcon(R.drawable.ic_tabler_rewind_forward_10, tint = tint, size = 16.dp)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RecIconButton(onClick = onRename, size = 34.dp) { tint ->
                            TablerIcon(R.drawable.ic_tabler_pencil, tint = tint, size = 15.dp)
                        }
                        RecIconButton(onClick = onExport, size = 34.dp) { tint ->
                            TablerIcon(R.drawable.ic_tabler_download, tint = tint, size = 15.dp)
                        }
                        RecIconButton(onClick = onShare, size = 34.dp) { tint ->
                            TablerIcon(R.drawable.ic_tabler_share, tint = tint, size = 15.dp)
                        }
                        RecIconButton(onClick = onDelete, size = 34.dp) { tint ->
                            TablerIcon(R.drawable.ic_tabler_trash, tint = tint, size = 15.dp)
                        }
                    }
                }
            }
        }
    }
}
