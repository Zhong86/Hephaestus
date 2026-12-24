package com.hephaestus.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hephaestus.app.data.AppList
import com.hephaestus.app.data.CategoryTotal
import com.hephaestus.app.data.FileCategory
import com.hephaestus.app.data.ScanProgress
import com.hephaestus.app.data.ScanResult
import com.hephaestus.app.data.ThemeMode
import com.hephaestus.app.data.compress.CompressionItem
import com.hephaestus.app.data.compress.ItemStatus
import com.hephaestus.app.data.VolumeInfo
import com.hephaestus.app.ui.components.ThemeMenuButton
import com.hephaestus.app.ui.components.BarSegment
import com.hephaestus.app.ui.components.CategoryIcon
import com.hephaestus.app.ui.components.StorageBar
import com.hephaestus.app.ui.components.formatAgo
import com.hephaestus.app.ui.components.formatSize
import com.hephaestus.app.ui.components.plural
import com.hephaestus.app.ui.theme.LocalCategoryColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    result: ScanResult?,
    scanProgress: ScanProgress?,
    oldDownloadsCount: Int,
    oldDownloadsBytes: Long,
    oldDownloadDays: Long,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onScan: () -> Unit,
    onCancelScan: () -> Unit,
    onOpenCategory: (FileCategory) -> Unit,
    onOpenLargest: () -> Unit,
    onOpenFolders: () -> Unit,
    onOpenOldDownloads: () -> Unit,
    onOpenDuplicates: () -> Unit,
    apps: AppList?,
    onOpenApps: () -> Unit,
    compressionItems: List<CompressionItem>,
    compressionRunning: Boolean,
    onOpenCompression: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Hephaestus", fontWeight = FontWeight.SemiBold)
                        if (result != null) {
                            Text(
                                "Scanned ${formatAgo(result.finishedAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = { ThemeMenuButton(themeMode, onThemeModeChange) },
            )
        },
        floatingActionButton = {
            if (result != null && scanProgress == null) {
                ExtendedFloatingActionButton(
                    onClick = onScan,
                    icon = { Icon(Icons.Outlined.Refresh, contentDescription = null) },
                    text = { Text("Scan again") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
    ) { padding ->
        when {
            scanProgress != null -> ScanningState(scanProgress, onCancelScan, Modifier.padding(padding))
            result == null -> EmptyState(onScan, Modifier.padding(padding))
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (compressionRunning || compressionItems.isNotEmpty()) {
                    item(key = "compression") {
                        CompressionBanner(compressionItems, compressionRunning, onOpenCompression)
                    }
                }
                items(result.volumes, key = { it.path }) { volume ->
                    VolumeCard(result, volume, onOpenCategory)
                }
                item(key = "insights") {
                    InsightsCard(
                        result = result,
                        oldDownloadsCount = oldDownloadsCount,
                        oldDownloadsBytes = oldDownloadsBytes,
                        oldDownloadDays = oldDownloadDays,
                        onOpenLargest = onOpenLargest,
                        onOpenFolders = onOpenFolders,
                        onOpenOldDownloads = onOpenOldDownloads,
                        onOpenDuplicates = onOpenDuplicates,
                        apps = apps,
                        onOpenApps = onOpenApps,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) { content() }
}

@Composable
private fun CompressionBanner(items: List<CompressionItem>, running: Boolean, onClick: () -> Unit) {
    val done = items.count { it.status != ItemStatus.QUEUED }
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Compress, contentDescription = null)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (running) "Compressing $done of ${items.size}" else "Compressed copies ready to review",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    if (running) {
                        "Tap to see progress"
                    } else {
                        val ready = items.filter { it.worthKeeping }
                        "${plural(ready.size, "copy", "copies")} · saves up to ${formatSize(ready.sumOf { it.savedBytes })}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
                if (running) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { if (items.isEmpty()) 0f else done.toFloat() / items.size },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        trackColor = MaterialTheme.colorScheme.tertiaryContainer,
                        drawStopIndicator = {},
                    )
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@Composable
private fun VolumeCard(result: ScanResult, volume: VolumeInfo, onOpenCategory: (FileCategory) -> Unit) {
    val categoryColors = LocalCategoryColors.current
    val totals = remember(result, volume) { result.categoryTotals(volume) }
    val scanned = totals.sumOf { it.bytes }
    // Space used by the system, apps and app data that the scan can't see.
    val unscanned = (volume.usedBytes - scanned).coerceAtLeast(0)
    val systemColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)

    SectionCard {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                Spacer(Modifier.width(8.dp))
                Text(volume.label, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    formatSize(volume.usedBytes),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "used of ${formatSize(volume.totalBytes)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            Text(
                "${formatSize(volume.freeBytes)} free",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.tertiary,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(16.dp))
            StorageBar(
                segments = totals.map { BarSegment(it.bytes, categoryColors[it.category]) } +
                    BarSegment(unscanned, systemColor),
                totalBytes = volume.totalBytes,
                trackColor = categoryColors.freeSpace,
            )
            Spacer(Modifier.height(12.dp))
            totals.forEach { total -> CategoryLegendRow(total) { onOpenCategory(total.category) } }
            if (unscanned > 0) {
                LegendRow(
                    swatch = systemColor,
                    title = "System, apps & app data",
                    detail = "Not browsable",
                    bytes = unscanned,
                )
            }
            LegendRow(
                swatch = categoryColors.freeSpace,
                title = "Free",
                detail = null,
                bytes = volume.freeBytes,
            )
        }
    }
}

@Composable
private fun CategoryLegendRow(total: CategoryTotal, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(total.category, size = 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(total.category.label, style = MaterialTheme.typography.bodyLarge)
            Text(
                plural(total.count, "file"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(formatSize(total.bytes), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LegendRow(swatch: Color, title: String, detail: String?, bytes: Long) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .padding(8.dp)
                .background(swatch, RoundedCornerShape(6.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(formatSize(bytes), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(24.dp))
    }
}

@Composable
private fun InsightsCard(
    result: ScanResult,
    oldDownloadsCount: Int,
    oldDownloadsBytes: Long,
    oldDownloadDays: Long,
    onOpenLargest: () -> Unit,
    onOpenFolders: () -> Unit,
    onOpenOldDownloads: () -> Unit,
    onOpenDuplicates: () -> Unit,
    apps: AppList?,
    onOpenApps: () -> Unit,
) {
    val largestFile = result.largestFiles.firstOrNull()
    val biggestFolder = remember(result) {
        result.volumes.flatMap { result.subfolders(it.path) }.maxByOrNull { it.size }
    }
    SectionCard {
        Column(Modifier.padding(top = 20.dp, bottom = 8.dp)) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Insights, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                Spacer(Modifier.width(8.dp))
                Text("Storage Insights", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            InsightRow(
                icon = Icons.Outlined.Straighten,
                title = "Largest files",
                detail = largestFile?.let { "Biggest: ${it.name} · ${formatSize(it.size)}" } ?: "No files found",
                onClick = onOpenLargest,
            )
            InsightRow(
                icon = Icons.Outlined.Folder,
                title = "Biggest folders",
                detail = biggestFolder?.let { "Biggest: ${it.name} · ${formatSize(it.size)}" } ?: "No folders found",
                onClick = onOpenFolders,
            )
            InsightRow(
                icon = Icons.Outlined.Download,
                title = "Old downloads",
                detail = if (oldDownloadsCount == 0) {
                    "Nothing older than $oldDownloadDays days"
                } else {
                    "${plural(oldDownloadsCount, "file")} older than $oldDownloadDays days · ${formatSize(oldDownloadsBytes)}"
                },
                onClick = onOpenOldDownloads,
            )
            val duplicates = result.duplicateGroups
            InsightRow(
                icon = Icons.Outlined.ContentCopy,
                title = "Duplicates",
                detail = if (duplicates.isEmpty()) {
                    "No duplicate files found"
                } else {
                    "${plural(duplicates.size, "group")} · ${formatSize(duplicates.sumOf { it.extraBytes })} can be freed"
                },
                onClick = onOpenDuplicates,
            )
            val userApps = apps?.userApps
            InsightRow(
                icon = Icons.Outlined.Apps,
                title = "Apps",
                detail = when {
                    userApps == null -> "Checking installed apps…"
                    !apps.hasUsageAccess -> "${plural(userApps.size, "app")} · turn on usage access for full sizes"
                    else -> "${plural(userApps.size, "app")} · ${formatSize(userApps.sumOf { it.bytes })}"
                },
                onClick = onOpenApps,
            )
        }
    }
}

@Composable
private fun InsightRow(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyState(onScan: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Outlined.Storage,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(64.dp),
        )
        Spacer(Modifier.height(20.dp))
        Text("No scan yet", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Scan your storage to see what's taking up space.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(28.dp))
        Button(onClick = onScan, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Scan storage") }
    }
}

@Composable
private fun ScanningState(progress: ScanProgress, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val hashing = progress.phase == ScanProgress.Phase.CHECKING_DUPLICATES
        Text(
            if (hashing) "Checking for duplicates…" else "Scanning…",
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(20.dp))
        if (hashing && progress.totalBytes > 0) {
            LinearProgressIndicator(
                progress = { (progress.doneBytes.toFloat() / progress.totalBytes).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primaryContainer,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                drawStopIndicator = {},
            )
        } else {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primaryContainer,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            if (hashing) {
                "Comparing files of the same size · ${formatSize(progress.doneBytes)} of ${formatSize(progress.totalBytes)}"
            } else {
                "${progress.filesFound} files found"
            },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            progress.currentFolder.substringAfter("/storage/emulated/0"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.StartEllipsis,
        )
        Spacer(Modifier.height(28.dp))
        OutlinedButton(onClick = onCancel, modifier = Modifier.height(48.dp)) { Text("Cancel") }
    }
}
