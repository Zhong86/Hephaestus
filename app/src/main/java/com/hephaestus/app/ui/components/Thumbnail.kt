package com.hephaestus.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.os.Build
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import com.hephaestus.app.data.FileCategory
import com.hephaestus.app.data.FileEntry
import com.hephaestus.app.ui.theme.LocalCategoryColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext

/** Square previews of photos and videos, kept in memory only. */
private object Thumbnails {
    /** Wide enough for a grid tile on most phones. */
    private const val EDGE = 320

    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 5).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    /** A few at a time, so fast scrolling can't fill the memory with half-decoded files. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val decoding = Dispatchers.IO.limitedParallelism(3)

    private fun key(file: FileEntry) = "${file.path}:${file.modified}"

    fun cached(file: FileEntry): Bitmap? = cache.get(key(file))

    /** Null when the phone can't read the file. Tiles scrolled away before their turn are never decoded. */
    suspend fun load(file: FileEntry): Bitmap? = cached(file) ?: withContext(decoding) {
        try {
            val source = if (file.category == FileCategory.VIDEO) videoFrame(file.path) else photo(file.path)
            source?.let { ThumbnailUtils.extractThumbnail(it, EDGE, EDGE) }?.also { cache.put(key(file), it) }
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    private fun photo(path: String): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, options)
        val shortSide = minOf(options.outWidth, options.outHeight)
        if (shortSide <= 0) return null
        var sample = 1
        while (shortSide / (sample * 2) >= EDGE) sample *= 2
        options.inJustDecodeBounds = false
        options.inSampleSize = sample
        return BitmapFactory.decodeFile(path, options)?.let { rotated(it, path) }
    }

    private fun videoFrame(path: String): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                // Fits the frame inside this box, so a 16:9 video still covers the square tile.
                retriever.getScaledFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, EDGE * 2, EDGE * 2)
            } else {
                retriever.getFrameAtTime(-1)
            }
        } finally {
            retriever.release()
        }
    }
}

/** A photo or video cropped to a square. Shows the category icon until it loads, or if it can't. */
@Composable
fun Thumbnail(file: FileEntry, iconSize: Dp, modifier: Modifier = Modifier) {
    var bitmap by remember(file.path, file.modified) { mutableStateOf(Thumbnails.cached(file)) }
    LaunchedEffect(file.path, file.modified) {
        if (bitmap == null) bitmap = Thumbnails.load(file)
    }
    val color = LocalCategoryColors.current[file.category]
    Box(modifier.background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        val loaded = bitmap
        if (loaded != null) {
            val image = remember(loaded) { loaded.asImageBitmap() }
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(file.category.icon, contentDescription = null, tint = color, modifier = Modifier.size(iconSize))
        }
    }
}
