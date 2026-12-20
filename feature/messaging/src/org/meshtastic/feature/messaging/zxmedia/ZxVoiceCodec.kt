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
 * Pure-Kotlin voice message codec inspired by ZX-SMS `ZxVoice`:
 * 1. Trims leading/trailing silence and shortens pauses longer than 0.4 s down to 0.2 s (ported from `ZxVoice`).
 * 2. Downsamples/encodes frames using IMA-ADPCM (4 bits/sample at 4 kHz or 8 kHz).
 * 3. Entropy-codes every bit of each 40 ms frame using ZX-SMS's per-bit previous-frame adaptive arithmetic coder
 *    ([ZxBin]), requiring zero native libraries so it works across Android, Desktop, iOS, and Web.
 */
@Suppress("MagicNumber", "ReturnCount")
object ZxVoiceCodec {
    const val MODE_4K: Int = 0
    const val MODE_8K: Int = 1

    const val SAMPLE_RATE_4K: Int = 4000
    const val SAMPLE_RATE_8K: Int = 8000
    const val MAX_FRAMES: Int = 2047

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

    /** Decoded voice message ready for playback. */
    data class ZxVoiceMessage(val mode: Int, val sampleRate: Int, val pcm: ShortArray) {
        val durationMs: Int
            get() = if (sampleRate > 0) ((pcm.size * 1000L) / sampleRate).toInt() else 0

        val formattedDuration: String
            get() {
                val totalSeconds = (durationMs + 500) / 1000
                val minutes = totalSeconds / 60
                val seconds = totalSeconds % 60
                return "$minutes:${seconds.toString().padStart(2, '0')}"
            }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is ZxVoiceMessage) return false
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

    /** Encodes 8 kHz 16-bit PCM into a wrapped ZX-SMS voice stream body (without leading type byte). */
    fun encodeVoiceBody(pcm8kHz: ShortArray, mode: Int = MODE_4K, trim: Boolean = true): ByteArray {
        val cleaned = if (trim) trimSilence(pcm8kHz) else pcm8kHz
        val samples = if (mode == MODE_4K) downsample2x(cleaned) else cleaned
        val samplesPerFrame = if (mode == MODE_4K) 160 else 320 // 40 ms
        val bytesPerFrame = samplesPerFrame / 2
        val numFrames = ((samples.size + samplesPerFrame - 1) / samplesPerFrame).coerceIn(0, MAX_FRAMES)

        val encoder = ZxArithEncoder()
        encoder.writeRawBits(mode and 1, 1)
        encoder.writeRawBits(numFrames, 11)

        var predictor = 0
        var stepIndex = 0
        val bitsPerFrame = bytesPerFrame * 8
        val bins = Array(bitsPerFrame) { arrayOf(ZxBin(), ZxBin()) }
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

    /** Decodes a ZX-SMS voice stream body (without leading type byte) back into PCM audio. */
    fun decodeVoiceBody(body: ByteArray): ZxVoiceMessage? {
        if (body.size < 2) return null
        val decoder = ZxArithDecoder(body)
        val mode = decoder.readRawBits(1)
        val numFrames = decoder.readRawBits(11)
        if (numFrames > MAX_FRAMES) return null

        val sampleRate = if (mode == MODE_4K) SAMPLE_RATE_4K else SAMPLE_RATE_8K
        val samplesPerFrame = (sampleRate * FRAME_MS) / 1000
        val bytesPerFrame = samplesPerFrame / 2
        val bitsPerFrame = bytesPerFrame * 8

        val bins = Array(bitsPerFrame) { arrayOf(ZxBin(), ZxBin()) }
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

        return ZxVoiceMessage(mode = mode, sampleRate = sampleRate, pcm = pcm)
    }

    /** Convenience wrapper returning a full typed stream (type byte + body). */
    fun encodeStream(pcm8kHz: ShortArray, mode: Int = MODE_4K): ByteArray =
        ZxMediaType.wrap(ZxMediaType.VOICE, encodeVoiceBody(pcm8kHz, mode))

    /** Convenience decoder from a full typed stream. */
    fun decodeStream(stream: ByteArray): ZxVoiceMessage? {
        if (ZxMediaType.typeOf(stream) != ZxMediaType.VOICE) return null
        return decodeVoiceBody(ZxMediaType.unwrapBody(stream))
    }

    private fun getBit(frame: ByteArray, index: Int): Int = (frame[index ushr 3].toInt() ushr (7 - (index and 7))) and 1

    private fun downsample2x(pcm: ShortArray): ShortArray {
        val outLen = pcm.size / 2
        val out = ShortArray(outLen)
        for (i in 0 until outLen) {
            out[i] = ((pcm[i * 2].toInt() + pcm[i * 2 + 1].toInt()) / 2).toShort()
        }
        return out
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
        var vpdiff = step ushr 3
        if (diff >= step) {
            code = code or 4
            diff -= step
            vpdiff += step
        }
        step = step ushr 1
        if (diff >= step) {
            code = code or 2
            diff -= step
            vpdiff += step
        }
        step = step ushr 1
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
        var vpdiff = step ushr 3
        if ((code and 4) != 0) vpdiff += step
        if ((code and 2) != 0) vpdiff += step ushr 1
        if ((code and 1) != 0) vpdiff += step ushr 2
        val predictor =
            (if ((code and 8) != 0) prevPredictor - vpdiff else prevPredictor + vpdiff).coerceIn(-32768, 32767)
        val index = (prevIndex + INDEX_TABLE[code]).coerceIn(0, STEP_TABLE.lastIndex)
        return AdpcmState(code, predictor, index)
    }
}
