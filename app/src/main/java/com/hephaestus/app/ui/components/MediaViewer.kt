package com.hephaestus.app.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.webkit.MimeTypeMap
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.hephaestus.app.data.FileCategory
import com.hephaestus.app.data.FileEntry
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val FileEntry.isViewable: Boolean
    get() = category == FileCategory.IMAGE || category == FileCategory.VIDEO

/** Full-screen view of a photo or video. Reads the original file in place; nothing is copied. */
@Composable
fun MediaViewer(file: FileEntry, onClose: () -> Unit) {
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
            Column(Modifier.safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        Text(file.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                        Text(
                            "${formatSize(file.size)} · ${formatDate(file.modified)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f),
                        )
                    }
                    IconButton(onClick = { openElsewhere(context, file) }) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "Open in another app")
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (file.category == FileCategory.VIDEO) VideoPlayer(file.path) else ZoomableImage(file)
                }
            }
        }
    }
}

private sealed interface ImageState {
    data object Loading : ImageState
    data object Failed : ImageState
    class Loaded(val bitmap: Bitmap) : ImageState
}

/** Pinch to zoom, drag to move, double-tap to zoom in or back out. */
@Composable
private fun ZoomableImage(file: FileEntry) {
    val state by produceState<ImageState>(ImageState.Loading, file.path) {
        value = withContext(Dispatchers.IO) {
            try {
                fitted(file.path, VIEWER_EDGE)?.let(ImageState::Loaded) ?: ImageState.Failed
            } catch (_: Exception) {
                ImageState.Failed
            } catch (_: OutOfMemoryError) {
                ImageState.Failed
            }
        }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    fun moveTo(newScale: Float, newOffset: Offset, size: IntSize) {
        scale = newScale.coerceIn(1f, MAX_ZOOM)
        // Keep the picture from being dragged off the screen.
        val maxX = size.width * (scale - 1) / 2
        val maxY = size.height * (scale - 1) / 2
        offset = Offset(newOffset.x.coerceIn(-maxX, maxX), newOffset.y.coerceIn(-maxY, maxY))
    }

    when (val image = state) {
        ImageState.Loading -> CircularProgressIndicator(color = Color.White)
        ImageState.Failed -> CantShow()
        is ImageState.Loaded -> Image(
            image.bitmap.asImageBitmap(),
            contentDescription = file.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ -> moveTo(scale * zoom, offset + pan, size) }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { moveTo(if (scale > 1f) 1f else DOUBLE_TAP_ZOOM, Offset.Zero, size) })
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}

/** Not stretched to full size: VideoView keeps the video's shape only when it may choose its own. */
@Composable
private fun VideoPlayer(path: String) {
    var failed by remember(path) { mutableStateOf(false) }
    if (failed) {
        CantShow()
        return
    }
    AndroidView(
        factory = { context ->
            VideoView(context).apply {
                // Without this the video is drawn behind the dialog's window.
                setZOrderOnTop(true)
                setMediaController(MediaController(context).also { it.setAnchorView(this) })
                setOnErrorListener { _, _, _ ->
                    failed = true
                    true
                }
                setVideoPath(path)
                start()
            }
        },
        onRelease = { it.stopPlayback() },
    )
}

@Composable
private fun CantShow() {
    Text(
        "This phone can't show this file here. Try opening it in another app.",
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(32.dp),
    )
}

/** Hands the other app a read-only link to the original file, not a copy of it. */
private fun openElsewhere(context: Context, file: FileEntry) {
    val extension = file.name.substringAfterLast('.', "").lowercase()
    val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
        ?: if (file.category == FileCategory.VIDEO) "video/*" else "image/*"
    try {
        val link = FileProvider.getUriForFile(context, "${context.packageName}.files", File(file.path))
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(link, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(view, null))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app can open this file", Toast.LENGTH_SHORT).show()
    } catch (_: IllegalArgumentException) {
        Toast.makeText(context, "This file can't be shared with other apps", Toast.LENGTH_SHORT).show()
    }
}

private const val VIEWER_EDGE = 1600
private const val MAX_ZOOM = 6f
private const val DOUBLE_TAP_ZOOM = 2.5f
