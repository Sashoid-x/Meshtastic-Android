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
 * Native Codec2 JNI bridge matching libzxc2.so (LGPL 2.1, from ZX-SMS).
 * Package and method names MUST stay `ru.pokrova.zxsms.Codec2.{encode,decode}` to bind JNI symbols.
 */
@file:Suppress("PackageNaming", "TooGenericExceptionCaught")

package ru.pokrova.zxsms

object Codec2 {
    const val MODE_700C: Int = 8
    const val MODE_1300: Int = 4

    val OK: Boolean =
        try {
            System.loadLibrary("zxc2")
            true
        } catch (_: Throwable) {
            false
        }

    /** Encodes 8 kHz 16-bit mono PCM into concatenated Codec2 frames. */
    @JvmStatic external fun encode(mode: Int, pcm: ShortArray): ByteArray

    /** Decodes concatenated Codec2 frames into 8 kHz 16-bit mono PCM. */
    @JvmStatic external fun decode(mode: Int, frames: ByteArray): ShortArray
}
