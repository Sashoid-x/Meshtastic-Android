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
package org.meshtastic.feature.messaging.meshpic

import kotlin.math.roundToInt

/**
 * Color palettes for MeshPic v3 (ported from `codec_v2.py` and `codec_v3.py`). Each palette entry is stored as a packed
 * `0xFFRRGGBB` Int.
 */
@Suppress("MagicNumber")
object MeshPicPalettes {
    const val AUTO_ID: Int = 0xFF

    val MONO1 = intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt())

    val GRAY8 =
        intArrayOf(
            rgb(0, 0, 0),
            rgb(36, 36, 36),
            rgb(73, 73, 73),
            rgb(109, 109, 109),
            rgb(146, 146, 146),
            rgb(182, 182, 182),
            rgb(219, 219, 219),
            rgb(255, 255, 255),
        )

    val RGB8 =
        intArrayOf(
            rgb(0, 0, 0),
            rgb(255, 0, 0),
            rgb(0, 255, 0),
            rgb(255, 255, 0),
            rgb(0, 0, 255),
            rgb(255, 0, 255),
            rgb(0, 255, 255),
            rgb(255, 255, 255),
        )

    val RETRO8 =
        intArrayOf(
            rgb(20, 16, 19),
            rgb(59, 45, 102),
            rgb(217, 56, 58),
            rgb(242, 140, 40),
            rgb(247, 226, 107),
            rgb(56, 183, 100),
            rgb(59, 139, 235),
            rgb(244, 244, 244),
        )

    val SEPIA8 =
        intArrayOf(
            rgb(18, 12, 8),
            rgb(48, 32, 20),
            rgb(82, 56, 36),
            rgb(118, 84, 56),
            rgb(154, 114, 78),
            rgb(188, 148, 108),
            rgb(220, 188, 152),
            rgb(248, 236, 214),
        )

    val GRAY16 =
        IntArray(16) { i ->
            val v = (i * 255f / 15f).roundToInt()
            rgb(v, v, v)
        }

    val VGA16 =
        intArrayOf(
            rgb(0, 0, 0),
            rgb(128, 0, 0),
            rgb(0, 128, 0),
            rgb(128, 128, 0),
            rgb(0, 0, 128),
            rgb(128, 0, 128),
            rgb(0, 128, 128),
            rgb(192, 192, 192),
            rgb(128, 128, 128),
            rgb(255, 0, 0),
            rgb(0, 255, 0),
            rgb(255, 255, 0),
            rgb(0, 0, 255),
            rgb(255, 0, 255),
            rgb(0, 255, 255),
            rgb(255, 255, 255),
        )

    val PICO16 =
        intArrayOf(
            rgb(0, 0, 0),
            rgb(29, 43, 83),
            rgb(126, 37, 83),
            rgb(0, 135, 81),
            rgb(171, 82, 54),
            rgb(95, 87, 79),
            rgb(194, 195, 199),
            rgb(255, 241, 232),
            rgb(255, 0, 77),
            rgb(255, 163, 0),
            rgb(255, 236, 39),
            rgb(0, 228, 54),
            rgb(41, 173, 255),
            rgb(131, 118, 156),
            rgb(255, 119, 168),
            rgb(255, 204, 170),
        )

    val SEPIA16 =
        IntArray(16) { i ->
            rgb(
                (12 + i * 16.0).roundToInt().coerceIn(0, 255),
                (8 + i * 15.2).roundToInt().coerceIn(0, 255),
                (5 + i * 13.8).roundToInt().coerceIn(0, 255),
            )
        }

    val FIXED_8: Map<Int, Pair<String, IntArray>> =
        mapOf(
            0 to ("GRAY8" to GRAY8),
            1 to ("RGB8" to RGB8),
            2 to ("RETRO8" to RETRO8),
            3 to ("SEPIA8" to SEPIA8),
        )

    val FIXED_16: Map<Int, Pair<String, IntArray>> =
        mapOf(
            10 to ("GRAY16" to GRAY16),
            11 to ("VGA16" to VGA16),
            12 to ("PICO16" to PICO16),
            13 to ("SEPIA16" to SEPIA16),
        )

    val ALL_NAMES: List<String> =
        listOf(
            "AUTO",
            "AUTO16",
            "AUTO8",
            "MONO1",
            "GRAY16",
            "VGA16",
            "PICO16",
            "SEPIA16",
            "GRAY8",
            "RGB8",
            "RETRO8",
            "SEPIA8",
        )

    fun fixedByName(name: String): Pair<Int, IntArray>? {
        val upper = name.uppercase()
        for ((id, entry) in FIXED_8) {
            if (entry.first == upper) return id to entry.second
        }
        for ((id, entry) in FIXED_16) {
            if (entry.first == upper) return id to entry.second
        }
        return null
    }

    /** Builds a median-cut adaptive palette of [colorCount] colors sorted by luma. */
    fun buildAdaptivePalette(argb: IntArray, colorCount: Int): IntArray {
        val sampleStep = (argb.size / 4096).coerceAtLeast(1)
        val pixels = ArrayList<Int>(argb.size / sampleStep + 1)
        var i = 0
        while (i < argb.size) {
            pixels.add(argb[i] and 0x00FFFFFF)
            i += sampleStep
        }
        if (pixels.isEmpty()) return if (colorCount <= 8) GRAY8 else GRAY16

        val boxes = mutableListOf(pixels)
        while (boxes.size < colorCount) {
            var splitIdx = -1
            var maxRange = -1
            var splitChannel = 0
            for (bi in boxes.indices) {
                val box = boxes[bi]
                if (box.size < 2) continue
                var rMin = 255
                var rMax = 0
                var gMin = 255
                var gMax = 0
                var bMin = 255
                var bMax = 0
                for (px in box) {
                    val r = (px ushr 16) and 0xFF
                    val g = (px ushr 8) and 0xFF
                    val b = px and 0xFF
                    if (r < rMin) rMin = r
                    if (r > rMax) rMax = r
                    if (g < gMin) gMin = g
                    if (g > gMax) gMax = g
                    if (b < bMin) bMin = b
                    if (b > bMax) bMax = b
                }
                val rr = rMax - rMin
                val gr = gMax - gMin
                val br = bMax - bMin
                val range = maxOf(rr, gr, br)
                if (range > maxRange) {
                    maxRange = range
                    splitIdx = bi
                    splitChannel =
                        when {
                            gr >= rr && gr >= br -> 1
                            rr >= gr && rr >= br -> 0
                            else -> 2
                        }
                }
            }
            if (splitIdx < 0 || maxRange == 0) break
            val box = boxes.removeAt(splitIdx)
            box.sortBy { px ->
                when (splitChannel) {
                    0 -> (px ushr 16) and 0xFF
                    1 -> (px ushr 8) and 0xFF
                    else -> px and 0xFF
                }
            }
            val mid = box.size / 2
            boxes.add(ArrayList(box.subList(0, mid)))
            boxes.add(ArrayList(box.subList(mid, box.size)))
        }

        val palette =
            boxes
                .map { box ->
                    var rs = 0L
                    var gs = 0L
                    var bs = 0L
                    for (px in box) {
                        rs += (px ushr 16) and 0xFF
                        gs += (px ushr 8) and 0xFF
                        bs += px and 0xFF
                    }
                    val n = box.size.coerceAtLeast(1)
                    rgb((rs / n).toInt(), (gs / n).toInt(), (bs / n).toInt())
                }
                .toMutableList()
        while (palette.size < colorCount) {
            palette.add(0xFF000000.toInt())
        }
        return palette
            .sortedBy { c ->
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                r * 0.299 + g * 0.587 + b * 0.114
            }
            .toIntArray()
    }

    /** Perceptually-weighted RGB squared distance matching `codec_v2._perceptual_error_rgb`. */
    fun colorDistSq(r1: Int, g1: Int, b1: Int, r2: Int, g2: Int, b2: Int): Int {
        val dr = r1 - r2
        val dg = g1 - g2
        val db = b1 - b2
        return 3 * dr * dr + 4 * dg * dg + 2 * db * db
    }

    fun nearestIndex(r: Int, g: Int, b: Int, palette: IntArray): Int {
        var bestIdx = 0
        var bestDist = Int.MAX_VALUE
        for (i in palette.indices) {
            val c = palette[i]
            val d = colorDistSq(r, g, b, (c ushr 16) and 0xFF, (c ushr 8) and 0xFF, c and 0xFF)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return bestIdx
    }

    /** Quantizes ARGB image to palette indices, optionally applying Floyd-Steinberg dithering. */
    fun quantize(argb: IntArray, width: Int, height: Int, palette: IntArray, dither: Boolean): IntArray {
        val indices = IntArray(width * height)
        if (!dither) {
            for (i in indices.indices) {
                val px = argb[i]
                indices[i] = nearestIndex((px ushr 16) and 0xFF, (px ushr 8) and 0xFF, px and 0xFF, palette)
            }
            return indices
        }

        val errR = FloatArray(width * height)
        val errG = FloatArray(width * height)
        val errB = FloatArray(width * height)
        for (i in indices.indices) {
            val px = argb[i]
            errR[i] = ((px ushr 16) and 0xFF).toFloat()
            errG[i] = ((px ushr 8) and 0xFF).toFloat()
            errB[i] = (px and 0xFF).toFloat()
        }

        for (y in 0 until height) {
            for (x in 0 until width) {
                val pos = y * width + x
                val r = errR[pos].roundToInt().coerceIn(0, 255)
                val g = errG[pos].roundToInt().coerceIn(0, 255)
                val b = errB[pos].roundToInt().coerceIn(0, 255)
                val idx = nearestIndex(r, g, b, palette)
                indices[pos] = idx
                val chosen = palette[idx]
                val dr = (r - ((chosen ushr 16) and 0xFF)).toFloat()
                val dg = (g - ((chosen ushr 8) and 0xFF)).toFloat()
                val db = (b - (chosen and 0xFF)).toFloat()

                if (x + 1 < width) {
                    errR[pos + 1] += dr * 7f / 16f
                    errG[pos + 1] += dg * 7f / 16f
                    errB[pos + 1] += db * 7f / 16f
                }
                if (y + 1 < height) {
                    if (x > 0) {
                        errR[pos + width - 1] += dr * 3f / 16f
                        errG[pos + width - 1] += dg * 3f / 16f
                        errB[pos + width - 1] += db * 3f / 16f
                    }
                    errR[pos + width] += dr * 5f / 16f
                    errG[pos + width] += dg * 5f / 16f
                    errB[pos + width] += db * 5f / 16f
                    if (x + 1 < width) {
                        errR[pos + width + 1] += dr * 1f / 16f
                        errG[pos + width + 1] += dg * 1f / 16f
                        errB[pos + width + 1] += db * 1f / 16f
                    }
                }
            }
        }
        return indices
    }

    /** Chooses `MONO1`, `AUTO8`, or `AUTO16` based on unique sampled color count. */
    fun selectAutoPalette(argb: IntArray): String {
        val sampleStep = (argb.size / 4096).coerceAtLeast(1)
        val unique = HashSet<Int>()
        var i = 0
        while (i < argb.size && unique.size <= 9) {
            unique.add(argb[i] and 0x00FFFFFF)
            i += sampleStep
        }
        return when {
            unique.size <= 2 && unique.all { it == 0x000000 || it == 0xFFFFFF } -> "MONO1"
            unique.size <= 8 -> "AUTO8"
            else -> "AUTO16"
        }
    }

    private fun rgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
}
