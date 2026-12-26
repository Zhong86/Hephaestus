package com.hephaestus.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hephaestus.app.data.FileEntry

/** Tapping a photo or video opens it when [onOpen] is given; otherwise the whole row selects. */
@Composable
fun FileRow(
    file: FileEntry,
    selected: Boolean,
    onToggle: () -> Unit,
    showFolder: Boolean = true,
    onOpen: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(
                onClickLabel = if (onOpen != null) "View" else "Select",
                onClick = onOpen ?: onToggle,
            )
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (file.isViewable) {
            Thumbnail(file, iconSize = 22.dp, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)))
        } else {
            CategoryIcon(file.category, size = 48.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(
                file.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            Text(
                buildString {
                    append(formatDate(file.modified))
                    if (showFolder) append(" · ").append(file.parent.substringAfter("/storage/emulated/0").ifEmpty { "/" })
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
            )
        }
        Text(formatSize(file.size), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Checkbox(checked = selected, onCheckedChange = { onToggle() })
    }
}
