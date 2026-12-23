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
@file:Suppress("MagicNumber", "TooGenericExceptionCaught", "LongMethod", "ReturnCount")

package org.meshtastic.core.ui.sound

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

actual object MeshVoiceRecorder {
    private const val SAMPLE_RATE = 8000
    private const val MAX_DURATION_MS = 15_000L
    private const val MAX_SAMPLES = SAMPLE_RATE * 15

    private val _isRecording = MutableStateFlow(false)
    actual val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _elapsedMs = MutableStateFlow(0L)
    actual val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    private val recordingFlag = AtomicBoolean(false)
    private var recorder: AudioRecord? = null
    private var workerThread: Thread? = null
    private val samplesLock = Any()
    private var buffer = ShortArray(MAX_SAMPLES)
    private var sampleCount = 0

    @SuppressLint("MissingPermission")
    actual fun start(): Boolean {
        if (!recordingFlag.compareAndSet(false, true)) return false
        val minBuf =
            AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
        if (minBuf <= 0) {
            recordingFlag.set(false)
            return false
        }
        val audioRecord =
            try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuf * 2, SAMPLE_RATE),
                )
            } catch (_: Throwable) {
                recordingFlag.set(false)
                return false
            }
        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { audioRecord.release() }
            recordingFlag.set(false)
            return false
        }

        synchronized(samplesLock) {
            sampleCount = 0
        }
        recorder = audioRecord
        _elapsedMs.value = 0L
        _isRecording.value = true

        val startTime = SystemClock.elapsedRealtime()
        workerThread =
            Thread(
                {
                    val chunk = ShortArray(minBuf.coerceAtLeast(320))
                    try {
                        audioRecord.startRecording()
                        while (recordingFlag.get()) {
                            val elapsed = SystemClock.elapsedRealtime() - startTime
                            _elapsedMs.value = elapsed
                            if (elapsed >= MAX_DURATION_MS) {
                                recordingFlag.set(false)
                                break
                            }
                            val read = audioRecord.read(chunk, 0, chunk.size)
                            if (read > 0) {
                                synchronized(samplesLock) {
                                    val space = MAX_SAMPLES - sampleCount
                                    val toCopy = read.coerceAtMost(space)
                                    if (toCopy > 0) {
                                        chunk.copyInto(
                                            buffer,
                                            destinationOffset = sampleCount,
                                            startIndex = 0,
                                            endIndex = toCopy,
                                        )
                                        sampleCount += toCopy
                                    }
                                    if (sampleCount >= MAX_SAMPLES) {
                                        recordingFlag.set(false)
                                    }
                                }
                            }
                        }
                    } catch (_: Throwable) {
                        // Stop cleanly on any AudioRecord failure.
                    } finally {
                        runCatching { audioRecord.stop() }
                        runCatching { audioRecord.release() }
                        _isRecording.value = false
                    }
                },
                "MeshVoiceRecorder",
            )
                .apply { start() }
        return true
    }

    actual fun stop(): ShortArray? {
        recordingFlag.set(false)
        workerThread?.let { thread ->
            if (thread !== Thread.currentThread()) {
                runCatching { thread.join(1000L) }
            }
        }
        workerThread = null
        recorder = null
        _isRecording.value = false
        return synchronized(samplesLock) {
            if (sampleCount == 0) {
                null
            } else {
                buffer.copyOf(sampleCount)
            }
        }
    }

    actual fun cancel() {
        stop()
        synchronized(samplesLock) {
            sampleCount = 0
        }
        _elapsedMs.value = 0L
    }
}

@Composable
actual fun rememberRecordAudioPermissionLauncher(onResult: (Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            onResult(granted)
        }
    return remember(context, launcher, onResult) {
        {
            val granted =
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
            if (granted) {
                onResult(true)
            } else {
                launcher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }
}
