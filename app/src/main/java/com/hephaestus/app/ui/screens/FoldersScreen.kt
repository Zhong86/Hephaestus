package com.hephaestus.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hephaestus.app.data.DeleteOutcome
import com.hephaestus.app.data.FileEntry
import com.hephaestus.app.data.FolderEntry
import com.hephaestus.app.data.ScanResult
import com.hephaestus.app.ui.components.formatSize
import com.hephaestus.app.ui.components.plural

/** Biggest folders, drilling down one level at a time. [path] null shows the volumes. */
@Composable
fun FoldersScreen(
    result: ScanResult,
    path: String?,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    onDelete: (List<FileEntry>, (DeleteOutcome) -> Unit) -> Unit,
    onCompress: (List<FileEntry>) -> Unit,
) {
    val folders = remember(result, path) {
        if (path == null) {
            result.volumes.mapNotNull { result.folders[it.path] }
        } else {
            result.subfolders(path)
        }
    }
    val files = remember(result, path) { if (path == null) emptyList() else result.filesDirectlyIn(path) }
    val current = path?.let { result.folders[it] }
    val labelFor = remember(result) { result.volumes.associate { it.path to it.label } }

    FileListScreen(
        title = path?.let { labelFor[it] ?: it.substringAfterLast('/') } ?: "Biggest folders",
        subtitle = current?.let { "${formatSize(it.size)} · ${plural(it.fileCount, "file")}" },
        files = files,
        emptyText = "This folder is empty",
        showFolder = false,
        onBack = onBack,
        onDelete = onDelete,
        onCompress = onCompress,
        header = {
            val largest = folders.maxOfOrNull { it.size } ?: 0L
            items(folders, key = { "dir:" + it.path }) { folder ->
                FolderRow(folder, labelFor[folder.path] ?: folder.name, largest) { onOpen(folder.path) }
            }
            if (folders.isNotEmpty() && files.isNotEmpty()) {
                item(key = "files-header") {
                    HorizontalDivider(Modifier.padding(top = 8.dp))
                    Text(
                        "Files in this folder",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
            }
        },
    )
}

@Composable
private fun FolderRow(folder: FolderEntry, label: String, largest: Long, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Outlined.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(formatSize(folder.size), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { if (largest > 0) folder.size.toFloat() / largest else 0f },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primaryContainer,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                drawStopIndicator = {},
            )
            Spacer(Modifier.height(4.dp))
            Text(
                plural(folder.fileCount, "file"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
