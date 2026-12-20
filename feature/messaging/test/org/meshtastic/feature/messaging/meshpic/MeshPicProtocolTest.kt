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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MeshPicProtocolTest {
    private fun makeGradient(w: Int, h: Int): IntArray =
        IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            val r = (x * 255) / (w - 1).coerceAtLeast(1)
            val g = (y * 255) / (h - 1).coerceAtLeast(1)
            val b = ((x + y) * 255) / (w + h - 2).coerceAtLeast(1)
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

    @Test
    fun `packet split and out of order reassembly preserve stream`() {
        val stream = ByteArray(500) { (it * 31 + 7).toByte() }
        val packets = MeshPicPackets.splitPackets(stream, maxPackets = 4)
        assertEquals(3, packets.size)
        packets.forEach { pkt ->
            assertTrue(pkt.size <= MeshPicPackets.MAX_BYTES)
            assertTrue(MeshPicPackets.isMeshPicPacket(pkt))
        }

        val reversed = packets.reversed()
        val reassembled = MeshPicPackets.reassemblePackets(reversed)
        assertNotNull(reassembled)
        assertTrue(stream.contentEquals(reassembled))
    }

    @Test
    fun `encode and decode across palettes and modes fit within packet budget`() {
        val w = 48
        val h = 36
        val argb = makeGradient(w, h)
        val palettes = listOf("AUTO", "MONO1", "GRAY8", "AUTO8", "VGA16", "PICO16", "AUTO16")

        for (pal in palettes) {
            for (mode in MeshPicCodec.Mode.entries) {
                val res = MeshPicCodec.encode(argb, w, h, paletteName = pal, maxPackets = 4, mode = mode)
                assertTrue(res.packets.size in 1..4, "palette=$pal mode=$mode packets=${res.packets.size}")
                res.packets.forEach { assertTrue(it.size <= MeshPicPackets.MAX_BYTES) }

                val decoded = MeshPicCodec.decodePackets(res.packets.reversed())
                assertNotNull(decoded, "decode failed for palette=$pal mode=$mode")
                assertEquals(w, decoded.width)
                assertEquals(h, decoded.height)
                assertEquals(w * h, decoded.argb.size)
            }
        }
    }
}
