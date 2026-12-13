package com.picxy.recorder.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.picxy.recorder.data.RecordingBookmark
import com.picxy.recorder.ui.theme.PicxyColors

val LocalRecHaptics = compositionLocalOf { true }

@Composable
fun ProvideRecHaptics(enabled: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalRecHaptics provides enabled, content = content)
}

@Composable
fun TablerIcon(
    @DrawableRes resId: Int,
    tint: Color = PicxyColors.PureWhite,
    size: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    Icon(
        painter = painterResource(resId),
        contentDescription = null,
        tint = tint,
        modifier = modifier.size(size)
    )
}

@Composable
fun RecIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    filled: Boolean = false,
    enabled: Boolean = true,
    content: @Composable (Color) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val hapticsOn = LocalRecHaptics.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.91f else 1f,
        animationSpec = spring(stiffness = 700f, dampingRatio = 0.72f),
        label = "rec_icon_scale"
    )
    val bg = when {
        !enabled -> PicxyColors.SurfaceDark
        filled -> PicxyColors.PureWhite
        else -> PicxyColors.SurfaceElevated
    }
    val tint = when {
        !enabled -> PicxyColors.TextMuted
        filled -> PicxyColors.PureBlack
        else -> PicxyColors.PureWhite
    }

    Box(
        modifier = modifier
            .scale(scale)
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, if (filled && enabled) PicxyColors.PureWhite else PicxyColors.Hairline, CircleShape)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null) {
                if (hapticsOn) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        content(tint)
    }
}

@Composable
fun RecToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val hapticsOn = LocalRecHaptics.current
    val track by animateColorAsState(if (checked) PicxyColors.PureWhite else PicxyColors.SurfaceElevated, tween(200), label = "t")
    val thumb by animateColorAsState(if (checked) PicxyColors.PureBlack else PicxyColors.TextSecondary, tween(200), label = "th")
    val off by animateDpAsState(if (checked) 22.dp else 3.dp, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "o")

    Box(
        modifier = Modifier
            .size(48.dp, 28.dp)
            .clip(CircleShape)
            .background(track)
            .border(1.dp, if (checked) PicxyColors.PureWhite else PicxyColors.SubtleBorder, CircleShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                if (hapticsOn) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = off)
                .size(22.dp)
                .clip(CircleShape)
                .background(thumb)
        )
    }
}

/**
 * Real-time scrolling OLED monochrome waveform for active microphone capture.
 */
@Composable
fun LiveWaveformCanvas(
    bars: List<Float>,
    isRecording: Boolean,
    isPaused: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(128.dp)
    ) {
        val midY = size.height / 2f
        // Center hairline axis
        drawLine(
            color = PicxyColors.Hairline,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx()
        )

        val slots = 60
        val barWidth = 2.6.dp.toPx()
        val gap = (size.width - slots * barWidth) / (slots - 1).coerceAtLeast(1)
        val maxH = size.height * 0.88f

        for (i in 0 until slots) {
            val sampleIdx = bars.size - slots + i
            val amp = if (sampleIdx in bars.indices) bars[sampleIdx] else 0.05f
            val h = (amp * maxH).coerceAtLeast(4.dp.toPx())
            val x = i * (barWidth + gap)
            val color = when {
                !isRecording -> PicxyColors.Hairline
                isPaused -> PicxyColors.TextMuted
                i >= slots - 6 -> PicxyColors.PureWhite
                else -> PicxyColors.OffWhite.copy(alpha = 0.72f)
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, midY - h / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

/**
 * Interactive touch-to-scrub playback waveform with bookmark pins.
 */
@Composable
fun ScrubbableWaveformCanvas(
    bars: List<Float>,
    progressFraction: Float,
    durationMs: Long,
    bookmarks: List<RecordingBookmark>,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeBars = if (bars.isEmpty()) List(64) { 0.14f } else bars

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(74.dp)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeekFraction(frac)
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeekFraction(frac)
                }
            }
    ) {
        val midY = size.height / 2f
        val count = safeBars.size.coerceAtLeast(1)
        val barWidth = (size.width / (count * 1.9f)).coerceIn(2.dp.toPx(), 4.dp.toPx())
        val step = if (count > 1) (size.width - barWidth) / (count - 1) else 0f
        val maxH = size.height * 0.80f

        safeBars.forEachIndexed { idx, amp ->
            val x = idx * step
            val frac = idx.toFloat() / count.toFloat()
            val h = (amp.coerceIn(0.06f, 1f) * maxH).coerceAtLeast(4.dp.toPx())
            val played = frac <= progressFraction
            drawRoundRect(
                color = if (played) PicxyColors.PureWhite else PicxyColors.SubtleBorder,
                topLeft = Offset(x, midY - h / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }

        // Bookmark dots along top rail
        if (durationMs > 0L) {
            bookmarks.forEach { bm ->
                val bx = (bm.timeMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) * size.width
                drawCircle(color = PicxyColors.PureWhite, radius = 2.6.dp.toPx(), center = Offset(bx, 3.dp.toPx()))
            }
        }

        // Crisp vertical playhead line
        val headX = (progressFraction.coerceIn(0f, 1f) * size.width)
        drawLine(
            color = PicxyColors.PureWhite,
            start = Offset(headX, 0f),
            end = Offset(headX, size.height),
            strokeWidth = 1.6.dp.toPx()
        )
    }
}
