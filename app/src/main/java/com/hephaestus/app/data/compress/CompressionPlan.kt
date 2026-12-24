package com.hephaestus.app.data.compress

import android.content.Context
import com.hephaestus.app.data.FileCategory
import com.hephaestus.app.data.FileEntry
import java.io.File

enum class CompressionPreset(
    val label: String,
    val imageDescription: String,
    val videoDescription: String,
    val maxImageEdge: Int?,
    val imageQuality: Int,
    /** Longest allowed short side, so 1080 means 1080p in either orientation. */
    val maxVideoShortSide: Int?,
    val videoBitrateFactor: Double,
) {
    LIGHT("Light", "Full resolution, high quality", "Full resolution, about 70% of the bitrate", null, 85, null, 0.7),
    BALANCED("Balanced", "Up to 3000 px, good quality", "Up to 1080p, about half the bitrate", 3000, 80, 1080, 0.5),
    MAX("Max", "Up to 2000 px, smallest files", "Up to 720p, smallest files", 2000, 70, 720, 0.3),
}

/** What compressing one file would do; [skipReason] set means it won't be compressed. */
interface CompressionPlan {
    val file: FileEntry
    val extension: String
    val estimatedBytes: Long
    val skipReason: String?
    /** Short description of the output, e.g. "1920 × 1080 · H.265". */
    val summary: String

    /** Writes the compressed copy to [dest], reporting progress from 0 to 1. Throws on failure. */
    suspend fun compress(context: Context, dest: File, onProgress: (Float) -> Unit)
}

/** A file that will be left alone, and why. */
class SkippedPlan(override val file: FileEntry, override val skipReason: String) : CompressionPlan {
    override val extension = file.name.substringAfterLast('.', "").lowercase()
    override val estimatedBytes = file.size
    override val summary = ""

    override suspend fun compress(context: Context, dest: File, onProgress: (Float) -> Unit) =
        error("Nothing to compress")
}

/** Picks the right compressor for a file. */
object Compressors {
    /** Don't bother unless the copy is expected to be at least 10% smaller. */
    const val WORTH_IT = 0.9

    fun isSupported(file: FileEntry): Boolean =
        ImageCompressor.isSupported(file) || VideoCompressor.isSupported(file)

    fun plan(file: FileEntry, preset: CompressionPreset): CompressionPlan = when {
        ImageCompressor.isSupported(file) -> ImageCompressor.plan(file, preset)
        VideoCompressor.isSupported(file) -> VideoCompressor.plan(file, preset)
        file.category == FileCategory.IMAGE || file.category == FileCategory.VIDEO ->
            SkippedPlan(file, "Format not supported")
        else -> SkippedPlan(file, "Only images and videos can be compressed")
    }
}
