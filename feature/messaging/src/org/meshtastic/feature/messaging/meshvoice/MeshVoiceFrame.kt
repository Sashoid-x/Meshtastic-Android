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
 * Binary framing adapted from MeshVoice (https://github.com/Pochinit/MeshVoice) to fit within Meshtastic's 200-byte
 * payload limit per packet (`PortNum.PRIVATE_APP`).
 *
 * Wire format (`8 + payload.size <= 200` bytes):
 * - `[0..1]`: magic `'Z'`, `'X'` (`0x5A`, `0x58`)
 * - `[2]`: version (high nibble = `1`) | capability flags (low nibble)
 * - `[3..4]`: message id (`uint16` big-endian)
 * - `[5]`: part index (`0..partCount-1`)
 * - `[6]`: part count (`1..255`)
 * - `[7..n-2]`: payload (`0..192` bytes)
 * - `[n-1]`: CRC-8 (`x^8 + x^2 + x + 1`, poly `0x07`, init `0`) over bytes `[0..n-2]`
 */
@Suppress("MagicNumber", "ReturnCount")
object MeshVoiceFrameCodec {
    const val MAGIC_0: Byte = 0x5A // 'Z'
    const val MAGIC_1: Byte = 0x58 // 'X'
    const val PROTOCOL_VERSION: Int = 1

    /** Sender capability bit: handles service `READ_RECEIPT` and `NACK_MISSING_PARTS` messages. */
    const val CAP_SERVICE: Int = 0x02

    const val MAX_MESSAGE_BYTES: Int = 200
    const val HEADER_BYTES: Int = 7
    const val CRC_BYTES: Int = 1
    const val OVERHEAD_BYTES: Int = HEADER_BYTES + CRC_BYTES
    const val MAX_PAYLOAD_BYTES: Int = MAX_MESSAGE_BYTES - OVERHEAD_BYTES // 192
    const val MAX_PARTS: Int = 255

    /** Checks whether [bytes] begins with the MeshVoice frame magic and has at least header + CRC. */
    fun isMeshVoiceFrame(bytes: ByteArray): Boolean =
        bytes.size >= OVERHEAD_BYTES && bytes.size <= MAX_MESSAGE_BYTES && bytes[0] == MAGIC_0 && bytes[1] == MAGIC_1

    /** Computes CRC-8 with polynomial `0x07` and initial value `0` (matching the MeshVoice reference codec). */
    fun crc8(data: ByteArray, length: Int = data.size): Int {
        var crc = 0
        for (i in 0 until length) {
            crc = crc xor (data[i].toInt() and 0xFF)
            repeat(8) {
                crc =
                    if ((crc and 0x80) != 0) {
                        ((crc shl 1) xor 0x07) and 0xFF
                    } else {
                        (crc shl 1) and 0xFF
                    }
            }
        }
        return crc
    }

    /** Encodes a single frame. Throws if [payload] exceeds [MAX_PAYLOAD_BYTES] or part indices are invalid. */
    fun encodeFrame(frame: MeshVoiceFrame): ByteArray {
        require(frame.payload.size <= MAX_PAYLOAD_BYTES) {
            "ZX frame payload too large: ${frame.payload.size} > $MAX_PAYLOAD_BYTES"
        }
        require(frame.partCount in 1..MAX_PARTS) { "Invalid partCount: ${frame.partCount}" }
        require(frame.partIndex in 0 until frame.partCount) {
            "Invalid partIndex: ${frame.partIndex} for partCount ${frame.partCount}"
        }

        val out = ByteArray(OVERHEAD_BYTES + frame.payload.size)
        out[0] = MAGIC_0
        out[1] = MAGIC_1
        out[2] = (((PROTOCOL_VERSION and 0x0F) shl 4) or (frame.flags and 0x0F)).toByte()
        out[3] = ((frame.msgId ushr 8) and 0xFF).toByte()
        out[4] = (frame.msgId and 0xFF).toByte()
        out[5] = (frame.partIndex and 0xFF).toByte()
        out[6] = (frame.partCount and 0xFF).toByte()
        frame.payload.copyInto(out, destinationOffset = HEADER_BYTES)
        out[out.lastIndex] = crc8(out, out.size - 1).toByte()
        return out
    }

    /** Decodes and CRC-checks a single frame. Returns `null` if invalid, unknown version, or CRC mismatch. */
    fun decodeFrame(bytes: ByteArray): MeshVoiceFrame? {
        if (!isMeshVoiceFrame(bytes)) return null
        val expectedCrc = bytes[bytes.lastIndex].toInt() and 0xFF
        val actualCrc = crc8(bytes, bytes.size - 1)
        if (expectedCrc != actualCrc) return null

        val verFlags = bytes[2].toInt() and 0xFF
        val version = verFlags ushr 4
        if (version != PROTOCOL_VERSION) return null
        val flags = verFlags and 0x0F
        val msgId = ((bytes[3].toInt() and 0xFF) shl 8) or (bytes[4].toInt() and 0xFF)
        val partIndex = bytes[5].toInt() and 0xFF
        val partCount = bytes[6].toInt() and 0xFF
        if (partCount !in 1..MAX_PARTS || partIndex !in 0 until partCount) return null

        val payload = bytes.copyOfRange(HEADER_BYTES, bytes.size - 1)
        return MeshVoiceFrame(
            msgId = msgId,
            partIndex = partIndex,
            partCount = partCount,
            flags = flags,
            payload = payload,
        )
    }

    /** Splits a complete stream into [MeshVoiceFrame]s of at most [maxPayloadBytes] bytes each. */
    fun splitIntoFrames(
        msgId: Int,
        stream: ByteArray,
        flags: Int = CAP_SERVICE,
        maxPayloadBytes: Int = MAX_PAYLOAD_BYTES,
    ): List<MeshVoiceFrame> {
        require(maxPayloadBytes in 1..MAX_PAYLOAD_BYTES) { "Invalid maxPayloadBytes: $maxPayloadBytes" }
        val partCount = if (stream.isEmpty()) 1 else (stream.size + maxPayloadBytes - 1) / maxPayloadBytes
        require(partCount <= MAX_PARTS) { "Stream requires $partCount parts, max is $MAX_PARTS" }
        return List(partCount) { idx ->
            val start = idx * maxPayloadBytes
            val end = minOf(start + maxPayloadBytes, stream.size)
            MeshVoiceFrame(
                msgId = msgId and 0xFFFF,
                partIndex = idx,
                partCount = partCount,
                flags = flags,
                payload = if (start < end) stream.copyOfRange(start, end) else ByteArray(0),
            )
        }
    }
}

/** A single Meshtastic-sized MeshVoice media or service frame. */
data class MeshVoiceFrame(
    val msgId: Int,
    val partIndex: Int,
    val partCount: Int,
    val flags: Int = MeshVoiceFrameCodec.CAP_SERVICE,
    val payload: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MeshVoiceFrame) return false
        return msgId == other.msgId &&
            partIndex == other.partIndex &&
            partCount == other.partCount &&
            flags == other.flags &&
            payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int {
        var result = msgId
        result = 31 * result + partIndex
        result = 31 * result + partCount
        result = 31 * result + flags
        result = 31 * result + payload.contentHashCode()
        return result
    }
}

/** Stream-level message types (preserving MeshVoice type numbers; only voice and service are kept). */
@Suppress("MagicNumber")
object MeshVoiceType {
    const val VOICE: Int = 3
    const val SERVICE: Int = 6

    const val SERVICE_READ_RECEIPT: Int = 0
    const val SERVICE_NACK_MISSING: Int = 1

    /** Checks if a reassembled stream begins with a valid MeshVoice media header (`type` byte). */
    fun typeOf(stream: ByteArray): Int? = stream.firstOrNull()?.let { it.toInt() and 0x07 }

    /** Wraps a typed payload with a leading 1-byte stream type tag. */
    fun wrap(type: Int, body: ByteArray): ByteArray {
        val out = ByteArray(1 + body.size)
        out[0] = (type and 0x07).toByte()
        body.copyInto(out, destinationOffset = 1)
        return out
    }

    /** Strips the leading type tag from a wrapped stream. */
    fun unwrapBody(stream: ByteArray): ByteArray =
        if (stream.size <= 1) ByteArray(0) else stream.copyOfRange(1, stream.size)
}
