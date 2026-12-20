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

/**
 * MeshPic v3 packet framing (port of `codec_v3.py`):
 * - Byte 0: `[magic = 0b11 (2b)][pkt_idx (3b, 0..7)][total_m1 (3b, 0..7)]`
 * - Byte 1..2: 16-bit big-endian `stream_id` (`crc32(stream) & 0xFFFF`)
 * - Payload: up to 197 bytes (`MAX_BYTES = 200`, `HEADER_BYTES = 3`)
 * - Up to 8 packets per image, reassembled in any order.
 */
@Suppress("MagicNumber", "ReturnCount")
object MeshPicPackets {
    const val MAX_BYTES: Int = 200
    const val HEADER_BYTES: Int = 3
    const val PAYLOAD_CAP: Int = MAX_BYTES - HEADER_BYTES // 197
    const val MAX_PACKETS: Int = 8
    const val MAGIC: Int = 0b11

    data class PacketHeader(val index: Int, val total: Int, val streamId: Int)

    fun isMeshPicPacket(data: ByteArray): Boolean =
        data.size in HEADER_BYTES..MAX_BYTES && ((data[0].toInt() ushr 6) and 0x3) == MAGIC

    fun parseHeader(data: ByteArray): PacketHeader? {
        if (!isMeshPicPacket(data)) return null
        val b0 = data[0].toInt() and 0xFF
        val idx = (b0 ushr 3) and 0x7
        val total = (b0 and 0x7) + 1
        if (total !in 1..MAX_PACKETS || idx >= total) return null
        val sid = ((data[1].toInt() and 0xFF) shl 8) or (data[2].toInt() and 0xFF)
        return PacketHeader(index = idx, total = total, streamId = sid)
    }

    /** Standard IEEE 802.3 CRC-32 matching Python `zlib.crc32`. */
    fun crc32(data: ByteArray): Int {
        var crc = 0xFFFFFFFF.toInt()
        for (b in data) {
            crc = crc xor (b.toInt() and 0xFF)
            repeat(8) {
                crc =
                    if ((crc and 1) != 0) {
                        (crc ushr 1) xor 0xEDB88320.toInt()
                    } else {
                        crc ushr 1
                    }
            }
        }
        return crc xor 0xFFFFFFFF.toInt()
    }

    fun splitPackets(
        stream: ByteArray,
        maxBytes: Int = MAX_BYTES,
        maxPackets: Int = MAX_PACKETS,
    ): List<ByteArray> {
        require(maxPackets in 1..MAX_PACKETS) { "maxPackets must be in 1..$MAX_PACKETS" }
        val payloadCap = maxBytes - HEADER_BYTES
        require(payloadCap > 0) { "maxBytes too small for MeshPic v3 header" }

        val totalPkts = if (stream.isEmpty()) 1 else (stream.size + payloadCap - 1) / payloadCap
        require(totalPkts <= maxPackets) {
            "MeshPic stream of ${stream.size} B requires $totalPkts packets > $maxPackets"
        }

        val sid16 = crc32(stream) and 0xFFFF
        val sidHi = ((sid16 ushr 8) and 0xFF).toByte()
        val sidLo = (sid16 and 0xFF).toByte()

        return List(totalPkts) { idx ->
            val start = idx * payloadCap
            val end = minOf(start + payloadCap, stream.size)
            val chunkLen = (end - start).coerceAtLeast(0)
            val out = ByteArray(HEADER_BYTES + chunkLen)
            out[0] = ((MAGIC shl 6) or ((idx and 0x7) shl 3) or ((totalPkts - 1) and 0x7)).toByte()
            out[1] = sidHi
            out[2] = sidLo
            if (chunkLen > 0) {
                stream.copyInto(out, destinationOffset = HEADER_BYTES, startIndex = start, endIndex = end)
            }
            out
        }
    }

    /** Reassembles 1..8 MeshPic v3 packets received in any order. Returns `null` if incomplete or mismatched. */
    fun reassemblePackets(packets: List<ByteArray>): ByteArray? {
        if (packets.isEmpty()) return null
        val byIndex = HashMap<Int, ByteArray>()
        var expectedTotal = -1
        var expectedSid = -1

        for (pkt in packets) {
            val hdr = parseHeader(pkt) ?: return null
            if (expectedTotal == -1) {
                expectedTotal = hdr.total
                expectedSid = hdr.streamId
            } else if (hdr.total != expectedTotal || hdr.streamId != expectedSid) {
                return null
            }
            if (!byIndex.containsKey(hdr.index)) {
                byIndex[hdr.index] = pkt.copyOfRange(HEADER_BYTES, pkt.size)
            }
        }
        if (expectedTotal <= 0 || byIndex.size != expectedTotal) return null

        val totalLen = (0 until expectedTotal).sumOf { byIndex[it]?.size ?: return null }
        val out = ByteArray(totalLen)
        var offset = 0
        for (i in 0 until expectedTotal) {
            val chunk = byIndex[i] ?: return null
            chunk.copyInto(out, destinationOffset = offset)
            offset += chunk.size
        }
        return out
    }
}
