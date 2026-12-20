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
import co.touchlab.kermit.Logger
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

/**
 * Mirrors [RtttlAudioPlayer]'s proven Android playback pipeline (44.1 kHz, `MODE_STATIC`, `CONTENT_TYPE_MUSIC`,
 * synchronized lifecycle, `playbackHeadPosition` polling) with linear resampling from Codec2's 8 kHz (or fallback 4 kHz)
 * PCM so playback works reliably on every Android audio HAL.
 */
actual object ZxVoiceAudioPlayer {
    private const val TARGET_SAMPLE_RATE = 44100
    private const val POLL_INTERVAL_MS = 30L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playJob: Job? = null
    private var activeTrack: AudioTrack? = null

    private val _playingId = MutableStateFlow<String?>(null)
    actual val playingId: StateFlow<String?> = _playingId.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    actual val progress: StateFlow<Float> = _progress.asStateFlow()

    @Synchronized
    actual fun play(messageId: String, pcm: ShortArray, sampleRate: Int) {
        stop()
        if (pcm.isEmpty() || sampleRate <= 0) {
            Logger.w { "ZxVoiceAudioPlayer: empty PCM or invalid rate (len=${pcm.size}, rate=$sampleRate)" }
            return
        }

        val peak = pcm.maxOf { kotlin.math.abs(it.toInt()) }
        Logger.i { "ZxVoiceAudioPlayer: play id=$messageId len=${pcm.size} rate=$sampleRate peak=$peak" }

        _playingId.value = messageId
        _progress.value = 0f

        playJob =
            scope.launch {
                var audioTrack: AudioTrack? = null
                try {
                    val outPcm = resampleLinear(pcm, sampleRate, TARGET_SAMPLE_RATE)
                    val totalFrames = outPcm.size
                    if (totalFrames <= 0) return@launch

                    val audioAttributes =
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()

                    val audioFormat =
                        AudioFormat.Builder()
                            .setSampleRate(TARGET_SAMPLE_RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()

                    val track =
                        AudioTrack.Builder()
                            .setAudioAttributes(audioAttributes)
                            .setAudioFormat(audioFormat)
                            .setBufferSizeInBytes(totalFrames * 2)
                            .setTransferMode(AudioTrack.MODE_STATIC)
                            .build()

                    if (track.state == AudioTrack.STATE_UNINITIALIZED) {
                        Logger.e { "ZxVoiceAudioPlayer: AudioTrack failed to initialize (state=${track.state})" }
                        track.release()
                        return@launch
                    }

                    val written = track.write(outPcm, 0, totalFrames)
                    if (written <= 0 || track.state != AudioTrack.STATE_INITIALIZED) {
                        Logger.e {
                            "ZxVoiceAudioPlayer: track.write returned $written (state=${track.state})"
                        }
                        track.release()
                        return@launch
                    }

                    synchronized(this@ZxVoiceAudioPlayer) {
                        activeTrack = track
                    }
                    audioTrack = track
                    track.play()

                    while (isActive && track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        val head = track.playbackHeadPosition
                        _progress.value = (head.toFloat() / totalFrames).coerceIn(0f, 1f)
                        if (head >= totalFrames) {
                            break
                        }
                        delay(POLL_INTERVAL_MS)
                    }
                } catch (e: Exception) {
                    Logger.e(e) { "ZxVoiceAudioPlayer: error playing voice message" }
                } finally {
                    synchronized(this@ZxVoiceAudioPlayer) {
                        if (activeTrack == audioTrack) {
                            activeTrack = null
                        }
                    }
                    try {
                        audioTrack?.stop()
                        audioTrack?.release()
                    } catch (e: Exception) {
                        Logger.w(e) { "ZxVoiceAudioPlayer: error releasing AudioTrack" }
                    }
                    _progress.value = 0f
                    if (_playingId.value == messageId) {
                        _playingId.value = null
                    }
                }
            }
    }

    @Synchronized
    actual fun stop() {
        val job = playJob
        playJob = null
        job?.cancel()

        val track = activeTrack
        activeTrack = null
        try {
            track?.stop()
            track?.release()
        } catch (e: Exception) {
            Logger.w(e) { "ZxVoiceAudioPlayer: error stopping AudioTrack" }
        }

        _progress.value = 0f
        _playingId.value = null
    }

    /** Linearly resamples mono 16-bit PCM from [srcRate] to [dstRate]. */
    private fun resampleLinear(src: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        if (srcRate == dstRate || src.size < 2) return src
        val outLen = ((src.size.toLong() * dstRate) / srcRate).toInt().coerceAtLeast(1)
        val out = ShortArray(outLen)
        val maxSrcIdx = src.size - 1
        val step = srcRate.toDouble() / dstRate.toDouble()
        for (i in 0 until outLen) {
            val pos = i * step
            val idx0 = pos.toInt().coerceIn(0, maxSrcIdx)
            val idx1 = (idx0 + 1).coerceAtMost(maxSrcIdx)
            val frac = pos - idx0
            val s0 = src[idx0].toDouble()
            val s1 = src[idx1].toDouble()
            out[i] = (s0 + (s1 - s0) * frac).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }
}
