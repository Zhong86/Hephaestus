package com.hephaestus.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.os.Build
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.exifinterface.media.ExifInterface
import com.hephaestus.app.data.FileCategory
import com.hephaestus.app.data.compress.CompressionItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.Image

private enum class CompareMode(val label: String) { FIT("Fit"), ZOOM("Zoom"), PLAY("Play") }

/**
 * Original vs compressed copy. "Fit" shows the whole picture; "Zoom" shows the same
 * centre crop of both at full resolution, where compression artefacts are visible.
 * Videos show the frame from the middle, and can also be played.
 */
@Composable
fun CompareDialog(item: CompressionItem, onDismiss: () -> Unit) {
    val video = item.category == FileCategory.VIDEO
    var mode by remember { mutableStateOf(CompareMode.FIT) }
    val modes = if (video) CompareMode.entries else listOf(CompareMode.FIT, CompareMode.ZOOM)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(item.name, style = MaterialTheme.typography.titleMedium)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = mode == option,
                            onClick = { mode = option },
                            shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                        ) { Text(option.label) }
                    }
                }
                val original = "Original · ${formatSize(item.originalSize)}"
                val compressed = "Compressed · ${formatSize(item.copySize)}"
                if (mode == CompareMode.PLAY) {
                    Player(item, original, compressed)
                } else {
                    Preview(original, item.originalPath, video, mode == CompareMode.ZOOM)
                    Preview(compressed, item.copyPath, video, mode == CompareMode.ZOOM)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
            }
        }
    }
}

/** Plays one version at a time; switching keeps the position so the same moment can be compared. */
@Composable
private fun Player(item: CompressionItem, original: String, compressed: String) {
    var showCopy by remember { mutableStateOf(false) }
    val view = remember { mutableStateOf<VideoView?>(null) }
    fun show(copy: Boolean) {
        val player = view.value ?: return
        val position = player.currentPosition
        showCopy = copy
        player.setVideoPath(if (copy) item.copyPath else item.originalPath)
        player.setOnPreparedListener {
            player.seekTo(position)
            player.start()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AndroidView(
            // Not full width: VideoView keeps the video's shape only when it may choose its size.
            modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(max = 420.dp),
            factory = { context ->
                VideoView(context).apply {
                    // Without this the video is drawn behind the dialog's window.
                    setZOrderOnTop(true)
                    setMediaController(MediaController(context).also { it.setAnchorView(this) })
                    setOnErrorListener { _, _, _ -> true }
                    setVideoPath(item.originalPath)
                    start()
                    view.value = this
                }
            },
            onRelease = { it.stopPlayback() },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !showCopy, onClick = { show(false) }, label = { Text(original) })
            FilterChip(selected = showCopy, onClick = { show(true) }, label = { Text(compressed) })
        }
    }
}

@Composable
private fun Preview(label: String, path: String, video: Boolean, zoom: Boolean) {
    val bitmap by produceState<Bitmap?>(null, path, zoom) {
        value = null
        value = withContext(Dispatchers.IO) { 
            runCatching {
                when {
                    video -> videoFrame(path, zoom)
                    zoom -> centreCrop(path)
                    else -> fitted(path)
                }
            }.getOrNull()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(if (zoom) 1f else 4f / 3f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val image = bitmap
            if (image == null) {
                CircularProgressIndicator()
            } else {
                Image(
                    image.asImageBitmap(),
                    contentDescription = label,
                    contentScale = if (zoom) ContentScale.Crop else ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private const val PREVIEW_EDGE = 1080
private const val CROP_FRACTION = 0.2f

/** Decodes an image upright, scaled down so its longer side is between [edge] and twice that. */
internal fun fitted(path: String, edge: Int = PREVIEW_EDGE): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= edge) sample *= 2
    val bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    return rotated(bitmap, path)
}

/** A centre square (40% of the shorter side) at full resolution: the same region in both files. */
@Suppress("DEPRECATION")
private fun centreCrop(path: String): Bitmap? {
    val decoder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        BitmapRegionDecoder.newInstance(path)
    } else {
        BitmapRegionDecoder.newInstance(path, false)
    } ?: return null
    return try {
        val side = (minOf(decoder.width, decoder.height) * CROP_FRACTION * 2).toInt().coerceAtLeast(1)
        val left = (decoder.width - side) / 2
        val top = (decoder.height - side) / 2
        decoder.decodeRegion(Rect(left, top, left + side, top + side), BitmapFactory.Options())?.let { rotated(it, path) }
    } finally {
        decoder.recycle()
    }
}

/** The frame halfway through; the platform already turns it upright. */
private fun videoFrame(path: String, zoom: Boolean): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(path)
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
        val frame = retriever.getFrameAtTime(durationMs * 500, MediaMetadataRetriever.OPTION_CLOSEST) ?: return null
        if (!zoom) return frame
        val side = (minOf(frame.width, frame.height) * CROP_FRACTION * 2).toInt().coerceAtLeast(1)
        Bitmap.createBitmap(frame, (frame.width - side) / 2, (frame.height - side) / 2, side, side)
    } finally {
        retriever.release()
    }
}

internal fun rotated(bitmap: Bitmap, path: String): Bitmap {
    val degrees = runCatching { ExifInterface(path).rotationDegrees }.getOrDefault(0)
    if (degrees == 0) return bitmap
    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}
