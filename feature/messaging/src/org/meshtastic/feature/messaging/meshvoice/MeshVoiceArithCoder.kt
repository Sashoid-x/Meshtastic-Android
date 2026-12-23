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
package org.meshtastic.feature.messaging.meshvoice

/**
 * Deterministic 32-bit integer arithmetic coder (Witten-Neal-Cleary scheme) ported from the upstream MeshVoice codec.
 * Pure Kotlin with zero floating-point operations so all KMP targets produce bit-identical output.
 */
@Suppress("MagicNumber", "ReturnCount")
internal class MeshVoiceBitWriter {
    private var buf = ByteArray(256)
    var bitLength: Int = 0
        private set

    fun writeBit(bit: Int) {
        val byteIdx = bitLength ushr 3
        if (byteIdx >= buf.size) {
            buf = buf.copyOf(buf.size * 2)
        }
        if (bit != 0) {
            buf[byteIdx] = (buf[byteIdx].toInt() or (0x80 ushr (bitLength and 7))).toByte()
        }
        bitLength++
    }

    fun writeBits(value: Int, count: Int) {
        for (i in count - 1 downTo 0) {
            writeBit((value ushr i) and 1)
        }
    }

    fun toByteArray(): ByteArray {
        val byteLen = (bitLength + 7) ushr 3
        return buf.copyOf(byteLen)
    }
}

@Suppress("MagicNumber")
internal class MeshVoiceBitReader(private val data: ByteArray, private val bitLimit: Int = data.size * 8) {
    var bitPos: Int = 0
        private set

    val isOverrun: Boolean
        get() = bitPos > bitLimit + 32

    fun readBit(): Int {
        if (bitPos >= bitLimit) {
            bitPos++
            return 0
        }
        val byteIdx = bitPos ushr 3
        val bit = (data[byteIdx].toInt() ushr (7 - (bitPos and 7))) and 1
        bitPos++
        return bit
    }

    fun readBits(count: Int): Int {
        var value = 0
        repeat(count) {
            value = (value shl 1) or readBit()
        }
        return value
    }
}

/** Adaptive binary probability context matching the upstream MeshVoice arithmetic coder. */
@Suppress("MagicNumber")
internal class MeshVoiceBin(private var c0: Int = 1, private var c1: Int = 1) {
    fun p0(): Int {
        val p = ((4096L * c0) / (c0 + c1)).toInt()
        return p.coerceIn(16, 4080)
    }

    fun update(bit: Int) {
        if (bit == 0) c0 += 2 else c1 += 2
        if (c0 + c1 > 120) {
            c0 = (c0 + 1) ushr 1
            c1 = (c1 + 1) ushr 1
        }
    }

    fun encode(enc: MeshVoiceArithEncoder, bit: Int) {
        val p = p0()
        if (bit == 0) enc.encode(0, p, 4096) else enc.encode(p, 4096, 4096)
        update(bit)
    }

    fun decode(dec: MeshVoiceArithDecoder): Int {
        val p = p0()
        val bit = if (dec.target(4096) < p) 0 else 1
        if (bit == 0) dec.consume(0, p, 4096) else dec.consume(p, 4096, 4096)
        update(bit)
        return bit
    }
}

@Suppress("MagicNumber")
internal class MeshVoiceArithEncoder {
    private val out = MeshVoiceBitWriter()
    private var lo: Long = 0L
    private var hi: Long = 0xFFFFFFFFL
    private var pending: Int = 0

    fun encode(cumLo: Int, cumHi: Int, total: Int) {
        val range = hi - lo + 1L
        hi = lo + (range * cumHi) / total - 1L
        lo += (range * cumLo) / total
        while (true) {
            when {
                hi < 0x80000000L -> {
                    emit(0)
                    lo = (lo shl 1) and 0xFFFFFFFFL
                    hi = ((hi shl 1) or 1L) and 0xFFFFFFFFL
                }

                lo >= 0x80000000L -> {
                    emit(1)
                    lo = ((lo - 0x80000000L) shl 1) and 0xFFFFFFFFL
                    hi = (((hi - 0x80000000L) shl 1) or 1L) and 0xFFFFFFFFL
                }

                lo >= 0x40000000L && hi < 0xC0000000L -> {
                    pending++
                    lo = ((lo - 0x40000000L) shl 1) and 0xFFFFFFFFL
                    hi = (((hi - 0x40000000L) shl 1) or 1L) and 0xFFFFFFFFL
                }

                else -> break
            }
        }
    }

    fun writeRawBits(value: Int, count: Int) {
        for (i in count - 1 downTo 0) {
            val bit = (value ushr i) and 1
            if (bit == 0) encode(0, 1, 2) else encode(1, 2, 2)
        }
    }

    fun finish(): ByteArray {
        pending++
        if (lo < 0x40000000L) emit(0) else emit(1)
        return out.toByteArray()
    }

    private fun emit(bit: Int) {
        out.writeBit(bit)
        val opp = bit xor 1
        while (pending > 0) {
            out.writeBit(opp)
            pending--
        }
    }
}

@Suppress("MagicNumber")
internal class MeshVoiceArithDecoder(data: ByteArray) {
    private val reader = MeshVoiceBitReader(data)
    private var lo: Long = 0L
    private var hi: Long = 0xFFFFFFFFL
    private var code: Long = 0L

    init {
        repeat(32) {
            code = ((code shl 1) or reader.readBit().toLong()) and 0xFFFFFFFFL
        }
    }

    val isOverrun: Boolean
        get() = reader.isOverrun

    fun target(total: Int): Int {
        val range = hi - lo + 1L
        return (((code - lo + 1L) * total - 1L) / range).toInt().coerceIn(0, total - 1)
    }

    fun consume(cumLo: Int, cumHi: Int, total: Int) {
        val range = hi - lo + 1L
        hi = lo + (range * cumHi) / total - 1L
        lo += (range * cumLo) / total
        while (true) {
            when {
                hi < 0x80000000L -> {
                    lo = (lo shl 1) and 0xFFFFFFFFL
                    hi = ((hi shl 1) or 1L) and 0xFFFFFFFFL
                    code = ((code shl 1) or reader.readBit().toLong()) and 0xFFFFFFFFL
                }

                lo >= 0x80000000L -> {
                    lo = ((lo - 0x80000000L) shl 1) and 0xFFFFFFFFL
                    hi = (((hi - 0x80000000L) shl 1) or 1L) and 0xFFFFFFFFL
                    code = (((code - 0x80000000L) shl 1) or reader.readBit().toLong()) and 0xFFFFFFFFL
                }

                lo >= 0x40000000L && hi < 0xC0000000L -> {
                    lo = ((lo - 0x40000000L) shl 1) and 0xFFFFFFFFL
                    hi = (((hi - 0x40000000L) shl 1) or 1L) and 0xFFFFFFFFL
                    code = (((code - 0x40000000L) shl 1) or reader.readBit().toLong()) and 0xFFFFFFFFL
                }

                else -> break
            }
        }
    }

    fun readRawBits(count: Int): Int {
        var value = 0
        repeat(count) {
            val bit = if (target(2) < 1) 0 else 1
            if (bit == 0) consume(0, 1, 2) else consume(1, 2, 2)
            value = (value shl 1) or bit
        }
        return value
    }
}
