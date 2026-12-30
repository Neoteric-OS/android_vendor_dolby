/*
 * Copyright (C) 2024 Paranoid Android
 *           (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby.geq.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.aospa.dolby.R
import co.aospa.dolby.geq.data.Preset
import com.android.settingslib.spa.framework.theme.SettingsShape
import com.android.settingslib.spa.framework.theme.SettingsSpace

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PresetSelector(
    viewModel: EqualizerViewModel,
    onNewPreset: () -> Unit,
    onDeletePreset: (Preset) -> Unit,
) {
    val presets by viewModel.presets.collectAsState()
    val currentPreset by viewModel.preset.collectAsState()
    val view = LocalView.current
    val colorScheme = MaterialTheme.colorScheme
    val chipScroll = rememberScrollState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val fade = 20.dp.toPx()
                if (chipScroll.canScrollBackward) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.Black),
                            startX = 0f,
                            endX = fade,
                        ),
                        size = Size(fade, size.height),
                        blendMode = BlendMode.DstIn,
                    )
                }
                if (chipScroll.canScrollForward) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Black, Color.Transparent),
                            startX = size.width - fade,
                            endX = size.width,
                        ),
                        topLeft = Offset(size.width - fade, 0f),
                        size = Size(fade, size.height),
                        blendMode = BlendMode.DstIn,
                    )
                }
            }
            .horizontalScroll(chipScroll),
        horizontalArrangement = Arrangement.spacedBy(SettingsSpace.extraSmall4),
    ) {
        // "+ New" pill button (allEQ style)
        Box(
            modifier = Modifier
                .clip(SettingsShape.CornerFull)
                .background(colorScheme.surfaceBright)
                .clickable {
                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    onNewPreset()
                }
                .padding(horizontal = SettingsSpace.extraSmall7, vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.dolby_geq_new_preset),
                    tint = colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(SettingsSpace.extraSmall2))
                Text(
                    text = stringResource(R.string.dolby_geq_new_pill),
                    style = MaterialTheme.typography.labelLarge,
                    color = colorScheme.onSurface,
                )
            }
        }

        presets.forEach { preset ->
            val isSelected = currentPreset.name == preset.name &&
                currentPreset.isUserDefined == preset.isUserDefined
            val showModifiedDot = isSelected && currentPreset.isMutated

            Box(
                modifier = Modifier
                    .clip(SettingsShape.CornerFull)
                    .background(
                        if (isSelected) colorScheme.primary else colorScheme.surfaceBright
                    )
                    .combinedClickable(
                        onClick = {
                            if (!isSelected) {
                                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                viewModel.setPreset(preset)
                            }
                        },
                        onLongClick = if (preset.isUserDefined) {
                            {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                onDeletePreset(preset)
                            }
                        } else null,
                    )
                    .padding(horizontal = SettingsSpace.small1, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = preset.name,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        color = if (isSelected) colorScheme.onPrimary
                        else colorScheme.onSurfaceVariant,
                    )
                    if (showModifiedDot) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(colorScheme.tertiary, SettingsShape.CornerFull),
                        )
                    }
                }
            }
        }
    }
}
