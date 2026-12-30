/*
 * Copyright (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby.geq.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import co.aospa.dolby.R
import co.aospa.dolby.geq.data.BandGain
import com.android.settingslib.spa.framework.theme.SettingsShape
import com.android.settingslib.spa.framework.theme.SettingsSpace
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

private const val MIN_GAIN_DB = -12f
private const val MAX_GAIN_DB = 12f
private const val GAIN_RANGE_DB = MAX_GAIN_DB - MIN_GAIN_DB
private const val Q4_SCALE = 16f
private const val MIN_GAIN_RAW = -192
private const val MAX_GAIN_RAW = 192
private const val ZERO_SNAP_THRESHOLD_DB = 0.45f

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WaveformEqualizerCard(
    bandGains: List<BandGain>,
    onBandGainChanged: (index: Int, gain: Int) -> Unit,
    onResetBars: () -> Unit,
    onSavePreset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val colorScheme = MaterialTheme.colorScheme
    val cardBg = colorScheme.surfaceBright
    val accent = colorScheme.primary
    val guideColor = colorScheme.outlineVariant.copy(alpha = 0.5f)
    val subGuideColor = colorScheme.outlineVariant.copy(alpha = 0.28f)
    val mutedText = colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    val secondaryText = colorScheme.onSurfaceVariant

    val targetDbGains = remember(bandGains) {
        bandGains.map { (it.gain / Q4_SCALE).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB) }
    }
    val hasNonZeroBands = remember(bandGains) {
        bandGains.any { it.gain != 0 }
    }

    Surface(
        shape = SettingsShape.CornerLarge2,
        color = cardBg,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = SettingsSpace.small2,
                    bottom = SettingsSpace.extraSmall7,
                    start = SettingsSpace.extraSmall5,
                    end = SettingsSpace.extraSmall5,
                ),
        ) {
            var canvasWidth by remember { mutableFloatStateOf(0f) }
            var canvasHeight by remember { mutableFloatStateOf(0f) }
            var activeDraggingBand by remember { mutableIntStateOf(-1) }
            var localBandGains by remember { mutableStateOf(targetDbGains) }

            val currentOnBandGainChanged by rememberUpdatedState(onBandGainChanged)

            LaunchedEffect(targetDbGains) {
                if (activeDraggingBand != -1) return@LaunchedEffect
                val from = localBandGains
                // Own drags echo back unchanged; external changes (preset switch, reset, tone shaper) morph smoothly
                val external = from.size == targetDbGains.size &&
                    from.indices.any { abs(from[it] - targetDbGains[it]) > 0.05f }
                if (!external) {
                    localBandGains = targetDbGains
                    return@LaunchedEffect
                }
                animate(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.75f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                ) { t, _ ->
                    if (activeDraggingBand == -1) {
                        localBandGains = targetDbGains.mapIndexed { i, to ->
                            from[i] + (to - from[i]) * t
                        }
                    }
                }
                if (activeDraggingBand == -1) {
                    localBandGains = targetDbGains
                }
            }

            // Top row of 10 dB readouts (tap non-zero band to reset that band to 0 dB)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                bandGains.forEachIndexed { index, _ ->
                    val gainDb = localBandGains.getOrElse(index) { 0f }
                    val roundedDb = gainDb.roundToInt()
                    val isNonZero = abs(gainDb) >= 0.05f
                    val displayText = when {
                        roundedDb > 0 -> "+$roundedDb"
                        roundedDb < 0 -> "$roundedDb"
                        else -> "0"
                    }
                    Text(
                        text = displayText,
                        style = MaterialTheme.typography.labelSmallEmphasized,
                        color = if (isNonZero) accent else mutedText,
                        modifier = Modifier
                            .weight(1f)
                            .clip(SettingsShape.CornerExtraSmall2)
                            .clickable {
                                if (isNonZero) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    localBandGains = localBandGains.toMutableList().also {
                                        if (index in it.indices) it[index] = 0f
                                    }
                                    currentOnBandGainChanged(index, 0)
                                }
                            }
                            .padding(vertical = SettingsSpace.extraSmall1),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = Modifier.height(SettingsSpace.extraSmall4))

            // Expanded interactive 10-band waveform canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(272.dp)
                    .onSizeChanged { size ->
                        canvasWidth = size.width.toFloat()
                        canvasHeight = size.height.toFloat()
                    }
                    .pointerInput(bandGains.size) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val bandCount = bandGains.size
                            if (bandCount == 0 || canvasWidth <= 0f || canvasHeight <= 0f) {
                                return@awaitEachGesture
                            }

                            val colWidth = canvasWidth / bandCount
                            val verticalPadding = 22f
                            val usableHeight = (canvasHeight - verticalPadding * 2f).coerceAtLeast(1f)

                            val hitRadiusPx = 44.dp.toPx()
                            var targetBand = -1
                            var minDistanceSq = Float.MAX_VALUE

                            val snapshotGains = localBandGains

                            for (i in 0 until bandCount) {
                                val gainDb = snapshotGains.getOrElse(i) { 0f }
                                    .coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
                                val normalized = (gainDb - MIN_GAIN_DB) / GAIN_RANGE_DB
                                val ptX = i * colWidth + colWidth / 2f
                                val ptY = verticalPadding + (1f - normalized) * usableHeight

                                val dx = down.position.x - ptX
                                val dy = down.position.y - ptY
                                val distSq = dx * dx + dy * dy
                                if (distSq <= hitRadiusPx * hitRadiusPx && distSq < minDistanceSq) {
                                    minDistanceSq = distSq
                                    targetBand = i
                                }
                            }

                            if (targetBand == -1) {
                                return@awaitEachGesture
                            }

                            val activeBand = targetBand
                            activeDraggingBand = activeBand
                            down.consume()

                            fun calculateGainDb(y: Float): Float {
                                val relativeY = (y - verticalPadding).coerceIn(0f, usableHeight)
                                val normalized = 1f - (relativeY / usableHeight)
                                val rawGain = (normalized * GAIN_RANGE_DB + MIN_GAIN_DB)
                                    .coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
                                return if (abs(rawGain) < ZERO_SNAP_THRESHOLD_DB) 0f else rawGain
                            }

                            var lastIntGain = round(snapshotGains.getOrElse(activeBand) { 0f }).toInt()
                            var wasInZeroSnap = abs(snapshotGains.getOrElse(activeBand) { 0f }) < 0.05f

                            fun applyGain(y: Float) {
                                val newGainDb = calculateGainDb(y)
                                val isNowZero = newGainDb == 0f
                                val currentInt = round(newGainDb).toInt()

                                if (isNowZero && !wasInZeroSnap) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    wasInZeroSnap = true
                                    lastIntGain = 0
                                } else if (!isNowZero && wasInZeroSnap) {
                                    wasInZeroSnap = false
                                } else if (currentInt != lastIntGain) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    lastIntGain = currentInt
                                }

                                val scaledGain = (newGainDb * Q4_SCALE).roundToInt()
                                    .coerceIn(MIN_GAIN_RAW, MAX_GAIN_RAW)
                                val displayDb = scaledGain / Q4_SCALE

                                localBandGains = localBandGains.toMutableList().also {
                                    if (activeBand in it.indices) it[activeBand] = displayDb
                                }
                                currentOnBandGainChanged(activeBand, scaledGain)
                            }

                            applyGain(down.position.y)

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!pointer.pressed) break

                                    pointer.consume()
                                    applyGain(pointer.position.y)
                                }
                            } finally {
                                activeDraggingBand = -1
                            }
                        }
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    canvasWidth = size.width
                    canvasHeight = size.height
                    val bandCount = bandGains.size
                    if (bandCount == 0) return@Canvas

                    val colWidth = size.width / bandCount
                    val verticalPadding = 22f
                    val usableHeight = (size.height - verticalPadding * 2f).coerceAtLeast(1f)
                    val points = ArrayList<Offset>(bandCount)

                    val startX = colWidth / 2f
                    val endX = size.width - colWidth / 2f
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f)

                    // Horizontal reference lines (+12, +6, 0, -6, -12 dB)
                    for (step in -2..2) {
                        val y = verticalPadding + (0.5f - step * 0.25f) * usableHeight
                        val isZero = step == 0
                        drawLine(
                            color = if (isZero) guideColor else subGuideColor,
                            start = Offset(startX, y),
                            end = Offset(endX, y),
                            strokeWidth = if (isZero) 1.25.dp.toPx() else 1.dp.toPx(),
                            pathEffect = if (isZero) null else dashEffect,
                        )
                    }

                    // Vertical band guide lines and control points
                    for (i in 0 until bandCount) {
                        val gainDb = localBandGains.getOrElse(i) { 0f }
                            .coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
                        val normalized = (gainDb - MIN_GAIN_DB) / GAIN_RANGE_DB
                        val x = i * colWidth + colWidth / 2f
                        val y = verticalPadding + (1f - normalized) * usableHeight
                        points.add(Offset(x, y))

                        drawLine(
                            color = guideColor,
                            start = Offset(x, verticalPadding),
                            end = Offset(x, size.height - verticalPadding),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }

                    // Smooth cubic Bezier curve with horizontal tangents (allEQ style)
                    val curvePath = Path().apply {
                        moveTo(points[0].x, points[0].y)
                        for (i in 0 until points.size - 1) {
                            val p0 = points[i]
                            val p1 = points[i + 1]
                            val controlX = (p0.x + p1.x) / 2f
                            cubicTo(controlX, p0.y, controlX, p1.y, p1.x, p1.y)
                        }
                    }

                    // Vertical gradient fill underneath the curve
                    val fillPath = Path().apply {
                        addPath(curvePath)
                        lineTo(points.last().x, size.height)
                        lineTo(points.first().x, size.height)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(accent.copy(alpha = 0.25f), Color.Transparent),
                        ),
                    )

                    // Curve stroke
                    drawPath(
                        path = curvePath,
                        color = accent,
                        style = Stroke(
                            width = 3.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )

                    // Draggable band handles
                    points.forEachIndexed { index, pt ->
                        val isDraggingThis = index == activeDraggingBand
                        if (isDraggingThis) {
                            drawCircle(
                                color = accent.copy(alpha = 0.35f),
                                radius = 16.dp.toPx(),
                                center = pt,
                            )
                        }
                        drawCircle(
                            color = cardBg,
                            radius = if (isDraggingThis) 9.dp.toPx() else 7.dp.toPx(),
                            center = pt,
                        )
                        drawCircle(
                            color = accent,
                            radius = if (isDraggingThis) 7.dp.toPx() else 5.dp.toPx(),
                            center = pt,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(SettingsSpace.extraSmall5))

            // Bottom row of 10 frequency labels
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                bandGains.forEach { bg ->
                    Text(
                        text = formatBandShort(bg.band),
                        style = MaterialTheme.typography.labelSmall,
                        color = secondaryText,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = Modifier.height(SettingsSpace.extraSmall7))

            // Bottom action row: Reset bars (left) + Save (bottom right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsSpace.extraSmall2),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        onResetBars()
                    },
                    enabled = hasNonZeroBands,
                    shape = SettingsShape.CornerFull,
                    contentPadding = PaddingValues(
                        horizontal = SettingsSpace.extraSmall7,
                        vertical = SettingsSpace.extraSmall4,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(SettingsSpace.extraSmall3))
                    Text(
                        text = stringResource(R.string.dolby_geq_reset_bars),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                Button(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        onSavePreset()
                    },
                    shape = SettingsShape.CornerFull,
                    contentPadding = PaddingValues(
                        horizontal = SettingsSpace.small1,
                        vertical = SettingsSpace.extraSmall4,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Save,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(SettingsSpace.extraSmall3))
                    Text(
                        text = stringResource(R.string.dolby_geq_save_inline),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

private fun formatBandShort(freq: Int): String =
    if (freq >= 1000) "${freq / 1000}k" else "$freq"
