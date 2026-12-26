package com.hephaestus.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hephaestus.app.data.FileCategory
import com.hephaestus.app.data.ScanState
import com.hephaestus.app.data.StoragePermission
import com.hephaestus.app.ui.screens.AppsScreen
import com.hephaestus.app.ui.screens.CompressSetupScreen
import com.hephaestus.app.ui.screens.CompressionScreen
import com.hephaestus.app.ui.screens.DashboardScreen
import com.hephaestus.app.ui.screens.DuplicatesScreen
import com.hephaestus.app.ui.screens.FileListScreen
import com.hephaestus.app.ui.screens.FoldersScreen
import com.hephaestus.app.ui.screens.PermissionScreen
import com.hephaestus.app.ui.components.formatSize
import com.hephaestus.app.ui.components.plural

@Composable
fun HephaestusApp(viewModel: MainViewModel = viewModel()) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(StoragePermission.isGranted(context)) }
    // Android 11+ grants access on a settings page, so re-check whenever we come back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = StoragePermission.isGranted(context) }

    if (!granted) {
        PermissionScreen(onGranted = { granted = true })
        return
    }

    val result by viewModel.result.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val compressionItems by viewModel.compressionItems.collectAsStateWithLifecycle()
    val compressionRunning by viewModel.compressionRunning.collectAsStateWithLifecycle()
    val compressionProgress by viewModel.compressionProgress.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshApps() }
    val route = viewModel.backStack.last()

    BackHandler(enabled = viewModel.backStack.size > 1) { viewModel.back() }

    val current = result
    // Each route gets its own state (selection etc.), so key the screen by route.
    key(route) {
        if (route == Route.Dashboard || current == null) {
            val cutoff = remember(current) { viewModel.oldDownloadsCutoff() }
            val oldDownloads = remember(current) {
                current?.oldFilesUnder(viewModel.downloadsPath, cutoff).orEmpty()
            }
            DashboardScreen(
                result = current,
                scanProgress = (scanState as? ScanState.Scanning)?.progress,
                oldDownloadsCount = oldDownloads.size,
                oldDownloadsBytes = oldDownloads.sumOf { it.size },
                oldDownloadDays = MainViewModel.OLD_DOWNLOAD_DAYS,
                themeMode = themeMode,
                onThemeModeChange = viewModel::setThemeMode,
                onScan = viewModel::scan,
                onCancelScan = viewModel::cancelScan,
                onOpenCategory = { viewModel.navigate(Route.Category(it)) },
                onOpenLargest = { viewModel.navigate(Route.LargestFiles) },
                onOpenFolders = { viewModel.navigate(Route.Folders(null)) },
                onOpenOldDownloads = { viewModel.navigate(Route.OldDownloads) },
                onOpenDuplicates = { viewModel.navigate(Route.Duplicates) },
                apps = apps,
                onOpenApps = { viewModel.navigate(Route.Apps) },
                compressionItems = compressionItems,
                compressionRunning = compressionRunning,
                onOpenCompression = { viewModel.navigate(Route.Compression) },
            )
        } else when (route) {
            Route.LargestFiles -> FileListScreen(
                title = "Largest files",
                subtitle = "Top ${current.largestFiles.size} by size",
                files = current.largestFiles,
                emptyText = "No files found",
                onBack = viewModel::back,
                onDelete = viewModel::delete,
                onCompress = viewModel::openCompressSetup,
            )

            Route.OldDownloads -> {
                val files = remember(current) {
                    current.oldFilesUnder(viewModel.downloadsPath, viewModel.oldDownloadsCutoff())
                }
                FileListScreen(
                    title = "Old downloads",
                    subtitle = "Not modified in ${MainViewModel.OLD_DOWNLOAD_DAYS} days · oldest first",
                    files = files,
                    emptyText = "No downloads older than ${MainViewModel.OLD_DOWNLOAD_DAYS} days",
                    onBack = viewModel::back,
                    onDelete = viewModel::delete,
                    onCompress = viewModel::openCompressSetup,
                )
            }

            Route.Apps -> AppsScreen(list = apps, onBack = viewModel::back)

            Route.CompressSetup -> CompressSetupScreen(
                files = viewModel.compressSelection,
                batchPending = compressionRunning || compressionItems.isNotEmpty(),
                onBack = viewModel::back,
                onOpenBatch = {
                    viewModel.back()
                    viewModel.navigate(Route.Compression)
                },
                onStart = viewModel::startCompression,
            )

            Route.Compression -> CompressionScreen(
                items = compressionItems,
                running = compressionRunning,
                currentProgress = compressionProgress,
                preset = viewModel.compressionPreset,
                onBack = viewModel::back,
                onCancel = viewModel::cancelCompression,
                onApply = viewModel::applyCompression,
                onDiscard = viewModel::discardCompression,
            )

            Route.Duplicates -> DuplicatesScreen(
                groups = current.duplicateGroups,
                onBack = viewModel::back,
                onDelete = viewModel::delete,
            )

            is Route.Category -> {
                val files = remember(current) { current.filesOf(route.category) }
                val media = route.category == FileCategory.IMAGE || route.category == FileCategory.VIDEO
                FileListScreen(
                    title = route.category.label,
                    subtitle = "${plural(files.size, "file")} · ${formatSize(files.sumOf { it.size })}" +
                        if (media && files.isNotEmpty()) " · hold to select" else "",
                    files = files,
                    emptyText = "No ${route.category.label.lowercase()} found",
                    searchable = media,
                    gallery = media,
                    onBack = viewModel::back,
                    onDelete = viewModel::delete,
                    onCompress = viewModel::openCompressSetup,
                )
            }

            is Route.Folders -> FoldersScreen(
                result = current,
                path = route.path,
                onOpen = { viewModel.navigate(Route.Folders(it)) },
                onBack = viewModel::back,
                onDelete = viewModel::delete,
                onCompress = viewModel::openCompressSetup,
            )

            Route.Dashboard -> Unit
        }
    }
}
