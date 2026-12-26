package com.hephaestus.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hephaestus.app.data.DeleteOutcome
import com.hephaestus.app.data.FileEntry
import com.hephaestus.app.data.FileSearch
import com.hephaestus.app.data.compress.Compressors
import com.hephaestus.app.ui.components.DeleteDialog
import com.hephaestus.app.ui.components.FileRow
import com.hephaestus.app.ui.components.MediaTile
import com.hephaestus.app.ui.components.MediaViewer
import com.hephaestus.app.ui.components.SearchBar
import com.hephaestus.app.ui.components.formatSize
import com.hephaestus.app.ui.components.isViewable
import com.hephaestus.app.ui.components.plural
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A list of files with multi-select and permanent delete. [header] adds rows
 * above the files (used by the folder browser for subfolders). [body] replaces the
 * plain file rows (used by the duplicates screen to group them); [selectAll] picks what
 * "Select all" selects, and [deleteBlocker] can refuse a selection with a reason.
 * [searchable] adds a search by name or date; selecting and deleting then only ever
 * touch the files on screen. [gallery] shows photos and videos as a grid of pictures
 * instead of rows; it ignores [header] and [body].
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
    selectAll: (() -> Set<String>)? = null,
    deleteBlocker: (List<FileEntry>) -> String? = { null },
    actions: @Composable RowScope.(select: (Set<String>) -> Unit) -> Unit = {},
    onCompress: ((List<FileEntry>) -> Unit)? = null,
    searchable: Boolean = false,
    gallery: Boolean = false,
) {
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var days by remember { mutableStateOf<LongRange?>(null) }
    val filtering = query.isNotBlank() || days != null
    val matches by produceState(files, files, query, days) {
        val search = FileSearch(query, days)
        value = if (search.isEmpty) files else withContext(Dispatchers.Default) { files.filter(search::matches) }
    }
    val shown = if (filtering) matches else files
    fun closeSearch() {
        searching = false
        query = ""
        days = null
    }
    BackHandler(enabled = searching) { closeSearch() }

    var selected by remember { mutableStateOf(setOf<String>()) }
    // Drop selections for files that are gone (e.g. after a delete) or hidden by the search.
    val selectedFiles = remember(shown, selected) { shown.filter { it.path in selected } }
    BackHandler(enabled = selectedFiles.isNotEmpty()) { selected = emptySet() }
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
            Column {
                if (selectedFiles.isEmpty()) {
                    TopAppBar(
                        title = {
                            Column {
                                Text(title)
                                val detail = if (filtering) "${shown.size} of ${plural(files.size, "file")}" else subtitle
                                if (detail != null) {
                                    Text(
                                        detail,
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
                        actions = {
                            if (searchable && files.isNotEmpty()) {
                                IconButton(onClick = { if (searching) closeSearch() else searching = true }) {
                                    if (searching) {
                                        Icon(Icons.Outlined.SearchOff, contentDescription = "Close search")
                                    } else {
                                        Icon(Icons.Outlined.Search, contentDescription = "Search")
                                    }
                                }
                            }
                            actions { selected = it }
                        },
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
                            IconButton(onClick = { selected = selectAll?.invoke() ?: shown.mapTo(HashSet()) { it.path } }) {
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
                if (searching) SearchBar(query, { query = it }, days, { days = it })
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        // Keep results clear of the keyboard while typing.
        val area = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()
        if (shown.isEmpty() && header == null) {
            Box(area, contentAlignment = Alignment.Center) {
                Text(if (filtering) "Nothing matches your search" else emptyText, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (gallery) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
                modifier = area,
                contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(shown, key = { it.path }) { file ->
                    MediaTile(
                        file = file,
                        selected = file.path in selected,
                        selecting = selectedFiles.isNotEmpty(),
                        onToggle = { toggle(file) },
                        onOpen = { viewing = file },
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = area,
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                header?.invoke(this)
                if (body != null) {
                    body(selected, toggle) { viewing = it }
                } else {
                    items(shown, key = { it.path }) { file ->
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
