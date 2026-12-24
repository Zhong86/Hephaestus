package com.hephaestus.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.hephaestus.app.data.AppList
import com.hephaestus.app.data.AppSort
import com.hephaestus.app.data.InstalledApp
import com.hephaestus.app.data.InstalledApps
import com.hephaestus.app.data.sortedFor
import com.hephaestus.app.ui.components.formatDate
import com.hephaestus.app.ui.components.formatSize
import com.hephaestus.app.ui.components.plural
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Installed apps with their size and last use. Android itself confirms every uninstall. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(list: AppList?, onBack: () -> Unit) {
    var sort by rememberSaveable { mutableStateOf(AppSort.SIZE) }
    var showSystem by rememberSaveable { mutableStateOf(false) }
    val apps = remember(list, sort, showSystem) {
        list?.let { if (showSystem) it.apps else it.userApps }.orEmpty().sortedFor(sort)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Apps")
                        if (list != null) {
                            Text(
                                "${plural(apps.size, "app")} · ${formatSize(apps.sumOf { it.bytes })}",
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
            )
        },
    ) { padding ->
        if (list == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (!list.hasUsageAccess) item(key = "access") { UsageAccessCard() }
            item(key = "sort") {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppSort.entries.forEach { option ->
                        FilterChip(selected = sort == option, onClick = { sort = option }, label = { Text(option.label) })
                    }
                    FilterChip(
                        selected = showSystem,
                        onClick = { showSystem = !showSystem },
                        label = { Text("Include system apps") },
                    )
                }
            }
            items(apps, key = { it.packageName }) { app -> AppRow(app, list) }
        }
    }
}

@Composable
private fun UsageAccessCard() {
    val context = LocalContext.current
    Card(
        Modifier.fillMaxWidth().padding(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Turn on usage access", style = MaterialTheme.typography.titleMedium)
            Text(
                "Android needs this to show when you last used each app and how much space its data takes. " +
                    "Until then, sizes only cover the installer. Find Hephaestus in the list and switch it on.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = { openUsageAccess(context) }) { Text("Open settings") }
        }
    }
}

private fun openUsageAccess(context: Context) {
    for (intent in InstalledApps.usageAccessIntents(context)) {
        try {
            context.startActivity(intent)
            return
        } catch (_: ActivityNotFoundException) {
            // Try the next, more general page.
        }
    }
}

@Composable
private fun AppRow(app: InstalledApp, list: AppList) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, app.packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getApplicationIcon(app.packageName).toBitmap(ICON_PX, ICON_PX).asImageBitmap()
            }.getOrNull()
        }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp)) { icon?.let { Image(it, contentDescription = null, Modifier.fillMaxSize()) } }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    app.lastUsed != null -> "Last used ${formatDate(app.lastUsed)}"
                    list.hasUsageAccess -> "No recent use"
                    else -> "Last use unknown"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(formatSize(app.bytes), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            if (!list.hasFullSizes) {
                Text(
                    "installer only",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (app.isSystem) {
            Spacer(Modifier.width(48.dp))
        } else {
            IconButton(onClick = {
                runCatching { context.startActivity(InstalledApps.uninstallIntent(app)) }
            }) {
                Icon(
                    Icons.Outlined.Delete,
                    contentDescription = "Uninstall ${app.label}",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

private const val ICON_PX = 128
