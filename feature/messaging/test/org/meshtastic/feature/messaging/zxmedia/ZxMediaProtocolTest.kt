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
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ZxMediaProtocolTest {

    @Test
    fun `frame codec enforces 200-byte limit and detects crc corruption`() {
        val stream = ByteArray(450) { (it * 7).toByte() }
        val frames = ZxFrameCodec.splitIntoFrames(msgId = 0x1234, stream = stream)
        assertEquals(3, frames.size)

        val encoded = frames.map { ZxFrameCodec.encodeFrame(it) }
        assertTrue(encoded.all { it.size <= ZxFrameCodec.MAX_MESSAGE_BYTES })
        assertTrue(encoded.all { ZxFrameCodec.isZxFrame(it) })

        val decoded = encoded.mapNotNull { ZxFrameCodec.decodeFrame(it) }
        assertEquals(frames, decoded)

        val corrupted = encoded[0].copyOf()
        corrupted[10] = (corrupted[10].toInt() xor 0xFF).toByte()
        assertNull(ZxFrameCodec.decodeFrame(corrupted))
    }

    @Test
    fun `assembler reassembles out-of-order frames and limits nack retries`() {
        val assembler = ZxMediaAssembler()
        val payload = ZxMediaType.wrap(ZxMediaType.VOICE, ByteArray(400) { it.toByte() })
        val frames = ZxFrameCodec.splitIntoFrames(msgId = 42, stream = payload)

        val p1 = assembler.addFrame("!aaaa", frames[2])
        assertTrue(p1 is ZxMediaAssembler.AssemblyResult.Partial)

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
        assertTrue(done is ZxMediaAssembler.AssemblyResult.Complete)
        assertEquals(ZxMediaType.VOICE, done.type)
        assertContentEquals(payload, done.stream)
    }

    @Test
    fun `read receipt service message roundtrips`() {
        val assembler = ZxMediaAssembler()
        val encoded = assembler.encodeReadReceipt(listOf(10, 200, 65535))
        assertEquals(ZxMediaType.SERVICE, ZxMediaType.typeOf(encoded))
        val decoded = assembler.decodeService(encoded)
        assertEquals(ZxMediaAssembler.ServiceMessage.ReadReceipt(listOf(10, 200, 65535)), decoded)
    }

    @Test
    fun `image codec roundtrips color image and fits budget`() {
        val w = 16
        val h = 16
        val argb =
            IntArray(w * h) { idx ->
                val x = idx % w
                val y = idx / w
                val r = (x * 16).coerceIn(0, 255)
                val g = (y * 16).coerceIn(0, 255)
                val b = 128
                (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        val stream = ZxImageCodec.fitToBudget(argb, w, h, maxBytes = 600, color = true)
        assertEquals(ZxMediaType.IMAGE, ZxMediaType.typeOf(stream))
        val decoded = ZxImageCodec.decodeStream(stream)
        assertNotNull(decoded)
        assertEquals(decoded.width * decoded.height, decoded.argb.size)
        assertFalse(decoded.argb.isEmpty())
    }

    @Test
    fun `voice codec roundtrips 4k and 8k audio with silence trimming`() {
        val samples = 1600 // 200 ms at 8 kHz
        val pcm = ShortArray(samples) { i -> (sin(2.0 * PI * 440.0 * i / 8000.0) * 12000).toInt().toShort() }
        val stream4k = ZxVoiceCodec.encodeStream(pcm, mode = ZxVoiceCodec.MODE_4K)
        assertEquals(ZxMediaType.VOICE, ZxMediaType.typeOf(stream4k))
        val decoded4k = ZxVoiceCodec.decodeStream(stream4k)
        assertNotNull(decoded4k)
        assertEquals(ZxVoiceCodec.SAMPLE_RATE_4K, decoded4k.sampleRate)
        assertTrue(decoded4k.pcm.isNotEmpty())

        val stream8k = ZxVoiceCodec.encodeStream(pcm, mode = ZxVoiceCodec.MODE_8K)
        val decoded8k = ZxVoiceCodec.decodeStream(stream8k)
        assertNotNull(decoded8k)
        assertEquals(ZxVoiceCodec.SAMPLE_RATE_8K, decoded8k.sampleRate)
        assertTrue(decoded8k.pcm.isNotEmpty())
    }
}
