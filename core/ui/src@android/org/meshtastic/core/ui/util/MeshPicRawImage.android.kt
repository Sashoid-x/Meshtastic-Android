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

package org.meshtastic.core.ui.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.meshtastic.core.common.util.CommonUri

@Composable
actual fun rememberMeshPicImageDecoder(): suspend (CommonUri) -> MeshPicRawImage? {
    val context = LocalContext.current
    return remember(context) {
        { commonUri ->
            withContext(Dispatchers.IO) {
                runCatching {
                    val androidUri = Uri.parse(commonUri.toString())
                    val resolver = context.contentResolver
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(androidUri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

                    var sampleSize = 1
                    val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
                    while (maxDim / sampleSize > 256) {
                        sampleSize *= 2
                    }

                    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    val decoded =
                        resolver.openInputStream(androidUri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                            ?: return@runCatching null

                    val scale = 256f / maxOf(decoded.width, decoded.height).coerceAtLeast(1)
                    val targetW = (decoded.width * scale).toInt().coerceIn(8, 256)
                    val targetH = (decoded.height * scale).toInt().coerceIn(8, 256)
                    val scaled =
                        if (decoded.width != targetW || decoded.height != targetH) {
                            Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                                if (it !== decoded) decoded.recycle()
                            }
                        } else {
                            decoded
                        }

                    val pixels = IntArray(scaled.width * scaled.height)
                    scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
                    val raw = MeshPicRawImage(width = scaled.width, height = scaled.height, argb = pixels)
                    scaled.recycle()
                    raw
                }
                    .getOrNull()
            }
        }
    }
}
