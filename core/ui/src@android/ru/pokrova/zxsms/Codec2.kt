/*
 * Native Codec2 JNI bridge matching libzxc2.so (LGPL 2.1, from ZX-SMS).
 * Package and method names MUST stay `ru.pokrova.zxsms.Codec2.{encode,decode}` to bind JNI symbols.
 */
@file:Suppress("PackageNaming", "TooGenericExceptionCaught")

package ru.pokrova.zxsms

object Codec2 {
    const val MODE_700C: Int = 8
    const val MODE_1300: Int = 4

    val OK: Boolean =
        try {
            System.loadLibrary("zxc2")
            true
        } catch (_: Throwable) {
            false
        }

    /** Encodes 8 kHz 16-bit mono PCM into concatenated Codec2 frames. */
    @JvmStatic external fun encode(mode: Int, pcm: ShortArray): ByteArray

    /** Decodes concatenated Codec2 frames into 8 kHz 16-bit mono PCM. */
    @JvmStatic external fun decode(mode: Int, frames: ByteArray): ShortArray
}
