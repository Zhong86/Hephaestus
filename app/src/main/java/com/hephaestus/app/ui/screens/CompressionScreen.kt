package com.hephaestus.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hephaestus.app.data.FileCategory
import com.hephaestus.app.data.compress.ApplyOutcome
import com.hephaestus.app.data.compress.CompressionItem
import com.hephaestus.app.data.compress.CompressionPreset
import com.hephaestus.app.data.compress.ItemStatus
import com.hephaestus.app.ui.components.CategoryIcon
import com.hephaestus.app.ui.components.CompareDialog
import com.hephaestus.app.ui.components.formatSize
import com.hephaestus.app.ui.components.plural

/** Progress while the batch runs; afterwards, the review where copies are approved or rejected. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompressionScreen(
    items: List<CompressionItem>,
    running: Boolean,
    currentProgress: Float,
    preset: CompressionPreset,
    onBack: () -> Unit,
    onCancel: () -> Unit,
    onApply: (Set<Long>, (ApplyOutcome) -> Unit) -> Unit,
    onDiscard: (() -> Unit) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(if (running) "Compressing" else "Review copies")
                        Text(
                            "${preset.label} preset",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        if (running) {
            Progress(items, currentProgress, onCancel, Modifier.padding(padding))
        } else {
            Review(items, onApply, onDiscard, onBack, Modifier.padding(padding))
        }
    }
}

@Composable
private fun Progress(items: List<CompressionItem>, currentProgress: Float, onCancel: () -> Unit, modifier: Modifier) {
    val done = items.count { it.status != ItemStatus.QUEUED }
    val saved = items.filter { it.status == ItemStatus.DONE }.sumOf { it.savedBytes }
    val current = items.firstOrNull { it.status == ItemStatus.QUEUED }
    var confirmCancel by remember { mutableStateOf(false) }
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("$done of ${items.size}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(16.dp))
        LinearProgressIndicator(
            progress = { if (items.isEmpty()) 0f else (done + if (current != null) currentProgress else 0f) / items.size },
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primaryContainer,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            drawStopIndicator = {},
        )
        Spacer(Modifier.height(12.dp))
        Text(
            current?.let { if (it.category == FileCategory.VIDEO) "${it.name} · ${(currentProgress * 100).toInt()}%" else it.name }.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
        )
        if (saved > 0) {
            Text(
                "Saved so far: ${formatSize(saved)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "You can leave the app; it keeps going in the background.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        OutlinedButton(onClick = { confirmCancel = true }, modifier = Modifier.height(48.dp)) { Text("Stop") }
    }
    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("Stop compressing?") },
            text = { Text("Files already compressed stay ready for review. The rest are skipped.") },
            confirmButton = {
                TextButton(onClick = { confirmCancel = false; onCancel() }) { Text("Stop") }
            },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Keep going") } },
        )
    }
}

@Composable
private fun Review(
    items: List<CompressionItem>,
    onApply: (Set<Long>, (ApplyOutcome) -> Unit) -> Unit,
    onDiscard: (() -> Unit) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier,
) {
    val reviewable = items.filter { it.status == ItemStatus.DONE }
    // Copies that came out larger start rejected; everything else starts approved.
    var approved by remember(items) { mutableStateOf(reviewable.filter { it.worthKeeping }.mapTo(HashSet()) { it.id }.toSet()) }
    val approvedItems = reviewable.filter { it.id in approved }
    val savedBytes = approvedItems.sumOf { it.savedBytes }
    var comparing by remember { mutableStateOf<CompressionItem?>(null) }
    var confirmApply by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<ApplyOutcome?>(null) }

    Column(modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            item(key = "summary") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        "Saves ${formatSize(savedBytes)}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "${approvedItems.size} of ${reviewable.size} copies kept · tap a file to compare",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { approved = reviewable.mapTo(HashSet()) { it.id } }) { Text("Keep all") }
                        TextButton(onClick = { approved = emptySet() }) { Text("Keep none") }
                    }
                }
            }
            items(items, key = { it.id }) { item ->
                ReviewRow(
                    item = item,
                    approved = item.id in approved,
                    onToggle = { approved = if (item.id in approved) approved - item.id else approved + item.id },
                    onCompare = { comparing = item },
                )
            }
        }
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                Modifier.navigationBarsPadding().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = { confirmDiscard = true },
                    enabled = !working,
                    modifier = Modifier.weight(1f).height(52.dp),
                ) { Text("Discard all") }
                Button(
                    onClick = { confirmApply = true },
                    enabled = !working && approvedItems.isNotEmpty(),
                    modifier = Modifier.weight(1f).height(52.dp),
                ) { Text("Replace ${approvedItems.size}") }
            }
        }
    }

    comparing?.let { CompareDialog(it) { comparing = null } }

    if (confirmApply) {
        AlertDialog(
            onDismissRequest = { confirmApply = false },
            title = { Text("Replace ${plural(approvedItems.size, "original")}?") },
            text = {
                Text(
                    "The originals are deleted permanently and the compressed copies take their place, " +
                        "saving ${formatSize(savedBytes)}. This can't be undone. Copies you didn't keep are discarded.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmApply = false
                        working = true
                        onApply(approved) { outcome = it; working = false }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Replace originals") }
            },
            dismissButton = { TextButton(onClick = { confirmApply = false }) { Text("Cancel") } },
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard all copies?") },
            text = { Text("Your originals stay exactly as they are.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    working = true
                    onDiscard { working = false; onDone() }
                }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Cancel") } },
        )
    }

    outcome?.let { result ->
        AlertDialog(
            onDismissRequest = onDone,
            title = { Text("Done") },
            text = {
                Text(
                    buildString {
                        append("Replaced ${plural(result.replaced, "file")} and freed ${formatSize(result.savedBytes)}.")
                        if (result.failed.isNotEmpty()) {
                            append(" Couldn't replace ${result.failed.size}: ${result.failed.joinToString()}. Those originals were kept.")
                        }
                    },
                )
            },
            confirmButton = { TextButton(onClick = onDone) { Text("OK") } },
        )
    }
}

@Composable
private fun ReviewRow(item: CompressionItem, approved: Boolean, onToggle: () -> Unit, onCompare: () -> Unit) {
    val done = item.status == ItemStatus.DONE
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(enabled = done, onClick = onCompare)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (done) {
            CategoryIcon(item.category)
        } else {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = "Failed", tint = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            Text(
                when {
                    !done -> item.error ?: "Failed"
                    !item.worthKeeping -> "${formatSize(item.originalSize)} → ${formatSize(item.copySize)} · not smaller"
                    else -> "${formatSize(item.originalSize)} → ${formatSize(item.copySize)} · " +
                        "−${item.savedBytes * 100 / maxOf(item.originalSize, 1)}%"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (done && item.worthKeeping) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
        }
        if (done) Checkbox(checked = approved, onCheckedChange = { onToggle() })
    }
}
