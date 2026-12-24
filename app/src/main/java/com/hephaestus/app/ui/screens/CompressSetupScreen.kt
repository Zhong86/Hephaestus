package com.hephaestus.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hephaestus.app.data.FileCategory
import com.hephaestus.app.data.FileEntry
import com.hephaestus.app.data.compress.CompressionPlan
import com.hephaestus.app.data.compress.CompressionPreset
import com.hephaestus.app.data.compress.Compressors
import com.hephaestus.app.ui.components.CategoryIcon
import com.hephaestus.app.ui.components.formatSize
import com.hephaestus.app.ui.components.plural
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pick a preset, see the estimated savings, then start. Originals are not touched here. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompressSetupScreen(
    files: List<FileEntry>,
    batchPending: Boolean,
    onBack: () -> Unit,
    onOpenBatch: () -> Unit,
    onStart: (List<CompressionPlan>, CompressionPreset) -> Unit,
) {
    var preset by rememberSaveable { mutableStateOf(CompressionPreset.BALANCED) }
    // Reading sizes and bitrates touches every file, so plan off the main thread.
    val plans by produceState<List<CompressionPlan>?>(null, files, preset) {
        value = null
        value = withContext(Dispatchers.IO) {
            files.map { Compressors.plan(it, preset) }
        }
    }
    val hasImages = files.any { it.category == FileCategory.IMAGE }
    val hasVideos = files.any { it.category == FileCategory.VIDEO }
    fun descriptions(option: CompressionPreset): List<String> = when {
        hasImages && hasVideos -> listOf("Photos: ${option.imageDescription}", "Videos: ${option.videoDescription}")
        hasVideos -> listOf(option.videoDescription)
        else -> listOf(option.imageDescription)
    }
    val eligible = plans.orEmpty().filter { it.skipReason == null }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Compression runs either way; the permission only controls the progress notification.
        plans?.let { onStart(it, preset) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Compress ${plural(files.size, "file")}") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.navigationBarsPadding().padding(16.dp)) {
                    if (batchPending) {
                        Text(
                            "Finish reviewing your current batch before starting another.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = onOpenBatch, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                            Text("Open current batch")
                        }
                    } else {
                        Button(
                            enabled = eligible.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    plans?.let { onStart(it, preset) }
                                }
                            },
                        ) {
                            Text(if (eligible.isEmpty()) "Nothing to compress" else "Compress ${plural(eligible.size, "file")}")
                        }
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(CompressionPreset.entries, key = { "preset:" + it.name }) { option ->
                PresetOption(option, descriptions(option), selected = option == preset) { preset = option }
            }
            item(key = "summary") {
                Summary(plans, eligible)
            }
            plans?.let { list ->
                items(list, key = { it.file.path }) { plan -> PlanRow(plan) }
            }
        }
    }
}

@Composable
private fun PresetOption(preset: CompressionPreset, descriptions: List<String>, selected: Boolean, onSelect: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.tertiaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            contentColor = if (selected) {
                MaterialTheme.colorScheme.onTertiaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(horizontal = 8.dp))
            Column {
                Text(preset.label, style = MaterialTheme.typography.titleMedium)
                descriptions.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
private fun Summary(plans: List<CompressionPlan>?, eligible: List<CompressionPlan>) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        if (plans == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.height(20.dp).width(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text("Estimating…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return
        }
        val before = eligible.sumOf { it.file.size }
        val after = eligible.sumOf { it.estimatedBytes }
        if (eligible.isNotEmpty()) {
            Text(
                "Saves about ${formatSize(before - after)}",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "${formatSize(before)} → about ${formatSize(after)} · ${((before - after) * 100 / maxOf(before, 1))}% smaller",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val skipped = plans.size - eligible.size
        if (skipped > 0) {
            Text(
                "${plural(skipped, "file")} will be skipped",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Copies are made first. Nothing is replaced until you review and approve them.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.tertiary,
        )
    }
}

@Composable
private fun PlanRow(plan: CompressionPlan) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        CategoryIcon(plan.file.category, size = 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(plan.file.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            Text(
                plan.skipReason ?: plan.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(contentAlignment = Alignment.CenterEnd) {
            Text(
                if (plan.skipReason != null) formatSize(plan.file.size) else "${formatSize(plan.file.size)} → ~${formatSize(plan.estimatedBytes)}",
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
