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
package org.meshtastic.core.network.service

import kotlin.test.Test
import kotlin.test.assertEquals

class PhotoHostingSupportTest {
    @Test
    fun `the magic bytes beat a misleading filename`() {
        val webp = "RIFF\u0000\u0000\u0000\u0000WEBPVP8 ".encodeToByteArray()
        assertEquals("image/webp", detectImageContentType(webp, "photo.jpg"))
        assertEquals(
            "image/png",
            detectImageContentType(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A), "file"),
        )
        assertEquals("image/gif", detectImageContentType("GIF89a".encodeToByteArray(), "x"))
        assertEquals(
            "image/jpeg",
            detectImageContentType(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()), "x.bin"),
        )
    }

    @Test
    fun `unknown bytes fall back to the filename`() {
        assertEquals("image/png", detectImageContentType(byteArrayOf(1, 2, 3), "photo.PNG"))
        assertEquals("image/jpeg", detectImageContentType(byteArrayOf(1, 2, 3), "photo.heic"))
    }
}
