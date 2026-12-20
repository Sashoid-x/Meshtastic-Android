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
package org.meshtastic.feature.messaging.zxmedia

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import org.meshtastic.core.ui.sound.ZxVoiceRecorder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.play
import org.meshtastic.core.resources.stop
import org.meshtastic.core.resources.zx_voice_message
import org.meshtastic.core.ui.icon.MeshtasticIcons
import org.meshtastic.core.ui.icon.MusicNote
import org.meshtastic.core.ui.icon.PlayArrow
import org.meshtastic.core.ui.icon.Stop
import org.meshtastic.core.ui.sound.ZxVoiceAudioPlayer

private const val CARD_CORNER_RADIUS_DP = 12
private const val CARD_MIN_WIDTH_DP = 220
private const val CARD_MAX_WIDTH_DP = 280
private const val IMAGE_BASE_WIDTH_DP = 220
private const val IMAGE_MIN_WIDTH_DP = 140
private const val PIXEL_OVERLAP_PX = 0.5f

/** Renders a decoded ZX-SMS image immediately upon receipt inside the chat bubble. */
@Composable
fun ZxImageMessageCard(picture: ZxImageCodec.ZxPicture, modifier: Modifier = Modifier) {
    val aspect = picture.width.toFloat() / picture.height.toFloat().coerceAtLeast(1f)
    val width =
        if (aspect >= 1f) {
            IMAGE_BASE_WIDTH_DP.dp
        } else {
            (IMAGE_BASE_WIDTH_DP.dp * aspect).coerceAtLeast(IMAGE_MIN_WIDTH_DP.dp)
        }
    val height = width / aspect

    Box(
        modifier = modifier.size(width = width, height = height).clip(RoundedCornerShape(8.dp)).background(Color.Black),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cellW = size.width / picture.width
            val cellH = size.height / picture.height
            for (y in 0 until picture.height) {
                for (x in 0 until picture.width) {
                    val colorInt = picture.argb[y * picture.width + x]
                    drawRect(
                        color = Color(colorInt),
                        topLeft = Offset(x * cellW, y * cellH),
                        size = Size(cellW + PIXEL_OVERLAP_PX, cellH + PIXEL_OVERLAP_PX),
                    )
                }
            }
        }
    }
}

/**
 * Compact in-chat voice message card styled identically to `RtttlPlayerCard`. Displays immediately upon receipt; plays
 * **only** when the user taps the play button.
 */
@Suppress("LongMethod")
@Composable
fun ZxVoiceMessageCard(messageId: String, voice: ZxVoiceCodec.ZxVoiceMessage, modifier: Modifier = Modifier) {
    val playingId by ZxVoiceAudioPlayer.playingId.collectAsState()
    val progress by ZxVoiceAudioPlayer.progress.collectAsState()
    val isPlaying = playingId == messageId
    val shape = RoundedCornerShape(CARD_CORNER_RADIUS_DP.dp)

    Column(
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
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                    text = stringResource(Res.string.zx_voice_message),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${voice.formattedDuration} • ${voice.sampleRate / 1000} kHz",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            FilledIconButton(
                onClick = {
                    if (isPlaying) {
                        ZxVoiceAudioPlayer.stop()
                    } else {
                        ZxVoiceAudioPlayer.play(messageId, voice.pcm, voice.sampleRate)
                    }
                },
                modifier = Modifier.size(36.dp),
                shape = CircleShape,
                colors =
                IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(
                    imageVector = if (isPlaying) MeshtasticIcons.Stop else MeshtasticIcons.PlayArrow,
                    contentDescription = stringResource(if (isPlaying) Res.string.stop else Res.string.play),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (isPlaying) {
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
            )
        }
    }
}

/**
 * Simple modal recorder dialog for capturing and sending a ZX-SMS voice message.
 */
@Suppress("MagicNumber")
@Composable
fun ZxVoiceRecordDialog(onSendPcm: (ShortArray) -> Unit, onDismiss: () -> Unit) {
    val isRecording by ZxVoiceRecorder.isRecording.collectAsState()
    val elapsedMs by ZxVoiceRecorder.elapsedMs.collectAsState()

    DisposableEffect(Unit) {
        val started = ZxVoiceRecorder.start()
        if (!started) {
            onDismiss()
        }
        onDispose {
            if (ZxVoiceRecorder.isRecording.value) {
                ZxVoiceRecorder.cancel()
            }
        }
    }

    val seconds = (elapsedMs / 1000L).toInt()
    val tenths = ((elapsedMs % 1000L) / 100L).toInt()

    AlertDialog(
        onDismissRequest = {
            ZxVoiceRecorder.cancel()
            onDismiss()
        },
        title = { Text("ZX Voice") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (isRecording) "Recording… $seconds.${tenths}s / 15s" else "Preparing microphone…",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (elapsedMs / 15_000f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = isRecording,
                onClick = {
                    val pcm = ZxVoiceRecorder.stop()
                    if (pcm != null && pcm.isNotEmpty()) {
                        onSendPcm(pcm)
                    }
                    onDismiss()
                },
            ) {
                Text("Send")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    ZxVoiceRecorder.cancel()
                    onDismiss()
                },
            ) {
                Text("Cancel")
            }
        },
    )
}
