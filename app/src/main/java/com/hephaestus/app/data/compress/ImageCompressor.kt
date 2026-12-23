package com.hephaestus.app.data.compress

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.hephaestus.app.data.FileCategory
import com.hephaestus.app.data.FileEntry
import java.io.File
import java.io.RandomAccessFile

enum class CompressionPreset(val label: String, val description: String, val maxEdge: Int?, val quality: Int) {
    LIGHT("Light", "Full resolution, high quality", null, 85),
    BALANCED("Balanced", "Up to 3000 px, good quality", 3000, 80),
    MAX("Max", "Up to 2000 px, smallest files", 2000, 70),
}

/** What compressing one image would do; [skipReason] set means it won't be compressed. */
class ImagePlan(
    val file: FileEntry,
    val outWidth: Int,
    val outHeight: Int,
    val format: Bitmap.CompressFormat?,
    val extension: String,
    val estimatedBytes: Long,
    val skipReason: String?,
)

/**
 * Re-encodes photos. Opaque images become JPEG (WebP stays WebP); images with
 * transparency stay PNG and only shrink by resizing. EXIF metadata (dates, location,
 * camera, orientation) is copied to the new file and its modified time is kept.
 */
object ImageCompressor {
    private val supported = setOf("jpg", "jpeg", "png", "webp", "bmp")

    fun isSupported(file: FileEntry): Boolean =
        file.category == FileCategory.IMAGE && file.name.substringAfterLast('.', "").lowercase() in supported

    fun plan(file: FileEntry, preset: CompressionPreset): ImagePlan {
        val ext = file.name.substringAfterLast('.', "").lowercase()
        fun skip(reason: String) = ImagePlan(file, 0, 0, null, ext, file.size, reason)
        if (ext !in supported) return skip("Format not supported")

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val (width, height) = bounds.outWidth to bounds.outHeight
        if (width <= 0 || height <= 0) return skip("Can't read this image")

        val scale = preset.maxEdge?.let { minOf(1f, it.toFloat() / maxOf(width, height)) } ?: 1f
        val outWidth = maxOf(1, (width * scale).toInt())
        val outHeight = maxOf(1, (height * scale).toInt())
        val outPixels = outWidth.toLong() * outHeight

        val transparent = ext == "png" && pngHasAlpha(file.path)
        if (transparent && scale == 1f) return skip("Transparent PNG only shrinks when resized (try Max)")
        val (format, outExt, estimate) = when {
            transparent ->
                // Lossless: only resizing helps, roughly in proportion to pixel count.
                Triple(Bitmap.CompressFormat.PNG, "png", (file.size * scale * scale).toLong())
            ext == "webp" ->
                Triple(webpFormat(), "webp", (outPixels * bitsPerPixel(preset.quality) * WEBP_FACTOR / 8).toLong())
            else ->
                Triple(Bitmap.CompressFormat.JPEG, "jpg", (outPixels * bitsPerPixel(preset.quality) / 8).toLong())
        }
        if (estimate > file.size * WORTH_IT) return ImagePlan(file, outWidth, outHeight, null, outExt, file.size, "Already small")
        return ImagePlan(file, outWidth, outHeight, format, outExt, estimate, null)
    }

    /** Writes the compressed copy to [dest]. Throws on failure. */
    fun compress(plan: ImagePlan, preset: CompressionPreset, dest: File) {
        val format = checkNotNull(plan.format) { "Nothing to compress" }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(plan.file.path, bounds)

        // Decode at the smallest power-of-two size that is still >= the target, then scale exactly.
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= plan.outWidth && bounds.outHeight / (sample * 2) >= plan.outHeight) sample *= 2
        val decoded = BitmapFactory.decodeFile(plan.file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: error("Can't decode image")
        val bitmap = if (decoded.width != plan.outWidth || decoded.height != plan.outHeight) {
            Bitmap.createScaledBitmap(decoded, plan.outWidth, plan.outHeight, true).also { decoded.recycle() }
        } else {
            decoded
        }
        try {
            dest.outputStream().buffered().use { out ->
                check(bitmap.compress(format, preset.quality, out)) { "Couldn't encode image" }
            }
        } finally {
            bitmap.recycle()
        }
        copyMetadata(plan.file.path, dest, plan.outWidth, plan.outHeight)
        dest.setLastModified(plan.file.modified)
    }

    private fun copyMetadata(sourcePath: String, dest: File, width: Int, height: Int) {
        val source = runCatching { ExifInterface(sourcePath) }.getOrNull() ?: return
        runCatching {
            val target = ExifInterface(dest.path)
            for (tag in EXIF_TAGS) source.getAttribute(tag)?.let { target.setAttribute(tag, it) }
            target.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, width.toString())
            target.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, height.toString())
            target.saveAttributes()
        }
    }

    /** PNG colour types 4 and 6 carry an alpha channel; byte 25 of the file is the colour type. */
    private fun pngHasAlpha(path: String): Boolean = runCatching {
        RandomAccessFile(path, "r").use { raf ->
            raf.seek(25)
            raf.read().let { it == 4 || it == 6 }
        }
    }.getOrDefault(true)

    @Suppress("DEPRECATION")
    private fun webpFormat(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP

    /** Typical JPEG bits per pixel for camera photos at a given quality. */
    private fun bitsPerPixel(quality: Int): Double = when {
        quality >= 85 -> 2.2
        quality >= 80 -> 1.8
        else -> 1.3
    }

    private const val WEBP_FACTOR = 0.7
    /** Don't bother unless the copy is expected to be at least 10% smaller. */
    private const val WORTH_IT = 0.9

    private val EXIF_TAGS = listOf(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME,
        ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        ExifInterface.TAG_GPS_IMG_DIRECTION,
        ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_LENS_MAKE,
        ExifInterface.TAG_LENS_MODEL,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
        ExifInterface.TAG_METERING_MODE,
        ExifInterface.TAG_IMAGE_DESCRIPTION,
        ExifInterface.TAG_USER_COMMENT,
        ExifInterface.TAG_ARTIST,
        ExifInterface.TAG_COPYRIGHT,
    )
}
