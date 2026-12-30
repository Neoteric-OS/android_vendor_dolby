/*
 * Copyright (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby.geq.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import co.aospa.dolby.R
import co.aospa.dolby.geq.data.BandGain
import com.android.settingslib.spa.framework.theme.SettingsShape
import com.android.settingslib.spa.framework.theme.SettingsSpace
import com.android.settingslib.spa.framework.theme.surfaceTone
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TONE_MIN_DB = -12f
private const val TONE_MAX_DB = 12f
private const val TONE_Q4_SCALE = 16f
private const val TONE_MIN_RAW = -192
private const val TONE_MAX_RAW = 192
private const val TONE_ZERO_SNAP_DB = 0.35f

private val BASS_INDICES = listOf(0, 1, 2)       // 32, 64, 125 Hz
private val MIDS_INDICES = listOf(3, 4, 5, 6)    // 250, 500, 1k, 2k Hz
private val TREBLE_INDICES = listOf(7, 8, 9)     // 4k, 8k, 16k Hz

@Composable
fun ToneShaperCard(
    bandGains: List<BandGain>,
    onBandGainsChanged: (List<Int>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        shape = SettingsShape.CornerLarge2,
        color = colorScheme.surfaceBright,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsSpace.small2, vertical = SettingsSpace.extraSmall7),
            verticalArrangement = Arrangement.spacedBy(SettingsSpace.extraSmall4),
        ) {
            ToneRegionSlider(
                label = stringResource(R.string.dolby_geq_tone_bass),
                rangeHint = "32 – 125 Hz",
                indices = BASS_INDICES,
                bandGains = bandGains,
                onBandGainsChanged = onBandGainsChanged,
            )

            ToneRegionSlider(
                label = stringResource(R.string.dolby_geq_tone_mids),
                rangeHint = "250 Hz – 2 kHz",
                indices = MIDS_INDICES,
                bandGains = bandGains,
                onBandGainsChanged = onBandGainsChanged,
            )

            ToneRegionSlider(
                label = stringResource(R.string.dolby_geq_tone_treble),
                rangeHint = "4 – 16 kHz",
                indices = TREBLE_INDICES,
                bandGains = bandGains,
                onBandGainsChanged = onBandGainsChanged,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ToneRegionSlider(
    label: String,
    rangeHint: String,
    indices: List<Int>,
    bandGains: List<BandGain>,
    onBandGainsChanged: (List<Int>) -> Unit,
) {
    val view = LocalView.current
    val colorScheme = MaterialTheme.colorScheme

    val groupAverageDb = remember(bandGains) {
        if (bandGains.size < 10) 0f
        else indices.map { bandGains[it].gain / TONE_Q4_SCALE }.average().toFloat()
            .coerceIn(TONE_MIN_DB, TONE_MAX_DB)
    }

    var sliderDb by remember { mutableFloatStateOf(groupAverageDb) }
    var isDragging by remember { mutableStateOf(false) }
    var dragStartRaw by remember { mutableStateOf<List<Int>>(emptyList()) }
    var dragStartAvgDb by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(groupAverageDb, isDragging) {
        if (!isDragging) {
            sliderDb = groupAverageDb
        }
    }

    val isNonZero = abs(sliderDb) >= 0.05f
    val dbText = when {
        sliderDb >= 0.05f -> String.format(Locale.US, "+%.1f dB", sliderDb)
        sliderDb <= -0.05f -> String.format(Locale.US, "%.1f dB", sliderDb)
        else -> "0.0 dB"
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SettingsSpace.extraSmall4),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface,
                )
                Text(
                    text = rangeHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = dbText,
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = if (isNonZero) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(SettingsShape.CornerExtraSmall2)
                    .clickable(enabled = isNonZero) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        val updated = bandGains.map { it.gain }.toMutableList()
                        indices.forEach { idx ->
                            if (idx in updated.indices) updated[idx] = 0
                        }
                        sliderDb = 0f
                        onBandGainsChanged(updated)
                    }
                    .padding(
                        horizontal = SettingsSpace.extraSmall3,
                        vertical = SettingsSpace.extraSmall1,
                    ),
            )
        }
        Spacer(modifier = Modifier.height(SettingsSpace.extraSmall1))
        Slider(
            value = sliderDb,
            colors = SliderDefaults.colors(inactiveTrackColor = colorScheme.surfaceTone),
            onValueChange = { rawValue ->
                if (!isDragging) {
                    isDragging = true
                    dragStartRaw = bandGains.map { it.gain }
                    dragStartAvgDb = groupAverageDb
                }
                val snappedDb = if (abs(rawValue) < TONE_ZERO_SNAP_DB) 0f else rawValue
                if (snappedDb == 0f && sliderDb != 0f) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                sliderDb = snappedDb
                if (dragStartRaw.size == bandGains.size) {
                    val deltaRaw = (snappedDb - dragStartAvgDb) * TONE_Q4_SCALE
                    val updated = dragStartRaw.toMutableList()
                    indices.forEach { idx ->
                        if (idx in updated.indices) {
                            updated[idx] = (dragStartRaw[idx] + deltaRaw)
                                .roundToInt()
                                .coerceIn(TONE_MIN_RAW, TONE_MAX_RAW)
                        }
                    }
                    onBandGainsChanged(updated)
                }
            },
            onValueChangeFinished = {
                isDragging = false
            },
            valueRange = TONE_MIN_DB..TONE_MAX_DB,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
