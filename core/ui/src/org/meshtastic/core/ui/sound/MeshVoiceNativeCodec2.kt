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

/**
 * Multiplatform wrapper over native Codec2 (`libzxc2.so`, LGPL 2.1) for MeshVoice voice messages.
 *
 * Modes: `8` = Codec2 700C (28 bits / 40 ms), `4` = Codec2 1300 (52 bits / 40 ms).
 */
expect object MeshVoiceNativeCodec2 {
    val isAvailable: Boolean

    fun encode(codec2Mode: Int, pcm8kHz: ShortArray): ByteArray?

    fun decode(codec2Mode: Int, frames: ByteArray): ShortArray?
}
