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
@file:Suppress("TooGenericExceptionCaught")

package org.meshtastic.core.ui.sound

import ru.pokrova.zxsms.Codec2

actual object MeshVoiceNativeCodec2 {
    actual val isAvailable: Boolean
        get() = Codec2.OK

    actual fun encode(codec2Mode: Int, pcm8kHz: ShortArray): ByteArray? {
        if (!Codec2.OK || pcm8kHz.isEmpty()) return null
        return try {
            Codec2.encode(codec2Mode, pcm8kHz)
        } catch (_: Throwable) {
            null
        }
    }

    actual fun decode(codec2Mode: Int, frames: ByteArray): ShortArray? {
        if (!Codec2.OK || frames.isEmpty()) return null
        return try {
            Codec2.decode(codec2Mode, frames)
        } catch (_: Throwable) {
            null
        }
    }
}
