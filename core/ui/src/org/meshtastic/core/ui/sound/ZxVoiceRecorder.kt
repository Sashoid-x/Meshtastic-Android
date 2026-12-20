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
package org.meshtastic.core.ui.sound

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow

/**
 * Records 8 kHz mono 16-bit PCM voice clips for MeshVoice voice messaging.
 */
expect object ZxVoiceRecorder {
    val isRecording: StateFlow<Boolean>
    val elapsedMs: StateFlow<Long>

    /** Starts microphone capture. Returns `false` if unavailable or permission denied. */
    fun start(): Boolean

    /** Stops recording and returns captured 8 kHz mono PCM samples, or `null` if empty. */
    fun stop(): ShortArray?

    /** Cancels recording and discards captured samples. */
    fun cancel()
}

/**
 * Returns a launcher that checks/requests `RECORD_AUDIO` permission (Android) and invokes [onResult].
 */
@Composable
expect fun rememberRecordAudioPermissionLauncher(onResult: (Boolean) -> Unit): () -> Unit
