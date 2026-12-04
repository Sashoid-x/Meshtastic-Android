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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.media_open_in_browser
import org.meshtastic.core.resources.media_video
import org.meshtastic.core.resources.play
import org.meshtastic.core.ui.icon.Download
import org.meshtastic.core.ui.icon.MeshtasticIcons
import org.meshtastic.core.ui.icon.PlayArrow

private const val VIDEO_CARD_CORNER_DP = 12
private const val VIDEO_CARD_MIN_WIDTH_DP = 220
private const val VIDEO_CARD_MAX_WIDTH_DP = 280
private const val VIDEO_PLAY_BUTTON_DP = 36
private const val VIDEO_PLAY_ICON_DP = 20
private const val VIDEO_ACTION_BUTTON_DP = 32
private const val VIDEO_ACTION_ICON_DP = 18

/** Compact in-chat audio player for remote audio URLs (MP3, M4A, WAV, OGG, etc.). */
@Composable
expect fun PlatformAudioPlayer(url: String, title: String?, originalUrl: String, modifier: Modifier = Modifier)

/** Full-screen or large dialog video player for remote video URLs (MP4, WebM, etc.). */
@Composable
expect fun PlatformVideoPlayerDialog(url: String, title: String?, originalUrl: String, onDismiss: () -> Unit)

/** Compact in-chat card for remote video URLs that opens [PlatformVideoPlayerDialog] on tap. */
@Composable
fun PlatformVideoPlayerCard(url: String, title: String?, originalUrl: String, modifier: Modifier = Modifier) {
    var showPlayer by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val shape = RoundedCornerShape(VIDEO_CARD_CORNER_DP.dp)
    val displayTitle = title?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.media_video)

    if (showPlayer) {
        PlatformVideoPlayerDialog(
            url = url,
            title = title,
            originalUrl = originalUrl,
            onDismiss = { showPlayer = false },
        )
    }

    Row(
        modifier =
        modifier
            .widthIn(min = VIDEO_CARD_MIN_WIDTH_DP.dp, max = VIDEO_CARD_MAX_WIDTH_DP.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable { showPlayer = true }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilledIconButton(
            onClick = { showPlayer = true },
            modifier = Modifier.size(VIDEO_PLAY_BUTTON_DP.dp),
            shape = CircleShape,
            colors =
            IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Icon(
                imageVector = MeshtasticIcons.PlayArrow,
                contentDescription = stringResource(Res.string.play),
                modifier = Modifier.size(VIDEO_PLAY_ICON_DP.dp),
            )
        }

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

        IconButton(
            onClick = { runCatching { uriHandler.openUri(originalUrl) } },
            modifier = Modifier.size(VIDEO_ACTION_BUTTON_DP.dp),
        ) {
            Icon(
                imageVector = MeshtasticIcons.Download,
                contentDescription = stringResource(Res.string.media_open_in_browser),
                modifier = Modifier.size(VIDEO_ACTION_ICON_DP.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
