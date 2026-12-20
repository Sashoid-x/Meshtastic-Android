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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

actual object ZxVoiceAudioPlayer {
    private const val MIN_PLAYBACK_RATE = 8000
    private const val POLL_INTERVAL_MS = 50L
    private const val EXTRA_TIMEOUT_MS = 500L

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
                val (outPcm, outRate) = prepareForPlayback(pcm, sampleRate)
                val durationMs = ((outPcm.size.toLong() * 1000L) / outRate).coerceAtLeast(100L)
                val bufferBytes = (outPcm.size * 2).coerceAtLeast(2)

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
                                    .setSampleRate(outRate)
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                    .build(),
                            )
                            .setBufferSizeInBytes(bufferBytes)
                            .setTransferMode(AudioTrack.MODE_STATIC)
                            .build()
                    }
                        .getOrNull()

                if (track == null || track.state != AudioTrack.STATE_INITIALIZED) {
                    runCatching { track?.release() }
                    _playingId.value = null
                    _progress.value = 0f
                    return@launch
                }

                activeTrack = track
                try {
                    track.write(outPcm, 0, outPcm.size)
                    track.play()

                    var waitedMs = 0L
                    val maxWaitMs = durationMs + EXTRA_TIMEOUT_MS
                    while (isActive && _playingId.value == messageId && waitedMs < maxWaitMs) {
                        val playedFrames = track.playbackHeadPosition.coerceIn(0, outPcm.size)
                        _progress.value = (playedFrames.toFloat() / outPcm.size).coerceIn(0f, 1f)
                        if (playedFrames >= outPcm.size) {
                            break
                        }
                        delay(POLL_INTERVAL_MS)
                        waitedMs += POLL_INTERVAL_MS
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

    /**
     * Upsamples streams below [MIN_PLAYBACK_RATE] (e.g. 4 kHz ZX-SMS voice mode) by integer factor with linear
     * interpolation because many Android audio HALs reject or silence sample rates below 8 kHz.
     */
    private fun prepareForPlayback(pcm: ShortArray, sampleRate: Int): Pair<ShortArray, Int> {
        if (sampleRate >= MIN_PLAYBACK_RATE) return pcm to sampleRate
        val factor = ((MIN_PLAYBACK_RATE + sampleRate - 1) / sampleRate).coerceAtLeast(2)
        val out = ShortArray(pcm.size * factor)
        for (i in pcm.indices) {
            val s0 = pcm[i].toInt()
            val s1 = pcm.getOrElse(i + 1) { pcm[i] }.toInt()
            for (k in 0 until factor) {
                val interp = s0 + ((s1 - s0) * k) / factor
                out[i * factor + k] = interp.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }
        return out to (sampleRate * factor)
    }
}
