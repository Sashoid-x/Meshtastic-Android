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
package org.meshtastic.feature.messaging.zxmedia

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure-Kotlin image codec ported from ZX-SMS `ZxImage` (YCbCr 4:2:0, 8x8 DCT, JPEG quantization scaled by `q`, zigzag
 * ordering, and adaptive binary arithmetic coding via [ZxBin]).
 *
 * Stream body format (after leading [ZxMediaType.IMAGE] byte): `[W/8-1: 5][H/8-1: 5][q: 5][color: 1][arith-coded
 * coefficients...]`
 */
@Suppress("MagicNumber", "ReturnCount", "LoopWithTooManyJumpStatements", "NestedBlockDepth", "TooManyFunctions")
object ZxImageCodec {
    const val MAX_SIDE: Int = 256

    data class ZxPicture(val width: Int, val height: Int, val quality: Int, val color: Boolean, val argb: IntArray) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is ZxPicture) return false
            return width == other.width &&
                height == other.height &&
                quality == other.quality &&
                color == other.color &&
                argb.contentEquals(other.argb)
        }

        override fun hashCode(): Int {
            var result = width
            result = 31 * result + height
            result = 31 * result + quality
            result = 31 * result + color.hashCode()
            result = 31 * result + argb.contentHashCode()
            return result
        }
    }

    private val QY =
        intArrayOf(
            16,
            11,
            10,
            16,
            24,
            40,
            51,
            61,
            12,
            12,
            14,
            19,
            26,
            58,
            60,
            55,
            14,
            13,
            16,
            24,
            40,
            57,
            69,
            56,
            14,
            17,
            22,
            29,
            51,
            87,
            80,
            62,
            18,
            22,
            37,
            56,
            68,
            109,
            103,
            77,
            24,
            35,
            55,
            64,
            81,
            104,
            113,
            92,
            49,
            64,
            78,
            87,
            103,
            121,
            120,
            101,
            72,
            92,
            95,
            98,
            112,
            100,
            103,
            99,
        )
    private val QC =
        intArrayOf(
            17,
            18,
            24,
            47,
            99,
            99,
            99,
            99,
            18,
            21,
            26,
            66,
            99,
            99,
            99,
            99,
            24,
            26,
            56,
            99,
            99,
            99,
            99,
            99,
            47,
            66,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
            99,
        )
    private val ZZ =
        intArrayOf(
            0,
            1,
            8,
            16,
            9,
            2,
            3,
            10,
            17,
            24,
            32,
            25,
            18,
            11,
            4,
            5,
            12,
            19,
            26,
            33,
            40,
            48,
            41,
            34,
            27,
            20,
            13,
            6,
            7,
            14,
            21,
            28,
            35,
            42,
            49,
            56,
            57,
            50,
            43,
            36,
            29,
            22,
            15,
            23,
            30,
            37,
            44,
            51,
            58,
            59,
            52,
            45,
            38,
            31,
            39,
            46,
            53,
            60,
            61,
            54,
            47,
            55,
            62,
            63,
        )

    private val COS: Array<DoubleArray> =
        Array(8) { x ->
            DoubleArray(8) { u ->
                (if (u == 0) sqrt(0.125) else 0.5) * cos((2 * x + 1) * u * PI / 16.0)
            }
        }

    private fun quantTable(chroma: Boolean, q: Int): IntArray {
        val base = if (chroma) QC else QY
        val scale = 2.0.pow((q - 8) / 3.0)
        return IntArray(64) { i -> max(1, (base[i] * scale).roundToInt()) }
    }

    private fun ceil8(v: Int): Int = max(8, ((v + 7) / 8) * 8)

    private class Ctx {
        val dcZero = ZxBin()
        val dcPre = Array(16) { ZxBin() }
        val coded = Array(3) { ZxBin() }
        val sig = Array(16) { ZxBin() }
        val last = Array(16) { ZxBin() }
        val g1 = Array(16) { ZxBin() }
        val aPre = Array(16) { ZxBin() }
    }

    private fun encExpGolomb(enc: ZxArithEncoder, bins: Array<ZxBin>, value: Int) {
        var x = value + 1
        val bits = 31 - x.countLeadingZeroBits()
        for (i in 0 until bits.coerceAtMost(15)) {
            bins[i].encode(enc, 1)
        }
        bins[bits.coerceAtMost(15)].encode(enc, 0)
        for (i in bits - 1 downTo 0) {
            enc.writeRawBits((x ushr i) and 1, 1)
        }
    }

    private fun decExpGolomb(dec: ZxArithDecoder, bins: Array<ZxBin>): Int {
        var bits = 0
        while (bits < 15 && bins[bits].decode(dec) == 1) {
            bits++
        }
        var x = 1
        repeat(bits) {
            x = (x shl 1) or dec.readRawBits(1)
        }
        return x - 1
    }

    private fun dct2d(block: DoubleArray): DoubleArray {
        val tmp = DoubleArray(64)
        for (y in 0 until 8) {
            for (u in 0 until 8) {
                var sum = 0.0
                for (x in 0 until 8) sum += block[y * 8 + x] * COS[x][u]
                tmp[y * 8 + u] = sum
            }
        }
        val out = DoubleArray(64)
        for (u in 0 until 8) {
            for (v in 0 until 8) {
                var sum = 0.0
                for (y in 0 until 8) sum += tmp[y * 8 + u] * COS[y][v]
                out[v * 8 + u] = sum
            }
        }
        return out
    }

    private fun idct2d(coeff: DoubleArray): DoubleArray {
        val tmp = DoubleArray(64)
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                var sum = 0.0
                for (u in 0 until 8) sum += coeff[y * 8 + u] * COS[x][u]
                tmp[y * 8 + x] = sum
            }
        }
        val out = DoubleArray(64)
        for (x in 0 until 8) {
            for (y in 0 until 8) {
                var sum = 0.0
                for (v in 0 until 8) sum += tmp[v * 8 + x] * COS[y][v]
                out[y * 8 + x] = sum
            }
        }
        return out
    }

    private fun encodePlane(enc: ZxArithEncoder, ctx: Ctx, plane: DoubleArray, w: Int, h: Int, qt: IntArray) {
        val bxCount = w / 8
        val byCount = h / 8
        var prevDc = 0
        for (by in 0 until byCount) {
            for (bx in 0 until bxCount) {
                val block = DoubleArray(64)
                for (y in 0 until 8) {
                    for (x in 0 until 8) {
                        block[y * 8 + x] = plane[(by * 8 + y) * w + (bx * 8 + x)]
                    }
                }
                val freq = dct2d(block)
                val qBlock = IntArray(64) { i -> (freq[ZZ[i]] / qt[ZZ[i]]).roundToInt() }

                val dcDiff = qBlock[0] - prevDc
                prevDc = qBlock[0]
                if (dcDiff == 0) {
                    ctx.dcZero.encode(enc, 0)
                } else {
                    ctx.dcZero.encode(enc, 1)
                    enc.writeRawBits(if (dcDiff < 0) 1 else 0, 1)
                    encExpGolomb(enc, ctx.dcPre, kotlin.math.abs(dcDiff) - 1)
                }

                var lastNz = 0
                for (i in 1 until 64) {
                    if (qBlock[i] != 0) lastNz = i
                }
                if (lastNz == 0) {
                    ctx.coded[0].encode(enc, 0)
                } else {
                    ctx.coded[0].encode(enc, 1)
                    for (i in 1..lastNz) {
                        val band = (i / 4).coerceIn(0, 15)
                        val v = qBlock[i]
                        if (v == 0) {
                            ctx.sig[band].encode(enc, 0)
                        } else {
                            ctx.sig[band].encode(enc, 1)
                            val mag = kotlin.math.abs(v)
                            if (mag == 1) {
                                ctx.g1[band].encode(enc, 0)
                            } else {
                                ctx.g1[band].encode(enc, 1)
                                encExpGolomb(enc, ctx.aPre, mag - 2)
                            }
                            enc.writeRawBits(if (v < 0) 1 else 0, 1)
                            ctx.last[band].encode(enc, if (i == lastNz) 1 else 0)
                        }
                    }
                }
            }
        }
    }

    private fun decodePlane(dec: ZxArithDecoder, ctx: Ctx, w: Int, h: Int, qt: IntArray): DoubleArray {
        val out = DoubleArray(w * h)
        val bxCount = w / 8
        val byCount = h / 8
        var prevDc = 0
        for (by in 0 until byCount) {
            for (bx in 0 until bxCount) {
                val qBlock = IntArray(64)
                val dcNonZero = ctx.dcZero.decode(dec)
                val dcDiff =
                    if (dcNonZero == 0) {
                        0
                    } else {
                        val neg = dec.readRawBits(1)
                        val mag = decExpGolomb(dec, ctx.dcPre) + 1
                        if (neg == 1) -mag else mag
                    }
                prevDc += dcDiff
                qBlock[0] = prevDc

                val hasAc = ctx.coded[0].decode(dec)
                if (hasAc == 1) {
                    for (i in 1 until 64) {
                        val band = (i / 4).coerceIn(0, 15)
                        if (ctx.sig[band].decode(dec) == 1) {
                            val mag =
                                if (ctx.g1[band].decode(dec) == 0) {
                                    1
                                } else {
                                    decExpGolomb(dec, ctx.aPre) + 2
                                }
                            val neg = dec.readRawBits(1)
                            qBlock[i] = if (neg == 1) -mag else mag
                            if (ctx.last[band].decode(dec) == 1) break
                        }
                    }
                }

                val freq = DoubleArray(64)
                for (i in 0 until 64) {
                    freq[ZZ[i]] = qBlock[i].toDouble() * qt[ZZ[i]]
                }
                val spatial = idct2d(freq)
                for (y in 0 until 8) {
                    for (x in 0 until 8) {
                        out[(by * 8 + y) * w + (bx * 8 + x)] = spatial[y * 8 + x]
                    }
                }
            }
        }
        return out
    }

    /** Encodes ARGB pixels into a ZX-SMS image stream body (without leading type byte). */
    fun encodeImageBody(argb: IntArray, width: Int, height: Int, quality: Int = 10, color: Boolean = true): ByteArray {
        val w = ceil8(width.coerceIn(8, MAX_SIDE))
        val h = ceil8(height.coerceIn(8, MAX_SIDE))
        val q = quality.coerceIn(0, 31)

        val yPlane = DoubleArray(w * h)
        val cw = ceil8(w / 2)
        val ch = ceil8(h / 2)
        val cbPlane = DoubleArray(cw * ch)
        val crPlane = DoubleArray(cw * ch)

        for (y in 0 until h) {
            val sy = y.coerceAtMost(height - 1)
            for (x in 0 until w) {
                val sx = x.coerceAtMost(width - 1)
                val px = argb[sy * width + sx]
                val r = ((px ushr 16) and 0xFF).toDouble()
                val g = ((px ushr 8) and 0xFF).toDouble()
                val b = (px and 0xFF).toDouble()
                yPlane[y * w + x] = 0.299 * r + 0.587 * g + 0.114 * b - 128.0
                if (color) {
                    val cx = x / 2
                    val cy = y / 2
                    val idx = cy * cw + cx
                    cbPlane[idx] += (-0.168736 * r - 0.331264 * g + 0.5 * b) * 0.25
                    crPlane[idx] += (0.5 * r - 0.418688 * g - 0.081312 * b) * 0.25
                }
            }
        }

        val enc = ZxArithEncoder()
        enc.writeRawBits((w / 8 - 1).coerceIn(0, 31), 5)
        enc.writeRawBits((h / 8 - 1).coerceIn(0, 31), 5)
        enc.writeRawBits(q, 5)
        enc.writeRawBits(if (color) 1 else 0, 1)

        encodePlane(enc, Ctx(), yPlane, w, h, quantTable(chroma = false, q = q))
        if (color) {
            val cQt = quantTable(chroma = true, q = q)
            encodePlane(enc, Ctx(), cbPlane, cw, ch, cQt)
            encodePlane(enc, Ctx(), crPlane, cw, ch, cQt)
        }
        return enc.finish()
    }

    /** Decodes a ZX-SMS image stream body (without leading type byte) back into ARGB pixels. */
    fun decodeImageBody(body: ByteArray): ZxPicture? {
        if (body.size < 2) return null
        val dec = ZxArithDecoder(body)
        val w = (dec.readRawBits(5) + 1) * 8
        val h = (dec.readRawBits(5) + 1) * 8
        val q = dec.readRawBits(5)
        val color = dec.readRawBits(1) == 1
        if (w > MAX_SIDE || h > MAX_SIDE) return null

        val yPlane = decodePlane(dec, Ctx(), w, h, quantTable(chroma = false, q = q))
        val cw = ceil8(w / 2)
        val ch = ceil8(h / 2)
        val cbPlane: DoubleArray?
        val crPlane: DoubleArray?
        if (color) {
            val cQt = quantTable(chroma = true, q = q)
            cbPlane = decodePlane(dec, Ctx(), cw, ch, cQt)
            crPlane = decodePlane(dec, Ctx(), cw, ch, cQt)
        } else {
            cbPlane = null
            crPlane = null
        }
        if (dec.isOverrun) return null

        val argb = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val yy = yPlane[y * w + x] + 128.0
                val cb = if (cbPlane != null) cbPlane[(y / 2) * cw + (x / 2)] else 0.0
                val cr = if (crPlane != null) crPlane[(y / 2) * cw + (x / 2)] else 0.0
                val r = (yy + 1.402 * cr).roundToInt().coerceIn(0, 255)
                val g = (yy - 0.344136 * cb - 0.714136 * cr).roundToInt().coerceIn(0, 255)
                val b = (yy + 1.772 * cb).roundToInt().coerceIn(0, 255)
                argb[y * w + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return ZxPicture(width = w, height = h, quality = q, color = color, argb = argb)
    }

    /** Resizes ARGB image with bilinear sampling so [encodeImageBody] fills [maxBytes] at best possible quality. */
    fun fitToBudget(argb: IntArray, width: Int, height: Int, maxBytes: Int, color: Boolean = true): ByteArray {
        val targetSides = listOf(256, 224, 192, 160, 144, 128, 112, 96, 80, 64, 48, 32)
        val qualities = listOf(1, 2, 3, 4, 5, 6, 8, 10, 12, 15, 18, 22, 26)
        for (side in targetSides) {
            val scale = side.toDouble() / max(width, height).coerceAtLeast(1)
            val tw = ceil8((width * scale).roundToInt().coerceIn(8, side))
            val th = ceil8((height * scale).roundToInt().coerceIn(8, side))
            val scaled = resizeArgb(argb, width, height, tw, th)
            for (q in qualities) {
                val encoded = ZxMediaType.wrap(ZxMediaType.IMAGE, encodeImageBody(scaled, tw, th, q, color))
                if (encoded.size <= maxBytes) return encoded
            }
        }
        val tiny = resizeArgb(argb, width, height, 32, 32)
        return ZxMediaType.wrap(ZxMediaType.IMAGE, encodeImageBody(tiny, 32, 32, 28, color = false))
    }

    fun decodeStream(stream: ByteArray): ZxPicture? {
        if (ZxMediaType.typeOf(stream) != ZxMediaType.IMAGE) return null
        return decodeImageBody(ZxMediaType.unwrapBody(stream))
    }

    private fun resizeArgb(src: IntArray, sw: Int, sh: Int, dw: Int, dh: Int): IntArray {
        val dst = IntArray(dw * dh)
        for (y in 0 until dh) {
            val sy = ((y.toLong() * sh) / dh).toInt().coerceIn(0, sh - 1)
            for (x in 0 until dw) {
                val sx = ((x.toLong() * sw) / dw).toInt().coerceIn(0, sw - 1)
                dst[y * dw + x] = src[sy * sw + sx]
            }
        }
        return dst
    }
}
