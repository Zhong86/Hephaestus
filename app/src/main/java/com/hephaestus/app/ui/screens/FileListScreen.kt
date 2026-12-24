package com.hephaestus.app.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hephaestus.app.data.DeleteOutcome
import com.hephaestus.app.data.FileEntry
import com.hephaestus.app.data.compress.Compressors
import com.hephaestus.app.ui.components.DeleteDialog
import com.hephaestus.app.ui.components.FileRow
import com.hephaestus.app.ui.components.MediaViewer
import com.hephaestus.app.ui.components.formatSize
import com.hephaestus.app.ui.components.isViewable
import com.hephaestus.app.ui.components.plural
import kotlinx.coroutines.launch

/**
 * A list of files with multi-select and permanent delete. [header] adds rows
 * above the files (used by the folder browser for subfolders). [body] replaces the
 * plain file rows (used by the duplicates screen to group them); [selectAll] picks what
 * "Select all" selects, and [deleteBlocker] can refuse a selection with a reason.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileListScreen(
    title: String,
    subtitle: String?,
    files: List<FileEntry>,
    emptyText: String,
    onBack: () -> Unit,
    onDelete: (List<FileEntry>, (DeleteOutcome) -> Unit) -> Unit,
    showFolder: Boolean = true,
    header: (LazyListScope.() -> Unit)? = null,
    body: (LazyListScope.(selected: Set<String>, toggle: (FileEntry) -> Unit, open: (FileEntry) -> Unit) -> Unit)? = null,
    selectAll: () -> Set<String> = { files.mapTo(HashSet()) { it.path } },
    deleteBlocker: (List<FileEntry>) -> String? = { null },
    actions: @Composable RowScope.(select: (Set<String>) -> Unit) -> Unit = {},
    onCompress: ((List<FileEntry>) -> Unit)? = null,
) {
    var selected by remember { mutableStateOf(setOf<String>()) }
    // Drop selections for files that no longer exist (e.g. after a delete).
    val selectedFiles = remember(files, selected) { files.filter { it.path in selected } }
    val selectedBytes = selectedFiles.sumOf { it.size }
    var viewing by remember { mutableStateOf<FileEntry?>(null) }
    var confirming by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val toggle: (FileEntry) -> Unit = { file ->
        selected = if (file.path in selected) selected - file.path else selected + file.path
    }

    Scaffold(
        topBar = {
            if (selectedFiles.isEmpty()) {
                TopAppBar(
                    title = {
                        Column {
                            Text(title)
                            if (subtitle != null) {
                                Text(
                                    subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = { actions { selected = it } },
                )
            } else {
                TopAppBar(
                    title = { Text("${selectedFiles.size} selected · ${formatSize(selectedBytes)}") },
                    navigationIcon = {
                        IconButton(onClick = { selected = emptySet() }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear selection")
                        }
                    },
                    actions = {
                        if (onCompress != null && selectedFiles.any(Compressors::isSupported)) {
                            IconButton(onClick = { onCompress(selectedFiles) }) {
                                Icon(Icons.Outlined.Compress, contentDescription = "Compress selected")
                            }
                        }
                        IconButton(onClick = { selected = selectAll() }) {
                            Icon(Icons.Outlined.SelectAll, contentDescription = "Select all")
                        }
                        IconButton(onClick = { confirming = true }) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = "Delete selected",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (files.isEmpty() && header == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(emptyText, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                header?.invoke(this)
                if (body != null) {
                    body(selected, toggle) { viewing = it }
                } else {
                    items(files, key = { it.path }) { file ->
                        FileRow(
                            file = file,
                            selected = file.path in selected,
                            showFolder = showFolder,
                            onToggle = { toggle(file) },
                            onOpen = if (file.isViewable) ({ viewing = file }) else null,
                        )
                    }
                }
            }
        }
    }

    viewing?.let { MediaViewer(it) { viewing = null } }

    val blocked = if (confirming) deleteBlocker(selectedFiles) else null
    if (blocked != null) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Can't delete these") },
            text = { Text(blocked) },
            confirmButton = { TextButton(onClick = { confirming = false }) { Text("OK") } },
        )
    } else if (confirming) {
        DeleteDialog(
            count = selectedFiles.size,
            bytes = selectedBytes,
            onDismiss = { confirming = false },
            onConfirm = {
                confirming = false
                onDelete(selectedFiles) { outcome ->
                    selected = emptySet()
                    scope.launch {
                        snackbar.showSnackbar(
                            if (outcome.failed.isEmpty()) {
                                "Deleted ${plural(outcome.deletedCount, "file")}"
                            } else {
                                "Deleted ${outcome.deletedCount}, couldn't delete ${outcome.failed.size}"
                            },
                        )
                    }
                }
            },
        )
    }
}
