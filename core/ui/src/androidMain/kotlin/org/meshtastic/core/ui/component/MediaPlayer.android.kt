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
@file:Suppress("MagicNumber", "TooGenericExceptionCaught")

package org.meshtastic.core.ui.component

import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.audio
import org.meshtastic.core.resources.close
import org.meshtastic.core.resources.media_open_in_browser
import org.meshtastic.core.resources.media_playback_error
import org.meshtastic.core.resources.media_video
import org.meshtastic.core.resources.play
import org.meshtastic.core.resources.stop
import org.meshtastic.core.ui.icon.Close
import org.meshtastic.core.ui.icon.Download
import org.meshtastic.core.ui.icon.MeshtasticIcons
import org.meshtastic.core.ui.icon.MusicNote
import org.meshtastic.core.ui.icon.PlayArrow
import org.meshtastic.core.ui.icon.Stop

private const val CARD_CORNER_RADIUS_DP = 12
private const val CARD_MIN_WIDTH_DP = 220
private const val CARD_MAX_WIDTH_DP = 280
private const val PROGRESS_POLL_INTERVAL_MS = 200L

@Suppress("LongMethod")
@Composable
actual fun PlatformAudioPlayer(url: String, title: String?, originalUrl: String, modifier: Modifier) {
    val uriHandler = LocalUriHandler.current
    var isPrepared by remember(url) { mutableStateOf(false) }
    var isPreparing by remember(url) { mutableStateOf(false) }
    var isPlaying by remember(url) { mutableStateOf(false) }
    var hasError by remember(url) { mutableStateOf(false) }
    var positionMs by remember(url) { mutableIntStateOf(0) }
    var durationMs by remember(url) { mutableIntStateOf(0) }
    var player by remember(url) { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(url) {
        onDispose {
            runCatching {
                player?.stop()
                player?.release()
            }
            player = null
        }
    }

    LaunchedEffect(isPlaying, player) {
        while (isPlaying && player != null) {
            runCatching {
                val mp = player ?: return@LaunchedEffect
                positionMs = mp.currentPosition.coerceAtLeast(0)
                if (durationMs <= 0) {
                    durationMs = mp.duration.coerceAtLeast(0)
                }
            }
            delay(PROGRESS_POLL_INTERVAL_MS)
        }
    }

    fun startOrTogglePlayback() {
        val current = player
        if (current != null && isPrepared) {
            if (isPlaying) {
                runCatching { current.pause() }
                isPlaying = false
            } else {
                runCatching { current.start() }
                isPlaying = true
            }
            return
        }
        if (isPreparing) return

        hasError = false
        isPreparing = true
        runCatching {
            current?.release()
            val mp =
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build(),
                    )
                    setDataSource(url)
                    setOnPreparedListener { preparedPlayer ->
                        isPreparing = false
                        isPrepared = true
                        durationMs = preparedPlayer.duration.coerceAtLeast(0)
                        preparedPlayer.start()
                        isPlaying = true
                    }
                    setOnCompletionListener {
                        isPlaying = false
                        positionMs = 0
                        runCatching { it.seekTo(0) }
                    }
                    setOnErrorListener { _, _, _ ->
                        isPreparing = false
                        isPlaying = false
                        isPrepared = false
                        hasError = true
                        true
                    }
                    prepareAsync()
                }
            player = mp
        }
            .onFailure {
                isPreparing = false
                hasError = true
            }
    }

    val shape = RoundedCornerShape(CARD_CORNER_RADIUS_DP.dp)
    val displayTitle = title?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.audio)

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
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = MeshtasticIcons.MusicNote,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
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
                val timeLabel =
                    when {
                        hasError -> stringResource(Res.string.media_playback_error)
                        durationMs > 0 -> "${formatMillis(positionMs)} / ${formatMillis(durationMs)}"
                        else -> originalUrl.removePrefix("https://").removePrefix("http://")
                    }
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                    if (hasError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = { runCatching { uriHandler.openUri(originalUrl) } },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = MeshtasticIcons.Download,
                    contentDescription = stringResource(Res.string.media_open_in_browser),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FilledIconButton(
                onClick = ::startOrTogglePlayback,
                modifier = Modifier.size(36.dp),
                shape = CircleShape,
                colors =
                IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                if (isPreparing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) MeshtasticIcons.Stop else MeshtasticIcons.PlayArrow,
                        contentDescription = stringResource(if (isPlaying) Res.string.stop else Res.string.play),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        if (isPrepared && durationMs > 0) {
            Slider(
                value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                onValueChange = { newValue ->
                    val target = newValue.toInt()
                    positionMs = target
                    runCatching { player?.seekTo(target) }
                },
                valueRange = 0f..durationMs.toFloat(),
                modifier = Modifier.fillMaxWidth().height(28.dp),
            )
        }
    }
}

@Suppress("LongMethod")
@Composable
actual fun PlatformVideoPlayerDialog(url: String, title: String?, originalUrl: String, onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    var isLoading by remember(url) { mutableStateOf(true) }
    var hasError by remember(url) { mutableStateOf(false) }
    var videoViewRef by remember(url) { mutableStateOf<VideoView?>(null) }

    DisposableEffect(url) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
            videoViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.95f))) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = title?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.media_video),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { runCatching { uriHandler.openUri(originalUrl) } }) {
                        Icon(
                            imageVector = MeshtasticIcons.Download,
                            contentDescription = stringResource(Res.string.media_open_in_browser),
                            tint = Color.White,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = MeshtasticIcons.Close,
                            contentDescription = stringResource(Res.string.close),
                            tint = Color.White,
                        )
                    }
                }

                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (hasError) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.media_playback_error),
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White,
                            )
                            TextButton(onClick = { runCatching { uriHandler.openUri(originalUrl) } }) {
                                Text(stringResource(Res.string.media_open_in_browser))
                            }
                        }
                    } else {
                        AndroidView(
                            factory = { context ->
                                VideoView(context).apply {
                                    val controller = MediaController(context)
                                    controller.setAnchorView(this)
                                    setMediaController(controller)
                                    setVideoURI(url.toUri())
                                    setOnPreparedListener { mp ->
                                        isLoading = false
                                        mp.isLooping = false
                                        start()
                                    }
                                    setOnErrorListener { _, _, _ ->
                                        isLoading = false
                                        hasError = true
                                        true
                                    }
                                    videoViewRef = this
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    if (isLoading && !hasError) {
                        CircularProgressIndicator(color = Color.White)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

private fun formatMillis(ms: Int): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "$minutes:${seconds.toString().padStart(2, '0')}"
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
        return
    }

    var frameBitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) {
        frameBitmap =
            withContext(Dispatchers.IO) {
                runCatching {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(url, emptyMap())
                        retriever.getFrameAtTime(0)
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
                    .getOrNull()
            }
    }

    val bitmap = frameBitmap
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(modifier = modifier.background(Color.Black.copy(alpha = 0.85f)))
    }
}
