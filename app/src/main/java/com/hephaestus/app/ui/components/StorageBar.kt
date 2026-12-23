package com.hephaestus.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class BarSegment(val bytes: Long, val color: Color)

/**
 * Horizontal storage bar. Segments are separated by a 2dp gap so neighbouring
 * warm colours stay distinguishable; the remaining width is the free-space track.
 */
@Composable
fun StorageBar(segments: List<BarSegment>, totalBytes: Long, trackColor: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(18.dp)) {
        val radius = CornerRadius(6.dp.toPx())
        drawRoundRect(trackColor, cornerRadius = radius)
        if (totalBytes <= 0) return@Canvas
        val gap = 2.dp.toPx()
        var x = 0f
        for (segment in segments) {
            val width = size.width * segment.bytes / totalBytes
            // Tiny categories still get a visible sliver.
            val drawn = maxOf(width - gap, if (segment.bytes > 0) 2.dp.toPx() else 0f)
            if (drawn > 0f && x < size.width) {
                drawRoundRect(
                    segment.color,
                    topLeft = Offset(x, 0f),
                    size = Size(minOf(drawn, size.width - x), size.height),
                    cornerRadius = radius,
                )
            }
            x += maxOf(width, drawn + gap)
        }
    }
}
