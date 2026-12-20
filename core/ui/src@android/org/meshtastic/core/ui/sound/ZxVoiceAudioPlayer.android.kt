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

package org.meshtastic.core.ui.sound

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

actual object ZxVoiceAudioPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playJob: Job? = null
    private var activeTrack: AudioTrack? = null

    private val _playingId = MutableStateFlow<String?>(null)
    actual val playingId: StateFlow<String?> = _playingId.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    actual val progress: StateFlow<Float> = _progress.asStateFlow()

    actual fun play(messageId: String, pcm: ShortArray, sampleRate: Int) {
        stop()
        if (pcm.isEmpty() || sampleRate <= 0) return
        _playingId.value = messageId
        _progress.value = 0f

        playJob =
            scope.launch {
                val minBufBytes =
                    AudioTrack.getMinBufferSize(
                        sampleRate,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                    )
                val track =
                    runCatching {
                        AudioTrack.Builder()
                            .setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_MEDIA)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                    .build(),
                            )
                            .setAudioFormat(
                                AudioFormat.Builder()
                                    .setSampleRate(sampleRate)
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                    .build(),
                            )
                            .setBufferSizeInBytes(maxOf(minBufBytes, pcm.size * 2))
                            .setTransferMode(AudioTrack.MODE_STREAM)
                            .build()
                    }
                        .getOrNull()

                if (track == null) {
                    _playingId.value = null
                    _progress.value = 0f
                    return@launch
                }

                activeTrack = track
                try {
                    track.play()
                    val chunkSize = (sampleRate / 10).coerceAtLeast(160) // ~100 ms progress updates
                    var offset = 0
                    while (offset < pcm.size && _playingId.value == messageId) {
                        val count = minOf(chunkSize, pcm.size - offset)
                        track.write(pcm, offset, count)
                        offset += count
                        _progress.value = (offset.toFloat() / pcm.size).coerceIn(0f, 1f)
                    }
                } finally {
                    runCatching {
                        track.stop()
                        track.release()
                    }
                    if (activeTrack === track) {
                        activeTrack = null
                    }
                    if (_playingId.value == messageId) {
                        _playingId.value = null
                        _progress.value = 0f
                    }
                }
            }
    }

    actual fun stop() {
        val currentId = _playingId.value
        _playingId.value = null
        _progress.value = 0f
        playJob?.cancel()
        playJob = null
        if (currentId != null) {
            runCatching {
                activeTrack?.stop()
                activeTrack?.release()
            }
            activeTrack = null
        }
    }
}
