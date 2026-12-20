/*
 * Copyright (c) 2026 Meshtastic LLC
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.meshtastic.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.jetbrains.compose.resources.stringResource
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.audio
import org.meshtastic.core.resources.close
import org.meshtastic.core.resources.media_open_in_browser
import org.meshtastic.core.resources.media_video
import org.meshtastic.core.ui.icon.MeshtasticIcons
import org.meshtastic.core.ui.icon.MusicNote
import org.meshtastic.core.ui.icon.PlayArrow

private const val CARD_CORNER_RADIUS_DP = 12
private const val CARD_MIN_WIDTH_DP = 220
private const val CARD_MAX_WIDTH_DP = 280

@Composable
actual fun PlatformAudioPlayer(url: String, title: String?, originalUrl: String, modifier: Modifier) {
    val uriHandler = LocalUriHandler.current
    val shape = RoundedCornerShape(CARD_CORNER_RADIUS_DP.dp)
    val displayTitle = title?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.audio)

    Row(
        modifier =
        modifier
            .widthIn(min = CARD_MIN_WIDTH_DP.dp, max = CARD_MAX_WIDTH_DP.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = shape,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = MeshtasticIcons.MusicNote,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = originalUrl.removePrefix("https://").removePrefix("http://"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FilledIconButton(
            onClick = { runCatching { uriHandler.openUri(originalUrl) } },
            modifier = Modifier.size(36.dp),
            shape = CircleShape,
            colors =
            IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Icon(
                imageVector = MeshtasticIcons.PlayArrow,
                contentDescription = stringResource(Res.string.media_open_in_browser),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
actual fun PlatformVideoPlayerDialog(url: String, title: String?, originalUrl: String, onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.media_video)) },
        text = { Text(originalUrl, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        confirmButton = {
            TextButton(
                onClick = {
                    runCatching { uriHandler.openUri(originalUrl) }
                    onDismiss()
                },
            ) {
                Text(stringResource(Res.string.media_open_in_browser))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.close))
            }
        },
    )
}

@Composable
actual fun PlatformVideoThumbnail(url: String, previewUrl: String?, modifier: Modifier) {
    if (!previewUrl.isNullOrBlank()) {
        AsyncImage(
            model = previewUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(modifier = modifier.background(Color.Black.copy(alpha = 0.85f)))
    }
}
