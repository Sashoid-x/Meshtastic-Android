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

/**
 * Reassembles incoming [ZxFrame] fragments into complete MeshVoice streams (image, voice, or service), and encodes/decodes
 * the two service messages kept from MeshVoice §2.7:
 * - [ZxMediaType.SERVICE_READ_RECEIPT] (`read receipt`)
 * - [ZxMediaType.SERVICE_NACK_MISSING] (`missing parts request`, max 3 retries)
 */
@Suppress("MagicNumber", "ReturnCount")
class ZxMediaAssembler {
    companion object {
        const val MAX_NACK_RETRIES: Int = 3
    }

    sealed interface AssemblyResult {
        data class Partial(val sender: String, val msgId: Int, val received: Int, val total: Int) : AssemblyResult

        data class Complete(val sender: String, val msgId: Int, val type: Int, val stream: ByteArray) : AssemblyResult {
            override fun equals(other: Any?): Boolean {
                if (this === other) return true
                if (other !is Complete) return false
                return sender == other.sender &&
                    msgId == other.msgId &&
                    type == other.type &&
                    stream.contentEquals(other.stream)
            }

            override fun hashCode(): Int {
                var result = sender.hashCode()
                result = 31 * result + msgId
                result = 31 * result + type
                result = 31 * result + stream.contentHashCode()
                return result
            }
        }
    }

    sealed interface ServiceMessage {
        data class ReadReceipt(val messageIds: List<Int>) : ServiceMessage

        data class NackMissing(val msgId: Int, val partCount: Int, val missingIndices: List<Int>) : ServiceMessage
    }

    private data class Key(val sender: String, val msgId: Int)

    private class Buffer(val partCount: Int) {
        val parts = arrayOfNulls<ByteArray>(partCount)
        var receivedCount = 0
        var nackRetries = 0
    }

    private val buffers = mutableMapOf<Key, Buffer>()

    /** Adds a decoded [frame] from [sender]. Returns [AssemblyResult.Complete] when every fragment has arrived. */
    fun addFrame(sender: String, frame: ZxFrame): AssemblyResult {
        val key = Key(sender, frame.msgId)
        val buffer = buffers.getOrPut(key) { Buffer(frame.partCount) }
        if (buffer.partCount != frame.partCount || frame.partIndex !in buffer.parts.indices) {
            return AssemblyResult.Partial(sender, frame.msgId, buffer.receivedCount, buffer.partCount)
        }
        if (buffer.parts[frame.partIndex] == null) {
            buffer.parts[frame.partIndex] = frame.payload
            buffer.receivedCount++
        }
        if (buffer.receivedCount < buffer.partCount) {
            return AssemblyResult.Partial(sender, frame.msgId, buffer.receivedCount, buffer.partCount)
        }

        buffers.remove(key)
        val totalBytes = buffer.parts.sumOf { it?.size ?: 0 }
        val stream = ByteArray(totalBytes)
        var offset = 0
        for (part in buffer.parts) {
            if (part != null) {
                part.copyInto(stream, destinationOffset = offset)
                offset += part.size
            }
        }
        val type = ZxMediaType.typeOf(stream) ?: -1
        return AssemblyResult.Complete(sender = sender, msgId = frame.msgId, type = type, stream = stream)
    }

    /** Returns missing part indices for an in-progress transfer, or `null` if complete/exhausted retries. */
    fun consumeNackRequest(sender: String, msgId: Int): ServiceMessage.NackMissing? {
        val buffer = buffers[Key(sender, msgId)] ?: return null
        if (buffer.nackRetries >= MAX_NACK_RETRIES) return null
        val missing = buffer.parts.indices.filter { buffer.parts[it] == null }
        if (missing.isEmpty()) return null
        buffer.nackRetries++
        return ServiceMessage.NackMissing(msgId = msgId, partCount = buffer.partCount, missingIndices = missing)
    }

    fun clearSender(sender: String) {
        buffers.keys.removeAll { it.sender == sender }
    }

    /** Encodes a `READ_RECEIPT` service stream (up to 16 message IDs). */
    fun encodeReadReceipt(messageIds: List<Int>): ByteArray {
        val ids = messageIds.take(16)
        require(ids.isNotEmpty()) { "At least one message ID required" }
        val writer = ZxBitWriter()
        writer.writeBits(ZxMediaType.SERVICE_READ_RECEIPT, 3)
        writer.writeBits(ids.size - 1, 4)
        for (id in ids) {
            writer.writeBits(id and 0xFFFF, 16)
        }
        return ZxMediaType.wrap(ZxMediaType.SERVICE, writer.toByteArray())
    }

    /** Encodes a `NACK_MISSING` service stream listing missing fragment indices. */
    fun encodeNackMissing(nack: ServiceMessage.NackMissing): ByteArray {
        val writer = ZxBitWriter()
        writer.writeBits(ZxMediaType.SERVICE_NACK_MISSING, 3)
        writer.writeBits(nack.msgId and 0xFFFF, 16)
        writer.writeBits((nack.partCount - 1).coerceIn(0, 254), 8)
        val missingSet = nack.missingIndices.toSet()
        for (i in 0 until nack.partCount) {
            writer.writeBit(if (i in missingSet) 1 else 0)
        }
        return ZxMediaType.wrap(ZxMediaType.SERVICE, writer.toByteArray())
    }

    /** Decodes a MeshVoice service stream (type = [ZxMediaType.SERVICE]). */
    fun decodeService(stream: ByteArray): ServiceMessage? {
        if (ZxMediaType.typeOf(stream) != ZxMediaType.SERVICE) return null
        val body = ZxMediaType.unwrapBody(stream)
        if (body.isEmpty()) return null
        val reader = ZxBitReader(body)
        return when (reader.readBits(3)) {
            ZxMediaType.SERVICE_READ_RECEIPT -> {
                val count = reader.readBits(4) + 1
                val ids = List(count) { reader.readBits(16) }
                if (reader.isOverrun) null else ServiceMessage.ReadReceipt(ids)
            }

            ZxMediaType.SERVICE_NACK_MISSING -> {
                val msgId = reader.readBits(16)
                val partCount = reader.readBits(8) + 1
                val missing = mutableListOf<Int>()
                for (i in 0 until partCount) {
                    if (reader.readBit() == 1) missing.add(i)
                }
                if (reader.isOverrun) null else ServiceMessage.NackMissing(msgId, partCount, missing)
            }

            else -> null
        }
    }
}
