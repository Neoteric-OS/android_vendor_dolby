/*
 * Copyright (C) 2023-24 Paranoid Android
 *           (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby.ui

import android.graphics.Color
import android.graphics.Typeface
import android.text.TextUtils
import android.view.View
import android.widget.TextView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.ColorUtils
import co.aospa.dolby.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private data class ProfileItem(
    val id: Int,
    val label: String,
    val icon: ImageVector,
)

@Composable
internal fun ProfileGrid(
    selectedProfile: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
) {
    val profileEntries = stringArrayResource(R.array.dolby_profile_entries)
    val profileValues = stringArrayResource(R.array.dolby_profile_values)
    val profiles = remember(profileEntries, profileValues) {
        profileValues.indices.map { i ->
            val id = profileValues[i].toInt()
            ProfileItem(
                id = id,
                label = profileEntries[i],
                icon = profileIconFor(id),
            )
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceBright,
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            profiles.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowItems.forEach { item ->
                        ProfileTile(
                            item = item,
                            selected = selectedProfile == item.id && enabled,
                            enabled = enabled,
                            onClick = { onSelect(item.id) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rowItems.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileTile(
    item: ProfileItem,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val tileBg by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else colors.surfaceContainer,
        label = "profileTileBg",
    )
    val labelColor = profileLabelColor(tileBg.toArgb())
    val badgeBg by animateColorAsState(
        targetValue = if (selected) colors.secondary else colors.secondaryContainer,
        label = "profileBadgeBg",
    )
    val badgeIconTint by animateColorAsState(
        targetValue = if (selected) colors.onSecondary else colors.onSecondaryContainer,
        label = "profileBadgeIcon",
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) 24.dp else 18.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "profileCorner",
    )
    val cookieAmplitude by animateFloatAsState(
        targetValue = if (selected) 0.085f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "profileCookie",
    )
    val badgeShape = remember(cookieAmplitude) {
        scallopedCookieShape(lobes = 9, amplitude = cookieAmplitude)
    }
    val tileShape = RoundedCornerShape(cornerRadius)

    Surface(
        color = tileBg,
        shape = tileShape,
        modifier = modifier
            .height(112.dp)
            .clip(tileShape)
            .semantics { contentDescription = item.label }
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .alpha(if (enabled) 1f else 0.38f)
                    .clip(badgeShape)
                    .background(badgeBg),
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = badgeIconTint,
                    modifier = Modifier.size(22.dp),
                )
            }

            // Use the same text appearance and typeface states as SegmentedButtonPreference.
            AndroidView(
                factory = { context ->
                    TextView(context).apply {
                        setTextAppearance(R.style.TextAppearance_SettingsLib_TitleSmall)
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }
                },
                update = { label ->
                    label.text = item.label
                    label.setTextColor(labelColor)
                    label.typeface = Typeface.create(
                        label.typeface,
                        if (selected) Typeface.BOLD else Typeface.NORMAL,
                    )
                },
            )
        }
    }
}

private fun profileLabelColor(background: Int): Int {
    // Like the status bar, use whichever foreground contrasts more with the current background.
    val darkContrast = ColorUtils.calculateContrast(Color.BLACK, background)
    val lightContrast = ColorUtils.calculateContrast(Color.WHITE, background)
    return if (darkContrast > lightContrast) Color.BLACK else Color.WHITE
}

private fun scallopedCookieShape(lobes: Int, amplitude: Float): Shape =
    GenericShape { size, _ ->
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseRadius = (min(size.width, size.height) / 2f) / (1f + amplitude)
        val segments = 144
        for (i in 0..segments) {
            val angle = (2.0 * PI * i / segments) - PI / 2.0
            val r = baseRadius * (1f + amplitude * cos(lobes * angle).toFloat())
            val x = cx + r * cos(angle).toFloat()
            val y = cy + r * sin(angle).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

private fun profileIconFor(id: Int): ImageVector = when (id) {
    0 -> Icons.Rounded.AutoAwesome
    1 -> Icons.Rounded.Movie
    2 -> Icons.Rounded.MusicNote
    3 -> Icons.Rounded.Tune
    else -> Icons.Rounded.GraphicEq
}
