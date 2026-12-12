package dev.ragnarok.fenrir.module

import androidx.annotation.Keep

object FileUtils {
    private external fun getThreadsCountNative(): Int
    private external fun listDirRecursiveNative(dir: String, listener: ListDirRecursive)
    private external fun listDirRecursiveNativePointer(dir: String, pointer: Long)
    private external fun flacTagStripNative(flacFile: String): Boolean
    private external fun mpegTagStripNative(mpegFile: String): Boolean
    private external fun mp4TagStripNative(mp4File: String): Boolean
    private external fun mpegTagModifyNative(
        mpegFile: String,
        coverFile: String?,
        coverMimeType: String?,
        title: String?,
        artist: String?,
        albumTitle: String?,
        ifGenre: String?,
        comment: String?
    ): Boolean

    private external fun flacTagModifyNative(
        flacFile: String,
        coverFile: String?,
        coverMimeType: String?,
        title: String?,
        artist: String?,
        albumTitle: String?,
        ifGenre: String?,
        comment: String?
    ): Boolean

    private external fun mp4TagModifyNative(
        mp4File: String,
        coverFile: String?,
        title: String?,
        artist: String?,
        albumTitle: String?,
        ifGenre: String?,
        comment: String?
    ): Boolean

    fun flacTagStrip(flacFile: String): Boolean {
        return flacTagStripNative(flacFile)
    }

    fun mpegTagStrip(mpegFile: String): Boolean {
        return mpegTagStripNative(mpegFile)
    }

    fun mp4TagStrip(mp4File: String): Boolean {
        return mp4TagStripNative(mp4File)
    }

    fun flacTagModify(
        flacFile: String,
        coverFile: String?,
        coverMimeType: String?,
        title: String?,
        artist: String?,
        albumTitle: String?,
        ifGenre: String?,
        comment: String?
    ): Boolean {
        return flacTagModifyNative(
            flacFile,
            coverFile,
            coverMimeType,
            title,
            artist,
            albumTitle,
            ifGenre,
            comment
        )
    }

    fun mpegTagModify(
        mpegFile: String,
        coverFile: String?,
        coverMimeType: String?,
        title: String?,
        artist: String?,
        albumTitle: String?,
        ifGenre: String?,
        comment: String?
    ): Boolean {
        return mpegTagModifyNative(
            mpegFile,
            coverFile,
            coverMimeType,
            title,
            artist,
            albumTitle,
            ifGenre,
            comment
        )
    }

    fun mp4TagModify(
        mp4File: String,
        coverFile: String?,
        title: String?,
        artist: String?,
        albumTitle: String?,
        ifGenre: String?,
        comment: String?
    ): Boolean {
        return mp4TagModifyNative(
            mp4File,
            coverFile,
            title,
            artist,
            albumTitle,
            ifGenre,
            comment
        )
    }

    fun listDirRecursive(dir: String, listener: ListDirRecursive) {
        return listDirRecursiveNative(dir, listener)
    }

    fun listDirRecursive(dir: String, pointer: Long) {
        return listDirRecursiveNativePointer(dir, pointer)
    }

    val threadsCount: Int
        get() = getThreadsCountNative()

    @Keep
    interface ListDirRecursive {
        fun onEntry(file: String)
    }
}