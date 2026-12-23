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

import org.meshtastic.core.ui.sound.MeshVoiceNativeCodec2

/**
 * MeshVoice voice codec using native **Codec2** (`700C` = 28 bits/40 ms, `1300` = 52 bits/40 ms) via
 * [MeshVoiceNativeCodec2], with per-bit previous-frame adaptive arithmetic coding via [MeshVoiceBin], matching the
 * upstream reference bit-for-bit.
 *
 * Stream body format (after leading [MeshVoiceType.VOICE] byte): `[mode: 1][numFrames: 11][arith-coded Codec2 frame
 * bits...]`
 *
 * On non-Android platforms where `libzxc2.so` is unavailable, falls back to a pure-Kotlin IMA-ADPCM stream so JVM unit
 * tests and desktop builds continue to work.
 */
@Suppress("MagicNumber", "ReturnCount", "TooManyFunctions")
object MeshVoiceCodec {
    /** Codec2 700C (28 bits per 40 ms frame, ~700 bps). Matches MeshVoice `MODE_700C`. */
    const val MODE_4K: Int = 0
    const val MODE_700C: Int = 0

    /** Codec2 1300 (52 bits per 40 ms frame, ~1300 bps). Matches MeshVoice `MODE_1300`. */
    const val MODE_8K: Int = 1
    const val MODE_1300: Int = 1

    const val SAMPLE_RATE_4K: Int = 4000
    const val SAMPLE_RATE_8K: Int = 8000
    const val MAX_FRAMES: Int = 2047

    private val CODEC2_MODE = intArrayOf(8, 4) // 8 = 700C, 4 = 1300
    private val CODEC2_BITS = intArrayOf(28, 52)
    private val CODEC2_BYTES = intArrayOf(4, 7)

    private const val FRAME_MS = 40
    private const val SILENCE_FRAME_SAMPLES = 160 // 20 ms at 8 kHz

    private val INDEX_TABLE = intArrayOf(-1, -1, -1, -1, 2, 4, 6, 8, -1, -1, -1, -1, 2, 4, 6, 8)
    private val STEP_TABLE =
        intArrayOf(
            7,
            8,
            9,
            10,
            11,
            12,
            13,
            14,
            16,
            17,
            19,
            21,
            23,
            25,
            28,
            31,
            34,
            37,
            41,
            45,
            50,
            55,
            60,
            66,
            73,
            80,
            88,
            97,
            107,
            118,
            130,
            143,
            157,
            173,
            190,
            209,
            230,
            253,
            279,
            307,
            337,
            371,
            408,
            449,
            494,
            544,
            598,
            658,
            724,
            796,
            876,
            963,
            1060,
            1166,
            1282,
            1411,
            1552,
            1707,
            1878,
            2066,
            2272,
            2499,
            2749,
            3024,
            3327,
            3660,
            4026,
            4428,
            4871,
            5358,
            5894,
            6484,
            7132,
            7845,
            8630,
            9493,
            10442,
            11487,
            12635,
            13899,
            15289,
            16818,
            18500,
            20350,
            22385,
            24623,
            27086,
            29794,
            32767,
        )

    data class MeshVoiceMessage(val mode: Int, val sampleRate: Int, val pcm: ShortArray) {
        val durationSeconds: Float
            get() = pcm.size.toFloat() / sampleRate.coerceAtLeast(1)

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is MeshVoiceMessage) return false
            return mode == other.mode && sampleRate == other.sampleRate && pcm.contentEquals(other.pcm)
        }

        override fun hashCode(): Int {
            var result = mode
            result = 31 * result + sampleRate
            result = 31 * result + pcm.contentHashCode()
            return result
        }
    }

    /** Trims leading/trailing silence and shortens internal pauses > 400 ms to 200 ms (8 kHz 16-bit PCM). */
    fun trimSilence(pcm: ShortArray): ShortArray {
        val numFrames = pcm.size / SILENCE_FRAME_SAMPLES
        if (numFrames < 3) return pcm
        val energies = DoubleArray(numFrames)
        var maxEnergy = 1.0
        for (i in 0 until numFrames) {
            var sum = 0.0
            val base = i * SILENCE_FRAME_SAMPLES
            for (j in 0 until SILENCE_FRAME_SAMPLES) {
                val v = pcm[base + j].toDouble()
                sum += v * v
            }
            val e = sum / SILENCE_FRAME_SAMPLES
            energies[i] = e
            if (e > maxEnergy) maxEnergy = e
        }
        val threshold = maxEnergy * 0.008
        var first = 0
        while (first < numFrames && energies[first] < threshold) first++
        var last = numFrames - 1
        while (last > first && energies[last] < threshold) last--
        if (first >= last) return pcm.copyOf(minOf(pcm.size, SILENCE_FRAME_SAMPLES * 2))

        val padStart = (first - 2).coerceAtLeast(0)
        val padEnd = (last + 2).coerceAtMost(numFrames - 1)
        val out = ArrayList<Short>((padEnd - padStart + 1) * SILENCE_FRAME_SAMPLES)
        var silentRun = 0
        for (i in padStart..padEnd) {
            if (energies[i] < threshold) {
                silentRun++
                if (silentRun <= 10) {
                    val base = i * SILENCE_FRAME_SAMPLES
                    for (j in 0 until SILENCE_FRAME_SAMPLES) out.add(pcm[base + j])
                }
            } else {
                silentRun = 0
                val base = i * SILENCE_FRAME_SAMPLES
                for (j in 0 until SILENCE_FRAME_SAMPLES) out.add(pcm[base + j])
            }
        }
        return out.toShortArray()
    }

    /** Encodes 8 kHz 16-bit PCM into a MeshVoice Codec2 voice body (without leading type byte). */
    fun encodeVoiceBody(pcm8kHz: ShortArray, mode: Int = MODE_700C, trim: Boolean = true): ByteArray {
        val m = mode.coerceIn(0, 1)
        val cleaned = if (trim) trimSilence(pcm8kHz) else pcm8kHz

        if (MeshVoiceNativeCodec2.isAvailable) {
            val rawFrames = MeshVoiceNativeCodec2.encode(CODEC2_MODE[m], cleaned)
            if (rawFrames != null && rawFrames.isNotEmpty()) {
                return encodeCodec2Frames(m, rawFrames)
            }
        }
        return encodeAdpcmFallback(cleaned, m)
    }

    /** Decodes a MeshVoice voice body (without leading type byte) back into 8 kHz PCM audio. */
    fun decodeVoiceBody(body: ByteArray): MeshVoiceMessage? {
        if (body.size < 2) return null

        if (MeshVoiceNativeCodec2.isAvailable) {
            val decoded = decodeCodec2Frames(body)
            if (decoded != null) {
                val (m, frames) = decoded
                val pcm = MeshVoiceNativeCodec2.decode(CODEC2_MODE[m], frames)
                if (pcm != null && pcm.isNotEmpty()) {
                    return MeshVoiceMessage(mode = m, sampleRate = SAMPLE_RATE_8K, pcm = pcm)
                }
            }
            return null
        }
        return decodeAdpcmFallback(body)
    }

    /** Convenience wrapper returning a full typed stream (type byte + body). */
    fun encodeStream(pcm8kHz: ShortArray, mode: Int = MODE_700C): ByteArray =
        MeshVoiceType.wrap(MeshVoiceType.VOICE, encodeVoiceBody(pcm8kHz, mode))

    /** Convenience decoder from a full typed stream. */
    fun decodeStream(stream: ByteArray): MeshVoiceMessage? {
        if (MeshVoiceType.typeOf(stream) != MeshVoiceType.VOICE) return null
        return decodeVoiceBody(MeshVoiceType.unwrapBody(stream))
    }

    /** Arithmetic-codes concatenated raw Codec2 frames identically to MeshVoice `MeshVoice.encode`. */
    private fun encodeCodec2Frames(mode: Int, rawFrames: ByteArray): ByteArray {
        val nb = CODEC2_BITS[mode]
        val bpf = CODEC2_BYTES[mode]
        val numFrames = (rawFrames.size / bpf).coerceIn(0, MAX_FRAMES)

        val encoder = MeshVoiceArithEncoder()
        encoder.writeRawBits(mode and 1, 1)
        encoder.writeRawBits(numFrames, 11)

        val bins = Array(nb) { arrayOf(MeshVoiceBin(), MeshVoiceBin()) }
        var prevFrame = ByteArray(bpf)

        for (k in 0 until numFrames) {
            val frame = rawFrames.copyOfRange(k * bpf, (k + 1) * bpf)
            for (i in 0 until nb) {
                val bit = getBit(frame, i)
                val prevBit = getBit(prevFrame, i)
                bins[i][prevBit].encode(encoder, bit)
            }
            prevFrame = frame
        }
        return encoder.finish()
    }

    /** Arithmetic-decodes concatenated raw Codec2 frames identically to MeshVoice `MeshVoice.decode`. */
    private fun decodeCodec2Frames(body: ByteArray): Pair<Int, ByteArray>? {
        val decoder = MeshVoiceArithDecoder(body)
        val mode = decoder.readRawBits(1).coerceIn(0, 1)
        val numFrames = decoder.readRawBits(11)
        if (numFrames !in 1..MAX_FRAMES) return null

        val nb = CODEC2_BITS[mode]
        val bpf = CODEC2_BYTES[mode]
        val bins = Array(nb) { arrayOf(MeshVoiceBin(), MeshVoiceBin()) }
        var prevFrame = ByteArray(bpf)
        val out = ByteArray(numFrames * bpf)

        for (k in 0 until numFrames) {
            val frame = ByteArray(bpf)
            for (i in 0 until nb) {
                val prevBit = getBit(prevFrame, i)
                val bit = bins[i][prevBit].decode(decoder)
                if (bit == 1) {
                    frame[i ushr 3] = (frame[i ushr 3].toInt() or (0x80 ushr (i and 7))).toByte()
                }
            }
            frame.copyInto(out, destinationOffset = k * bpf)
            prevFrame = frame
            if (decoder.isOverrun) return null
        }
        return mode to out
    }

    // ─── Non-Android Fallback (JVM tests / desktop / web) ────────────────────

    private fun encodeAdpcmFallback(cleaned: ShortArray, mode: Int): ByteArray {
        val samples = if (mode == MODE_4K) downsample2x(cleaned) else cleaned
        val samplesPerFrame = if (mode == MODE_4K) 160 else 320
        val bytesPerFrame = samplesPerFrame / 2
        val numFrames = ((samples.size + samplesPerFrame - 1) / samplesPerFrame).coerceIn(0, MAX_FRAMES)

        val encoder = MeshVoiceArithEncoder()
        encoder.writeRawBits(mode and 1, 1)
        encoder.writeRawBits(numFrames, 11)

        var predictor = 0
        var stepIndex = 0
        val bitsPerFrame = bytesPerFrame * 8
        val bins = Array(bitsPerFrame) { arrayOf(MeshVoiceBin(), MeshVoiceBin()) }
        var prevFrame = ByteArray(bytesPerFrame)

        for (k in 0 until numFrames) {
            val frame = ByteArray(bytesPerFrame)
            val base = k * samplesPerFrame
            for (b in 0 until bytesPerFrame) {
                val s0 = samples.getOrElse(base + b * 2) { 0 }.toInt()
                val s1 = samples.getOrElse(base + b * 2 + 1) { 0 }.toInt()
                val n0 = encodeAdpcmSample(s0, predictor, stepIndex)
                predictor = n0.predictor
                stepIndex = n0.stepIndex
                val n1 = encodeAdpcmSample(s1, predictor, stepIndex)
                predictor = n1.predictor
                stepIndex = n1.stepIndex
                frame[b] = (((n0.code and 0x0F) shl 4) or (n1.code and 0x0F)).toByte()
            }
            for (i in 0 until bitsPerFrame) {
                val bit = getBit(frame, i)
                val prevBit = getBit(prevFrame, i)
                bins[i][prevBit].encode(encoder, bit)
            }
            prevFrame = frame
        }
        return encoder.finish()
    }

    private fun decodeAdpcmFallback(body: ByteArray): MeshVoiceMessage? {
        val decoder = MeshVoiceArithDecoder(body)
        val mode = decoder.readRawBits(1)
        val numFrames = decoder.readRawBits(11)
        if (numFrames > MAX_FRAMES) return null

        val sampleRate = if (mode == MODE_4K) SAMPLE_RATE_4K else SAMPLE_RATE_8K
        val samplesPerFrame = (sampleRate * FRAME_MS) / 1000
        val bytesPerFrame = samplesPerFrame / 2
        val bitsPerFrame = bytesPerFrame * 8

        val bins = Array(bitsPerFrame) { arrayOf(MeshVoiceBin(), MeshVoiceBin()) }
        var prevFrame = ByteArray(bytesPerFrame)
        val pcm = ShortArray(numFrames * samplesPerFrame)
        var predictor = 0
        var stepIndex = 0
        var outIdx = 0

        for (k in 0 until numFrames) {
            val frame = ByteArray(bytesPerFrame)
            for (i in 0 until bitsPerFrame) {
                val prevBit = getBit(prevFrame, i)
                val bit = bins[i][prevBit].decode(decoder)
                if (bit == 1) {
                    frame[i ushr 3] = (frame[i ushr 3].toInt() or (0x80 ushr (i and 7))).toByte()
                }
            }
            for (b in 0 until bytesPerFrame) {
                val packed = frame[b].toInt() and 0xFF
                val d0 = decodeAdpcmSample((packed ushr 4) and 0x0F, predictor, stepIndex)
                predictor = d0.predictor
                stepIndex = d0.stepIndex
                pcm[outIdx++] = predictor.toShort()

                val d1 = decodeAdpcmSample(packed and 0x0F, predictor, stepIndex)
                predictor = d1.predictor
                stepIndex = d1.stepIndex
                pcm[outIdx++] = predictor.toShort()
            }
            prevFrame = frame
            if (decoder.isOverrun) return null
        }

        return MeshVoiceMessage(mode = mode, sampleRate = sampleRate, pcm = pcm)
    }

    private fun getBit(data: ByteArray, index: Int): Int = (data[index ushr 3].toInt() shr (7 - (index and 7))) and 1

    private fun downsample2x(pcm: ShortArray): ShortArray {
        val outSize = pcm.size / 2
        return ShortArray(outSize) { i -> ((pcm[i * 2].toInt() + pcm[i * 2 + 1].toInt()) / 2).toShort() }
    }

    private data class AdpcmState(val code: Int, val predictor: Int, val stepIndex: Int)

    private fun encodeAdpcmSample(sample: Int, prevPredictor: Int, prevIndex: Int): AdpcmState {
        var step = STEP_TABLE[prevIndex]
        var diff = sample - prevPredictor
        var code = 0
        if (diff < 0) {
            code = 8
            diff = -diff
        }
        var vpdiff = step shr 3
        if (diff >= step) {
            code = code or 4
            diff -= step
            vpdiff += step
        }
        step = step shr 1
        if (diff >= step) {
            code = code or 2
            diff -= step
            vpdiff += step
        }
        step = step shr 1
        if (diff >= step) {
            code = code or 1
            vpdiff += step
        }
        val predictor =
            (if ((code and 8) != 0) prevPredictor - vpdiff else prevPredictor + vpdiff).coerceIn(-32768, 32767)
        val index = (prevIndex + INDEX_TABLE[code]).coerceIn(0, STEP_TABLE.lastIndex)
        return AdpcmState(code, predictor, index)
    }

    private fun decodeAdpcmSample(code: Int, prevPredictor: Int, prevIndex: Int): AdpcmState {
        val step = STEP_TABLE[prevIndex]
        var vpdiff = step shr 3
        if ((code and 4) != 0) vpdiff += step
        if ((code and 2) != 0) vpdiff += step shr 1
        if ((code and 1) != 0) vpdiff += step shr 2
        val predictor =
            (if ((code and 8) != 0) prevPredictor - vpdiff else prevPredictor + vpdiff).coerceIn(-32768, 32767)
        val index = (prevIndex + INDEX_TABLE[code]).coerceIn(0, STEP_TABLE.lastIndex)
        return AdpcmState(code, predictor, index)
    }
}
