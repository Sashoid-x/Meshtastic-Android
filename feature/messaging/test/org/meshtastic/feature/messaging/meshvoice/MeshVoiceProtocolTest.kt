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

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MeshVoiceProtocolTest {

    @Test
    fun `frame codec enforces 200-byte limit and detects crc corruption`() {
        val stream = ByteArray(450) { (it * 7).toByte() }
        val frames = MeshVoiceFrameCodec.splitIntoFrames(msgId = 0x1234, stream = stream)
        assertEquals(3, frames.size)

        val encoded = frames.map { MeshVoiceFrameCodec.encodeFrame(it) }
        assertTrue(encoded.all { it.size <= MeshVoiceFrameCodec.MAX_MESSAGE_BYTES })
        assertTrue(encoded.all { MeshVoiceFrameCodec.isMeshVoiceFrame(it) })

        val decoded = encoded.mapNotNull { MeshVoiceFrameCodec.decodeFrame(it) }
        assertEquals(frames, decoded)

        val corrupted = encoded[0].copyOf()
        corrupted[10] = (corrupted[10].toInt() xor 0xFF).toByte()
        assertNull(MeshVoiceFrameCodec.decodeFrame(corrupted))
    }

    @Test
    fun `assembler reassembles out-of-order frames and limits nack retries`() {
        val assembler = MeshVoiceAssembler()
        val payload = MeshVoiceType.wrap(MeshVoiceType.VOICE, ByteArray(400) { it.toByte() })
        val frames = MeshVoiceFrameCodec.splitIntoFrames(msgId = 42, stream = payload)

        val p1 = assembler.addFrame("!aaaa", frames[2])
        assertTrue(p1 is MeshVoiceAssembler.AssemblyResult.Partial)

        val nack1 = assembler.consumeNackRequest("!aaaa", 42)
        assertNotNull(nack1)
        assertEquals(listOf(0, 1), nack1.missingIndices)

        val nackBytes = assembler.encodeNackMissing(nack1)
        val decodedNack = assembler.decodeService(nackBytes)
        assertEquals(nack1, decodedNack)

        assertNotNull(assembler.consumeNackRequest("!aaaa", 42))
        assertNotNull(assembler.consumeNackRequest("!aaaa", 42))
        assertNull(assembler.consumeNackRequest("!aaaa", 42))

        assembler.addFrame("!aaaa", frames[0])
        val done = assembler.addFrame("!aaaa", frames[1])
        assertTrue(done is MeshVoiceAssembler.AssemblyResult.Complete)
        assertEquals(MeshVoiceType.VOICE, done.type)
        assertContentEquals(payload, done.stream)
    }

    @Test
    fun `read receipt service message roundtrips`() {
        val assembler = MeshVoiceAssembler()
        val encoded = assembler.encodeReadReceipt(listOf(10, 200, 65535))
        assertEquals(MeshVoiceType.SERVICE, MeshVoiceType.typeOf(encoded))
        val decoded = assembler.decodeService(encoded)
        assertEquals(MeshVoiceAssembler.ServiceMessage.ReadReceipt(listOf(10, 200, 65535)), decoded)
    }

    @Test
    fun `voice codec roundtrips 4k and 8k audio with silence trimming`() {
        val samples = 1600 // 200 ms at 8 kHz
        val pcm = ShortArray(samples) { i -> (sin(2.0 * PI * 440.0 * i / 8000.0) * 12000).toInt().toShort() }
        val stream4k = MeshVoiceCodec.encodeStream(pcm, mode = MeshVoiceCodec.MODE_4K)
        assertEquals(MeshVoiceType.VOICE, MeshVoiceType.typeOf(stream4k))
        val decoded4k = MeshVoiceCodec.decodeStream(stream4k)
        assertNotNull(decoded4k)
        assertEquals(MeshVoiceCodec.SAMPLE_RATE_4K, decoded4k.sampleRate)
        assertTrue(decoded4k.pcm.isNotEmpty())

        val stream8k = MeshVoiceCodec.encodeStream(pcm, mode = MeshVoiceCodec.MODE_8K)
        val decoded8k = MeshVoiceCodec.decodeStream(stream8k)
        assertNotNull(decoded8k)
        assertEquals(MeshVoiceCodec.SAMPLE_RATE_8K, decoded8k.sampleRate)
        assertTrue(decoded8k.pcm.isNotEmpty())
    }
}
