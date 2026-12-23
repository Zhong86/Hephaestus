package com.hephaestus.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.exifinterface.media.ExifInterface
import com.hephaestus.app.data.compress.CompressionItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.Image

/**
 * Original vs compressed copy. "Fit" shows the whole photo; "Zoom" shows the same
 * centre crop of both at full resolution, where compression artefacts are visible.
 */
@Composable
fun CompareDialog(item: CompressionItem, onDismiss: () -> Unit) {
    var zoom by remember { mutableStateOf(false) }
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
                    listOf("Fit", "Zoom").forEachIndexed { index, label ->
                        SegmentedButton(
                            selected = zoom == (index == 1),
                            onClick = { zoom = index == 1 },
                            shape = SegmentedButtonDefaults.itemShape(index, 2),
                        ) { Text(label) }
                    }
                }
                Preview("Original · ${formatSize(item.originalSize)}", item.originalPath, zoom)
                Preview("Compressed · ${formatSize(item.copySize)}", item.copyPath, zoom)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
            }
        }
    }
}

@Composable
private fun Preview(label: String, path: String, zoom: Boolean) {
    val bitmap by produceState<Bitmap?>(null, path, zoom) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { if (zoom) centreCrop(path) else fitted(path) }.getOrNull() }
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

private fun fitted(path: String): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= PREVIEW_EDGE) sample *= 2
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

private fun rotated(bitmap: Bitmap, path: String): Bitmap {
    val degrees = runCatching { ExifInterface(path).rotationDegrees }.getOrDefault(0)
    if (degrees == 0) return bitmap
    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}
