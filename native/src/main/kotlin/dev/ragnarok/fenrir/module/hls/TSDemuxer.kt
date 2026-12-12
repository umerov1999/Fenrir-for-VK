package dev.ragnarok.fenrir.module.hls

import dev.ragnarok.fenrir.module.FenrirNative.isNativeLoaded

object TSDemuxer {
    private external fun unpackNative(
        input: String,
        output: String
    ): Int

    private external fun repackAudioFlacNative(
        input: String,
        output: String
    ): Boolean

    fun unpack(input: String, output: String): Int {
        if (!isNativeLoaded) {
            return 0
        }
        return unpackNative(input, output)
    }

    fun repackAudioFlac(input: String, output: String): Boolean {
        return isNativeLoaded && repackAudioFlacNative(input, output)
    }
}