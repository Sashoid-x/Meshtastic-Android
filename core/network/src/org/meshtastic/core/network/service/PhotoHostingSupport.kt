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
@file:Suppress("MagicNumber")

package org.meshtastic.core.network.service

internal const val HTTP_FORBIDDEN = 403
internal const val HTTP_UNSUPPORTED_MEDIA_TYPE = 415
internal const val HTTP_TOO_MANY_REQUESTS = 429

/** The hosting service temporarily refuses uploads (HTTP 429, or an IP block after too many uploads). */
class PhotoHostingRateLimitException(message: String) : Exception(message)

/** The hosting service rejected the media because it cannot preview or accept this format (HTTP 415). */
class PhotoHostingUnsupportedFormatException(message: String) : Exception(message)

/**
 * Names the image format by its magic bytes, falling back to the file extension only when the signature is unknown.
 * Picker display names are not reliable enough on their own: a WebP saved as `photo.jpg` or a thumbnail without an
 * extension would otherwise be uploaded with the wrong `Content-Type`, which the hosting services answer with 415.
 */
internal fun detectImageContentType(bytes: ByteArray, filename: String): String {
    val signature = detectImageContentTypeByMagic(bytes)
    if (signature != null) return signature
    return when (filename.substringAfterLast('.', "").lowercase()) {
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        else -> "image/jpeg"
    }
}

private fun detectImageContentTypeByMagic(bytes: ByteArray): String? = when {
    bytes.size >= 8 &&
        bytes[0] == 0x89.toByte() &&
        bytes[1] == 0x50.toByte() &&
        bytes[2] == 0x4E.toByte() &&
        bytes[3] == 0x47.toByte() &&
        bytes[4] == 0x0D.toByte() &&
        bytes[5] == 0x0A.toByte() &&
        bytes[6] == 0x1A.toByte() &&
        bytes[7] == 0x0A.toByte() -> "image/png"

    bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte() ->
        "image/jpeg"

    bytes.size >= 6 && (matchesAscii(bytes, 0, "GIF87a") || matchesAscii(bytes, 0, "GIF89a")) -> "image/gif"

    bytes.size >= 12 && matchesAscii(bytes, 0, "RIFF") && matchesAscii(bytes, 8, "WEBP") -> "image/webp"

    else -> null
}

private fun matchesAscii(bytes: ByteArray, offset: Int, text: String): Boolean {
    if (offset + text.length > bytes.size) return false
    return text.indices.all { bytes[offset + it] == text[it].code.toByte() }
}
