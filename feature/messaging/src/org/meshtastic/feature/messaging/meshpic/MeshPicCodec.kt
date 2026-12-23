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

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure-Kotlin port of the **MeshPic v3** unified image codec (`codec_v3.py`):
 * - 1..8 packets of <= 200 bytes with 3-byte header (`magic = 0b11`) and random-order reassembly.
 * - Palettes: `AUTO`, `AUTO16`, `AUTO8`, `MONO1`, `GRAY16`, `VGA16`, `PICO16`, `SEPIA16`, `GRAY8`, `RGB8`, `RETRO8`,
 *   `SEPIA8`.
 * - Modes: `auto`, `sharp`, `photo` (competing `RAW`, `RLE_GR`, `CTX_ARITH`, and `DCT_DITHER`).
 */
@Suppress(
    "MagicNumber",
    "ReturnCount",
    "LoopWithTooManyJumpStatements",
    "NestedBlockDepth",
    "TooManyFunctions",
    "LongMethod",
)
object MeshPicCodec {
    enum class Mode(val label: String) {
        AUTO("Авто"),
        SHARP("Чётко"),
        PHOTO("Фото"),
    }

    data class MeshPicImage(
        val width: Int,
        val height: Int,
        val paletteName: String,
        val colors: Int,
        val modeName: String,
        val argb: IntArray,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is MeshPicImage) return false
            return width == other.width &&
                height == other.height &&
                paletteName == other.paletteName &&
                colors == other.colors &&
                modeName == other.modeName &&
                argb.contentEquals(other.argb)
        }

        override fun hashCode(): Int {
            var result = width
            result = 31 * result + height
            result = 31 * result + paletteName.hashCode()
            result = 31 * result + colors
            result = 31 * result + modeName.hashCode()
            result = 31 * result + argb.contentHashCode()
            return result
        }
    }

    data class EncodedResult(
        val packets: List<ByteArray>,
        val stream: ByteArray,
        val modeName: String,
        val paletteName: String,
        val colors: Int,
        val encW: Int,
        val encH: Int,
        val origW: Int,
        val origH: Int,
    )

    private const val KIND_V1 = 0
    private const val KIND_V2 = 1
    private const val KIND_V3_4BIT = 2

    private const val ENGINE_RAW = 0
    private const val ENGINE_RLE = 1
    private const val ENGINE_DCT = 3

    // ─── Bit & Varint I/O ────────────────────────────────────────────────────

    private class BitWriter {
        private val buf = ArrayList<Byte>()
        private var acc = 0
        private var nbits = 0

        val byteSize: Int
            get() = buf.size + if (nbits > 0) 1 else 0

        fun writeBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) {
                acc = (acc shl 1) or ((value ushr i) and 1)
                nbits++
                if (nbits == 8) {
                    buf.add(acc.toByte())
                    acc = 0
                    nbits = 0
                }
            }
        }

        fun writeBit(bit: Int) {
            acc = (acc shl 1) or (bit and 1)
            nbits++
            if (nbits == 8) {
                buf.add(acc.toByte())
                acc = 0
                nbits = 0
            }
        }

        fun writeGolombRice(value: Int, k: Int) {
            val q = value ushr k
            repeat(q) { writeBit(1) }
            writeBit(0)
            if (k > 0) writeBits(value and ((1 shl k) - 1), k)
        }

        fun writeExpGolombSigned(value: Int) {
            val mapped = if (value <= 0) -2 * value else 2 * value - 1
            val v = mapped + 1
            var len = 0
            var t = v
            while (t > 0) {
                len++
                t = t ushr 1
            }
            repeat((len - 1).coerceAtLeast(0)) { writeBit(0) }
            writeBits(v, len.coerceAtLeast(1))
        }

        fun toByteArray(): ByteArray {
            val size = buf.size + if (nbits > 0) 1 else 0
            val out = ByteArray(size)
            for (i in buf.indices) out[i] = buf[i]
            if (nbits > 0) out[buf.size] = (acc shl (8 - nbits)).toByte()
            return out
        }
    }

    private class BitReader(private val data: ByteArray) {
        private var bitPos = 0

        fun readBit(): Int {
            val byteIdx = bitPos ushr 3
            if (byteIdx >= data.size) return 0
            val bit = (data[byteIdx].toInt() ushr (7 - (bitPos and 7))) and 1
            bitPos++
            return bit
        }

        fun readBits(count: Int): Int {
            var v = 0
            repeat(count) { v = (v shl 1) or readBit() }
            return v
        }

        fun readGolombRice(k: Int): Int {
            var q = 0
            while (q < 1_000_000 && readBit() == 1) q++
            val r = if (k > 0) readBits(k) else 0
            return (q shl k) or r
        }

        fun readExpGolombSigned(): Int {
            var zeros = 0
            while (zeros < 32 && readBit() == 0) zeros++
            val v = (1 shl zeros) or (if (zeros > 0) readBits(zeros) else 0)
            val mapped = v - 1
            return if ((mapped and 1) == 0) -(mapped ushr 1) else (mapped + 1) ushr 1
        }
    }

    private fun encodeVarint(n: Int): ByteArray {
        val out = ArrayList<Byte>()
        var v = n.coerceAtLeast(0)
        while (true) {
            val b = v and 0x7F
            v = v ushr 7
            if (v != 0) {
                out.add((b or 0x80).toByte())
            } else {
                out.add(b.toByte())
                break
            }
        }
        return out.toByteArray()
    }

    private fun decodeVarint(data: ByteArray, startPos: Int): Pair<Int, Int> {
        var valOut = 0
        var shift = 0
        var pos = startPos
        while (pos < data.size && shift < 28) {
            val b = data[pos++].toInt() and 0xFF
            valOut = valOut or ((b and 0x7F) shl shift)
            if ((b and 0x80) == 0) return valOut to pos
            shift += 7
        }
        return valOut to pos
    }

    // ─── Header Packing ──────────────────────────────────────────────────────

    private data class UnpackedHeader(
        val kind: Int,
        val engine: Int,
        val submode: Int,
        val paletteId: Int,
        val paletteName: String,
        val palette: IntArray,
        val bpp: Int,
        val encW: Int,
        val encH: Int,
        val origW: Int,
        val origH: Int,
        val payloadOffset: Int,
    )

    private fun packHeader(
        kind: Int,
        engine: Int,
        submode: Int,
        paletteId: Int,
        palette: IntArray,
        encW: Int,
        encH: Int,
        origW: Int,
        origH: Int,
    ): ByteArray {
        val hasOrig = if (encW != origW || encH != origH) 1 else 0
        val isAuto = if (paletteId == MeshPicPalettes.AUTO_ID) 1 else 0
        val b0 =
            ((kind and 0x3) shl 6) or ((engine and 0x3) shl 4) or (hasOrig shl 3) or (isAuto shl 2) or (submode and 0x3)
        val out = ArrayList<Byte>()
        out.add(b0.toByte())
        out.add((paletteId and 0xFF).toByte())
        encodeVarint(encW - 1).forEach { out.add(it) }
        encodeVarint(encH - 1).forEach { out.add(it) }
        if (hasOrig == 1) {
            encodeVarint(origW - 1).forEach { out.add(it) }
            encodeVarint(origH - 1).forEach { out.add(it) }
        }
        if (isAuto == 1) {
            for (c in palette) {
                out.add(((c ushr 16) and 0xFF).toByte())
                out.add(((c ushr 8) and 0xFF).toByte())
                out.add((c and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }

    private fun unpackHeader(stream: ByteArray): UnpackedHeader? {
        if (stream.size < 4) return null
        val b0 = stream[0].toInt() and 0xFF
        val kind = (b0 ushr 6) and 0x3
        val engine = (b0 ushr 4) and 0x3
        val hasOrig = (b0 ushr 3) and 0x1
        val isAuto = (b0 ushr 2) and 0x1
        val submode = b0 and 0x3
        val paletteId = stream[1].toInt() and 0xFF
        var pos = 2

        val (ewM1, p1) = decodeVarint(stream, pos)
        pos = p1
        val (ehM1, p2) = decodeVarint(stream, pos)
        pos = p2
        val encW = ewM1 + 1
        val encH = ehM1 + 1
        if (encW !in 1..512 || encH !in 1..512) return null

        val origW: Int
        val origH: Int
        if (hasOrig == 1) {
            val (owM1, p3) = decodeVarint(stream, pos)
            pos = p3
            val (ohM1, p4) = decodeVarint(stream, pos)
            pos = p4
            origW = owM1 + 1
            origH = ohM1 + 1
        } else {
            origW = encW
            origH = encH
        }

        val colors: Int
        val bpp: Int
        when (kind) {
            KIND_V1 -> {
                colors = 2
                bpp = 1
            }

            KIND_V2 -> {
                colors = 8
                bpp = 3
            }

            KIND_V3_4BIT -> {
                colors = 16
                bpp = 4
            }

            else -> return null
        }

        val paletteName: String
        val palette: IntArray
        when {
            kind == KIND_V1 -> {
                paletteName = "MONO1"
                palette = MeshPicPalettes.MONO1
            }

            isAuto == 1 -> {
                val palBytes = colors * 3
                if (pos + palBytes > stream.size) return null
                palette =
                    IntArray(colors) { i ->
                        val r = stream[pos + i * 3].toInt() and 0xFF
                        val g = stream[pos + i * 3 + 1].toInt() and 0xFF
                        val b = stream[pos + i * 3 + 2].toInt() and 0xFF
                        (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                pos += palBytes
                paletteName = if (kind == KIND_V2) "AUTO8" else "AUTO16"
            }

            kind == KIND_V2 -> {
                val entry = MeshPicPalettes.FIXED_8[paletteId] ?: return null
                paletteName = entry.first
                palette = entry.second
            }

            else -> {
                val entry = MeshPicPalettes.FIXED_16[paletteId] ?: return null
                paletteName = entry.first
                palette = entry.second
            }
        }

        return UnpackedHeader(
            kind = kind,
            engine = engine,
            submode = submode,
            paletteId = paletteId,
            paletteName = paletteName,
            palette = palette,
            bpp = bpp,
            encW = encW,
            encH = encH,
            origW = origW,
            origH = origH,
            payloadOffset = pos,
        )
    }

    // ─── Compression Engines ─────────────────────────────────────────────────

    private fun encodeRaw(indices: IntArray, bpp: Int): Pair<Int, ByteArray> {
        val first = indices[0]
        if (indices.all { it == first }) {
            return 1 to byteArrayOf(first.toByte())
        }
        val bw = BitWriter()
        for (idx in indices) {
            bw.writeBits(idx, bpp)
        }
        return 0 to bw.toByteArray()
    }

    private fun decodeRaw(payload: ByteArray, submode: Int, bpp: Int, w: Int, h: Int): IntArray {
        val total = w * h
        if (submode == 1) {
            val valOut = if (payload.isNotEmpty()) payload[0].toInt() and ((1 shl bpp) - 1) else 0
            return IntArray(total) { valOut }
        }
        val br = BitReader(payload)
        return IntArray(total) { br.readBits(bpp) }
    }

    private fun encodeRle(indices: IntArray, bpp: Int, maxPayload: Int): Pair<Int, ByteArray>? {
        if (indices.isEmpty()) return null
        val runs = ArrayList<Pair<Int, Int>>()
        var cur = indices[0]
        var count = 1
        for (i in 1 until indices.size) {
            if (indices[i] == cur) {
                count++
            } else {
                runs.add(cur to (count - 1))
                cur = indices[i]
                count = 1
            }
        }
        runs.add(cur to (count - 1))

        var bestK = -1
        var bestBytes: ByteArray? = null
        for (k in 0..3) {
            val bw = BitWriter()
            var aborted = false
            for ((color, rm1) in runs) {
                bw.writeBits(color, bpp)
                bw.writeGolombRice(rm1, k)
                if (bw.byteSize > maxPayload) {
                    aborted = true
                    break
                }
            }
            if (!aborted) {
                val arr = bw.toByteArray()
                if (arr.size <= maxPayload && (bestBytes == null || arr.size < bestBytes.size)) {
                    bestK = k
                    bestBytes = arr
                }
            }
        }
        return if (bestK >= 0 && bestBytes != null) bestK to bestBytes else null
    }

    private fun decodeRle(payload: ByteArray, submode: Int, bpp: Int, w: Int, h: Int): IntArray {
        val k = submode and 0x3
        val br = BitReader(payload)
        val total = w * h
        val out = IntArray(total)
        var pos = 0
        while (pos < total) {
            val color = br.readBits(bpp)
            val run = br.readGolombRice(k) + 1
            val end = minOf(total, pos + run)
            for (i in pos until end) out[i] = color
            pos = end
        }
        return out
    }

    private fun dctMatrix(n: Int): Array<DoubleArray> {
        val scale0 = sqrt(1.0 / n)
        val scale = sqrt(2.0 / n)
        return Array(n) { k ->
            val s = if (k == 0) scale0 else scale
            DoubleArray(n) { i -> s * cos(PI * (2.0 * i + 1.0) * k / (2.0 * n)) }
        }
    }

    private fun zigzagCoords(h: Int, w: Int): List<Pair<Int, Int>> {
        val coords = ArrayList<Pair<Int, Int>>(h * w)
        for (s in 0 until h + w - 1) {
            if ((s and 1) == 0) {
                var v = minOf(s, h - 1)
                var u = s - v
                while (v >= 0 && u < w) {
                    if (v != 0 || u != 0) coords.add(v to u)
                    v--
                    u++
                }
            } else {
                var u = minOf(s, w - 1)
                var v = s - u
                while (u >= 0 && v < h) {
                    if (v != 0 || u != 0) coords.add(v to u)
                    u--
                    v++
                }
            }
        }
        return coords
    }

    private fun encodeDct(
        argb: IntArray,
        origW: Int,
        origH: Int,
        kind: Int,
        paletteId: Int,
        palette: IntArray,
        isGray: Boolean,
        maxStreamBytes: Int,
    ): Pair<Int, ByteArray>? {
        val scale = minOf(1.0, 64.0 / maxOf(origW, origH).coerceAtLeast(1))
        val ew = (origW * scale).roundToInt().coerceIn(4, 64)
        val eh = (origH * scale).roundToInt().coerceIn(4, 64)
        val sub = if (isGray) 0 else 1
        val header = packHeader(kind, ENGINE_DCT, sub, paletteId, palette, ew, eh, origW, origH)
        val budget = maxStreamBytes - header.size
        val nCh = if (isGray) 1 else 3
        if (budget < nCh + 4) return null

        val small = resizeArgb(argb, origW, origH, ew, eh)
        val ch = dctMatrix(eh)
        val cw = dctMatrix(ew)
        val coords = zigzagCoords(eh, ew)
        val dcMax = sqrt((ew * eh).toDouble()).coerceAtLeast(1.0)

        val dcBytes = ByteArray(nCh)
        val acArrays = Array(nCh) { DoubleArray(coords.size) }

        for (c in 0 until nCh) {
            val plane =
                Array(eh) { y ->
                    DoubleArray(ew) { x ->
                        val px = small[y * ew + x]
                        if (isGray) {
                            val r = ((px ushr 16) and 0xFF) / 255.0
                            val g = ((px ushr 8) and 0xFF) / 255.0
                            val b = (px and 0xFF) / 255.0
                            r * 0.299 + g * 0.587 + b * 0.114
                        } else {
                            val shift = (2 - c) * 8
                            ((px ushr shift) and 0xFF) / 255.0
                        }
                    }
                }
            val tmp =
                Array(eh) { y ->
                    DoubleArray(ew) { u ->
                        var sum = 0.0
                        for (x in 0 until ew) sum += plane[y][x] * cw[u][x]
                        sum
                    }
                }
            val dct =
                Array(eh) { v ->
                    DoubleArray(ew) { u ->
                        var sum = 0.0
                        for (y in 0 until eh) sum += ch[v][y] * tmp[y][u]
                        sum
                    }
                }
            dcBytes[c] = ((dct[0][0] / dcMax).coerceIn(0.0, 1.0) * 255.0).roundToInt().toByte()
            for (i in coords.indices) {
                val (v, u) = coords[i]
                acArrays[c][i] = dct[v][u]
            }
        }

        fun tryQ(qIdx: Int): ByteArray? {
            val qStep = 0.02 * 1.045.pow(qIdx)
            val bw = BitWriter()
            for (c in 0 until nCh) {
                val ac = acArrays[c]
                val qAc = IntArray(ac.size) { (ac[it] / qStep).roundToInt() }
                var lastNz = 0
                for (i in qAc.indices) {
                    if (qAc[i] != 0) lastNz = i + 1
                }
                bw.writeExpGolombSigned(lastNz)
                for (i in 0 until lastNz) {
                    bw.writeExpGolombSigned(qAc[i])
                    if (bw.byteSize + nCh + 1 > budget) return null
                }
            }
            val streamBytes = bw.toByteArray()
            if (nCh + 1 + streamBytes.size > budget) return null
            val pay = ByteArray(nCh + 1 + streamBytes.size)
            dcBytes.copyInto(pay, 0)
            pay[nCh] = qIdx.toByte()
            streamBytes.copyInto(pay, nCh + 1)
            return pay
        }

        var lo = 0
        var hi = 255
        var bestPay: ByteArray? = null
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val res = tryQ(mid)
            if (res != null) {
                bestPay = res
                hi = mid - 1
            } else {
                lo = mid + 1
            }
        }
        return if (bestPay != null) {
            val out = ByteArray(header.size + bestPay.size)
            header.copyInto(out, 0)
            bestPay.copyInto(out, header.size)
            (ew * eh) to out
        } else {
            null
        }
    }

    private fun decodeDct(hdr: UnpackedHeader, payload: ByteArray): IntArray {
        val isGray = hdr.submode == 0
        val nCh = if (isGray) 1 else 3
        if (payload.size < nCh + 1) return IntArray(hdr.origW * hdr.origH)

        val dcBytes = IntArray(nCh) { payload[it].toInt() and 0xFF }
        val qIdx = payload[nCh].toInt() and 0xFF
        val qStep = 0.02 * 1.045.pow(qIdx)
        val ch = dctMatrix(hdr.encH)
        val cw = dctMatrix(hdr.encW)
        val coords = zigzagCoords(hdr.encH, hdr.encW)
        val br = BitReader(payload.copyOfRange(nCh + 1, payload.size))
        val dcMax = sqrt((hdr.encW * hdr.encH).toDouble()).coerceAtLeast(1.0)

        val channels =
            Array(nCh) { c ->
                val dct = Array(hdr.encH) { DoubleArray(hdr.encW) }
                dct[0][0] = (dcBytes[c] / 255.0) * dcMax
                val count = br.readExpGolombSigned().coerceIn(0, coords.size)
                for (i in 0 until count) {
                    val (v, u) = coords[i]
                    dct[v][u] = br.readExpGolombSigned() * qStep
                }
                val tmp =
                    Array(hdr.encH) { y ->
                        DoubleArray(hdr.encW) { u ->
                            var sum = 0.0
                            for (v in 0 until hdr.encH) sum += ch[v][y] * dct[v][u]
                            sum
                        }
                    }
                DoubleArray(hdr.encW * hdr.encH) { idx ->
                    val y = idx / hdr.encW
                    val x = idx % hdr.encW
                    var sum = 0.0
                    for (u in 0 until hdr.encW) sum += tmp[y][u] * cw[u][x]
                    sum.coerceIn(0.0, 1.0)
                }
            }

        val argbSmall =
            IntArray(hdr.encW * hdr.encH) { i ->
                if (isGray) {
                    val v = (channels[0][i] * 255.0).roundToInt().coerceIn(0, 255)
                    (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                } else {
                    val r = (channels[0][i] * 255.0).roundToInt().coerceIn(0, 255)
                    val g = (channels[1][i] * 255.0).roundToInt().coerceIn(0, 255)
                    val b = (channels[2][i] * 255.0).roundToInt().coerceIn(0, 255)
                    (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        val argbOut =
            if (hdr.encW != hdr.origW || hdr.encH != hdr.origH) {
                resizeArgbBilinear(argbSmall, hdr.encW, hdr.encH, hdr.origW, hdr.origH)
            } else {
                argbSmall
            }
        return MeshPicPalettes.quantize(argbOut, hdr.origW, hdr.origH, hdr.palette, dither = true)
    }

    private fun encodeExactAtRes(
        indices: IntArray,
        ew: Int,
        eh: Int,
        origW: Int,
        origH: Int,
        kind: Int,
        bpp: Int,
        paletteId: Int,
        palette: IntArray,
        maxStreamBytes: Int,
    ): ByteArray? {
        val rawHdr = packHeader(kind, ENGINE_RAW, 0, paletteId, palette, ew, eh, origW, origH)
        val maxPayload = maxStreamBytes - rawHdr.size
        if (maxPayload < 0) return null

        var best: ByteArray? = null

        val (rawSub, rawPay) = encodeRaw(indices, bpp)
        if (rawPay.size <= maxPayload) {
            val h = packHeader(kind, ENGINE_RAW, rawSub, paletteId, palette, ew, eh, origW, origH)
            val cand = h + rawPay
            best = cand
            if (rawSub == 1) return cand
        }

        val rleRes = encodeRle(indices, bpp, maxPayload)
        if (rleRes != null) {
            val (rleSub, rlePay) = rleRes
            val h = packHeader(kind, ENGINE_RLE, rleSub, paletteId, palette, ew, eh, origW, origH)
            val cand = h + rlePay
            if (best == null || cand.size < best.size) {
                best = cand
            }
        }
        return best
    }

    // ─── Public API ──────────────────────────────────────────────────────────

    fun encode(
        argb: IntArray,
        width: Int,
        height: Int,
        paletteName: String = "AUTO",
        maxPackets: Int = MeshPicPackets.MAX_PACKETS,
        mode: Mode = Mode.AUTO,
    ): EncodedResult {
        val clampedPkts = maxPackets.coerceIn(1, MeshPicPackets.MAX_PACKETS)
        val maxStreamBytes = clampedPkts * MeshPicPackets.PAYLOAD_CAP

        val resolvedPalName =
            if (paletteName.uppercase() == "AUTO") {
                MeshPicPalettes.selectAutoPalette(argb)
            } else {
                paletteName.uppercase()
            }

        val kind: Int
        val bpp: Int
        val paletteId: Int
        val palette: IntArray
        val isGray: Boolean

        when (resolvedPalName) {
            "MONO1" -> {
                kind = KIND_V1
                bpp = 1
                paletteId = 0
                palette = MeshPicPalettes.MONO1
                isGray = true
            }

            "AUTO8" -> {
                kind = KIND_V2
                bpp = 3
                paletteId = MeshPicPalettes.AUTO_ID
                palette = MeshPicPalettes.buildAdaptivePalette(argb, 8)
                isGray = false
            }

            "AUTO16" -> {
                kind = KIND_V3_4BIT
                bpp = 4
                paletteId = MeshPicPalettes.AUTO_ID
                palette = MeshPicPalettes.buildAdaptivePalette(argb, 16)
                isGray = false
            }

            else -> {
                val fixed = MeshPicPalettes.fixedByName(resolvedPalName) ?: (10 to MeshPicPalettes.GRAY16)
                paletteId = fixed.first
                palette = fixed.second
                if (palette.size <= 8) {
                    kind = KIND_V2
                    bpp = 3
                } else {
                    kind = KIND_V3_4BIT
                    bpp = 4
                }
                isGray = resolvedPalName == "GRAY8" || resolvedPalName == "GRAY16"
            }
        }

        if (mode == Mode.PHOTO) {
            val dct = encodeDct(argb, width, height, kind, paletteId, palette, isGray, maxStreamBytes)
            if (dct != null) {
                val stream = dct.second
                val hdr = unpackHeader(stream)
                return EncodedResult(
                    packets = MeshPicPackets.splitPackets(stream, maxPackets = clampedPkts),
                    stream = stream,
                    modeName = "DCT_DITHER",
                    paletteName = resolvedPalName,
                    colors = palette.size,
                    encW = hdr?.encW ?: width,
                    encH = hdr?.encH ?: height,
                    origW = width,
                    origH = height,
                )
            }
        }

        // Binary search largest sharp resolution that fits inside maxStreamBytes
        var lo = 0.05
        var hi = 1.0
        var bestSharp: ByteArray? = null
        var bestPixels = -1
        for (step in 0 until 9) {
            val mid = if (step == 0) 1.0 else (lo + hi) * 0.5
            val ew = (width * mid).roundToInt().coerceIn(4, width.coerceAtLeast(4))
            val eh = (height * mid).roundToInt().coerceIn(4, height.coerceAtLeast(4))
            val scaled = if (ew == width && eh == height) argb else resizeArgb(argb, width, height, ew, eh)
            val idx = MeshPicPalettes.quantize(scaled, ew, eh, palette, dither = false)
            val attempt = encodeExactAtRes(idx, ew, eh, width, height, kind, bpp, paletteId, palette, maxStreamBytes)
            if (attempt != null) {
                val px = ew * eh
                if (px > bestPixels) {
                    bestPixels = px
                    bestSharp = attempt
                }
                if (step == 0) break
                lo = mid
            } else {
                hi = mid
            }
        }

        val finalStream =
            if (mode == Mode.AUTO && (bestSharp == null || bestPixels < 48 * 48)) {
                val dct = encodeDct(argb, width, height, kind, paletteId, palette, isGray, maxStreamBytes)
                dct?.second ?: bestSharp
            } else {
                bestSharp
            }
                ?: run {
                    val tiny = resizeArgb(argb, width, height, 8, 8)
                    val idx = MeshPicPalettes.quantize(tiny, 8, 8, palette, dither = false)
                    val h = packHeader(kind, ENGINE_RAW, 0, paletteId, palette, 8, 8, width, height)
                    h + encodeRaw(idx, bpp).second
                }

        val hdr = unpackHeader(finalStream)
        val engineName =
            when (hdr?.engine) {
                ENGINE_RAW -> "RAW"
                ENGINE_RLE -> "RLE_GR"
                ENGINE_DCT -> "DCT_DITHER"
                else -> "RAW"
            }
        return EncodedResult(
            packets = MeshPicPackets.splitPackets(finalStream, maxPackets = clampedPkts),
            stream = finalStream,
            modeName = engineName,
            paletteName = resolvedPalName,
            colors = palette.size,
            encW = hdr?.encW ?: width,
            encH = hdr?.encH ?: height,
            origW = width,
            origH = height,
        )
    }

    fun decodeStream(stream: ByteArray): MeshPicImage? {
        val hdr = unpackHeader(stream) ?: return null
        val payload = stream.copyOfRange(hdr.payloadOffset, stream.size)
        val indices =
            when (hdr.engine) {
                ENGINE_RAW -> decodeRaw(payload, hdr.submode, hdr.bpp, hdr.encW, hdr.encH)
                ENGINE_RLE -> decodeRle(payload, hdr.submode, hdr.bpp, hdr.encW, hdr.encH)
                ENGINE_DCT -> decodeDct(hdr, payload)
                else -> return null
            }

        val w = if (hdr.engine == ENGINE_DCT) hdr.origW else hdr.encW
        val h = if (hdr.engine == ENGINE_DCT) hdr.origH else hdr.encH
        val argb = IntArray(w * h) { i -> hdr.palette[indices[i].coerceIn(0, hdr.palette.lastIndex)] }
        val finalArgb =
            if (hdr.engine != ENGINE_DCT && (hdr.encW != hdr.origW || hdr.encH != hdr.origH)) {
                resizeArgb(argb, hdr.encW, hdr.encH, hdr.origW, hdr.origH)
            } else {
                argb
            }
        val modeName =
            when (hdr.engine) {
                ENGINE_RAW -> "RAW"
                ENGINE_RLE -> "RLE_GR"
                ENGINE_DCT -> "DCT_DITHER"
                else -> "RAW"
            }
        return MeshPicImage(
            width = hdr.origW,
            height = hdr.origH,
            paletteName = hdr.paletteName,
            colors = hdr.palette.size,
            modeName = modeName,
            argb = finalArgb,
        )
    }

    fun decodePackets(packets: List<ByteArray>): MeshPicImage? =
        MeshPicPackets.reassemblePackets(packets)?.let { decodeStream(it) }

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

    private fun resizeArgbBilinear(src: IntArray, sw: Int, sh: Int, dw: Int, dh: Int): IntArray {
        val dst = IntArray(dw * dh)
        val xScale = (sw - 1).coerceAtLeast(0).toFloat() / (dw - 1).coerceAtLeast(1)
        val yScale = (sh - 1).coerceAtLeast(0).toFloat() / (dh - 1).coerceAtLeast(1)
        for (y in 0 until dh) {
            val sy = y * yScale
            val y0 = sy.toInt().coerceIn(0, sh - 1)
            val y1 = (y0 + 1).coerceAtMost(sh - 1)
            val fy = sy - y0
            for (x in 0 until dw) {
                val sx = x * xScale
                val x0 = sx.toInt().coerceIn(0, sw - 1)
                val x1 = (x0 + 1).coerceAtMost(sw - 1)
                val fx = sx - x0

                val c00 = src[y0 * sw + x0]
                val c10 = src[y0 * sw + x1]
                val c01 = src[y1 * sw + x0]
                val c11 = src[y1 * sw + x1]

                val r =
                    bilerp(
                        (c00 ushr 16) and 0xFF,
                        (c10 ushr 16) and 0xFF,
                        (c01 ushr 16) and 0xFF,
                        (c11 ushr 16) and 0xFF,
                        fx,
                        fy,
                    )
                val g =
                    bilerp(
                        (c00 ushr 8) and 0xFF,
                        (c10 ushr 8) and 0xFF,
                        (c01 ushr 8) and 0xFF,
                        (c11 ushr 8) and 0xFF,
                        fx,
                        fy,
                    )
                val b = bilerp(c00 and 0xFF, c10 and 0xFF, c01 and 0xFF, c11 and 0xFF, fx, fy)
                dst[y * dw + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return dst
    }

    private fun bilerp(c00: Int, c10: Int, c01: Int, c11: Int, fx: Float, fy: Float): Int {
        val top = c00 + (c10 - c00) * fx
        val bot = c01 + (c11 - c01) * fx
        return (top + (bot - top) * fy).roundToInt().coerceIn(0, 255)
    }
}
