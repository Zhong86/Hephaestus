package com.hephaestus.app.data.compress

import java.io.File
import java.io.RandomAccessFile

/**
 * Reads and rewrites the recording date in an MP4/MOV/3GP file. Android's MP4 writer always
 * stamps "now", which would move compressed videos to the top of the gallery.
 */
object Mp4Dates {
    /** MP4 times count seconds from 1904-01-01. */
    private const val EPOCH_OFFSET = 2_082_844_800L

    /** Recording time in Unix milliseconds, or null if the file doesn't have one. */
    fun read(file: File): Long? = RandomAccessFile(file, "r").use { raf ->
        val mvhd = findMovieHeader(raf) ?: return null
        raf.seek(mvhd)
        val version = raf.readInt() ushr 24
        val seconds = if (version == 1) raf.readLong() else raf.readInt().toLong() and 0xFFFFFFFFL
        // Zero, or anything before 1970, means "not set".
        if (seconds <= EPOCH_OFFSET) null else (seconds - EPOCH_OFFSET) * 1000
    }

    /** Sets the recording time in place; returns false if the file has no movie header. */
    fun write(file: File, unixMillis: Long): Boolean = RandomAccessFile(file, "rw").use { raf ->
        val mvhd = findMovieHeader(raf) ?: return false
        raf.seek(mvhd)
        val version = raf.readInt() ushr 24
        val seconds = unixMillis / 1000 + EPOCH_OFFSET
        // Creation time, then modification time.
        repeat(2) { if (version == 1) raf.writeLong(seconds) else raf.writeInt(seconds.toInt()) }
        true
    }

    /** Offset of the "mvhd" box's contents, found inside the top-level "moov" box. */
    private fun findMovieHeader(raf: RandomAccessFile): Long? {
        val moov = findBox(raf, "moov", 0, raf.length()) ?: return null
        return findBox(raf, "mvhd", moov.first, moov.last + 1)?.first
    }

    private fun findBox(raf: RandomAccessFile, type: String, start: Long, end: Long): LongRange? {
        var position = start
        while (position + 8 <= end) {
            raf.seek(position)
            var size = raf.readInt().toLong() and 0xFFFFFFFFL
            val name = ByteArray(4).also { raf.readFully(it) }.toString(Charsets.ISO_8859_1)
            var header = 8L
            if (size == 1L) {
                if (position + 16 > end) return null
                size = raf.readLong()
                header = 16
            } else if (size == 0L) {
                size = end - position
            }
            if (size < header || size > end - position) return null
            if (name == type) return position + header until position + size
            position += size
        }
        return null
    }
}
