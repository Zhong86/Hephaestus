package com.hephaestus.app.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hephaestus.app.data.DeleteOutcome
import com.hephaestus.app.data.Deduper
import com.hephaestus.app.data.DuplicateGroup
import com.hephaestus.app.data.FileEntry
import com.hephaestus.app.ui.components.FileRow
import com.hephaestus.app.ui.components.formatSize
import com.hephaestus.app.ui.components.isViewable
import com.hephaestus.app.ui.components.plural

/** Groups of identical files. Helpers select every copy except the newest or oldest in each group. */
@Composable
fun DuplicatesScreen(
    groups: List<DuplicateGroup>,
    onBack: () -> Unit,
    onDelete: (List<FileEntry>, (DeleteOutcome) -> Unit) -> Unit,
) {
    val files = remember(groups) { groups.flatMap { it.files } }
    val extraBytes = groups.sumOf { it.extraBytes }
    // Groups are sorted oldest first, so the newest copy is the last one.
    fun allBut(keep: (DuplicateGroup) -> FileEntry): Set<String> =
        groups.flatMap { group -> group.files - keep(group) }.mapTo(HashSet()) { it.path }

    FileListScreen(
        title = "Duplicates",
        subtitle = if (groups.isEmpty()) null else "${plural(groups.size, "group")} · ${formatSize(extraBytes)} can be freed",
        files = files,
        emptyText = "No duplicate files over ${Deduper.MIN_SIZE / 1024} KB",
        onBack = onBack,
        onDelete = onDelete,
        selectAll = { allBut { it.files.last() } },
        deleteBlocker = { selected ->
            val paths = selected.mapTo(HashSet()) { it.path }
            val emptied = groups.count { group -> group.files.all { it.path in paths } }
            if (emptied == 0) {
                null
            } else {
                "You selected every copy in ${plural(emptied, "group")}. Leave at least one copy of each file unselected."
            }
        },
        actions = { select ->
            if (groups.isNotEmpty()) KeepMenu(
                onKeepNewest = { select(allBut { it.files.last() }) },
                onKeepOldest = { select(allBut { it.files.first() }) },
            )
        },
        body = { selected, toggle, open ->
            groups.forEachIndexed { index, group ->
                item(key = "group:${group.hash}:${group.size}") {
                    GroupHeader(group, everySelected = group.files.all { it.path in selected }, first = index == 0)
                }
                items(group.files, key = { it.path }) { file ->
                    FileRow(
                        file = file,
                        selected = file.path in selected,
                        onToggle = { toggle(file) },
                        onOpen = if (file.isViewable) ({ open(file) }) else null,
                    )
                }
            }
        },
    )
}

@Composable
private fun KeepMenu(onKeepNewest: () -> Unit, onKeepOldest: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Outlined.MoreVert, contentDescription = "Selection options")
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            DropdownMenuItem(
                text = { Text("Select all but the newest copy") },
                onClick = { open = false; onKeepNewest() },
            )
            DropdownMenuItem(
                text = { Text("Select all but the oldest copy") },
                onClick = { open = false; onKeepOldest() },
            )
        }
    }
}

@Composable
private fun GroupHeader(group: DuplicateGroup, everySelected: Boolean, first: Boolean) {
    Column {
        if (!first) HorizontalDivider(Modifier.padding(top = 8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${plural(group.files.size, "copy", "copies")} · ${formatSize(group.size)} each",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${formatSize(group.extraBytes)} extra",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
        if (everySelected) {
            Text(
                "Every copy is selected. Keep at least one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}
