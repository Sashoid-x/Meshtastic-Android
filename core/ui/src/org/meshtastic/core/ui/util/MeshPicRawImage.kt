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
package org.meshtastic.core.ui.util

import androidx.compose.runtime.Composable
import org.meshtastic.core.common.util.CommonUri

/** Decoded ARGB pixel buffer that feeds the MeshPic image editor (max side 256 px). */
data class MeshPicRawImage(val width: Int, val height: Int, val argb: IntArray) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MeshPicRawImage) return false
        return width == other.width && height == other.height && argb.contentEquals(other.argb)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + argb.contentHashCode()
        return result
    }
}

/**
 * Returns a suspending decoder that reads [CommonUri] into a downscaled [MeshPicRawImage] (max side 256px) for MeshPic.
 */
@Composable expect fun rememberMeshPicImageDecoder(): suspend (CommonUri) -> MeshPicRawImage?
