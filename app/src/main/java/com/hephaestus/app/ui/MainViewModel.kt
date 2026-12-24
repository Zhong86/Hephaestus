package com.hephaestus.app.ui

import android.app.Application
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hephaestus.app.data.AppList
import com.hephaestus.app.data.AppSettings
import com.hephaestus.app.data.DeleteOutcome
import com.hephaestus.app.data.FileCategory
import com.hephaestus.app.data.FileEntry
import com.hephaestus.app.data.InstalledApps
import com.hephaestus.app.data.StorageRepository
import com.hephaestus.app.data.ThemeMode
import com.hephaestus.app.data.compress.ApplyOutcome
import com.hephaestus.app.data.compress.CompressionManager
import com.hephaestus.app.data.compress.CompressionPlan
import com.hephaestus.app.data.compress.CompressionPreset
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface Route {
    data object Dashboard : Route
    data object LargestFiles : Route
    data object OldDownloads : Route
    data object Duplicates : Route
    data object Apps : Route
    data object CompressSetup : Route
    /** Progress while a batch runs, then the review of its results. */
    data object Compression : Route
    data class Category(val category: FileCategory) : Route
    /** [path] null lists the storage volumes themselves. */
    data class Folders(val path: String?) : Route
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = StorageRepository.get(application)
    private val settings = AppSettings.get(application)
    private val compression = CompressionManager.get(application)

    val result = repository.result
    val scanState = repository.scanState
    val themeMode = settings.themeMode
    val compressionItems = compression.items
    val compressionRunning = compression.running
    val compressionProgress = compression.currentProgress
    val compressionPreset: CompressionPreset get() = compression.preset

    private val _apps = MutableStateFlow<AppList?>(null)
    /** Installed apps; null until first loaded. */
    val apps: StateFlow<AppList?> = _apps.asStateFlow()
    private var appsJob: Job? = null

    /** Files picked for the compress setup screen. */
    var compressSelection by mutableStateOf<List<FileEntry>>(emptyList())
        private set

    val backStack = mutableStateListOf<Route>(Route.Dashboard)
    private var scanJob: Job? = null

    val downloadsPath: String =
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath

    init {
        viewModelScope.launch { repository.loadSaved() }
    }

    fun navigate(route: Route) {
        backStack += route
    }

    fun back(): Boolean {
        if (backStack.size <= 1) return false
        backStack.removeAt(backStack.lastIndex)
        return true
    }

    fun scan() {
        if (scanJob?.isActive == true) return
        scanJob = viewModelScope.launch { repository.scan() }
    }

    fun cancelScan() {
        scanJob?.cancel()
    }

    /** Called whenever the app comes to the front, e.g. after an uninstall or granting access. */
    fun refreshApps() {
        appsJob?.cancel()
        appsJob = viewModelScope.launch { _apps.value = InstalledApps.load(getApplication()) }
    }

    fun setThemeMode(mode: ThemeMode) = settings.setThemeMode(mode)

    fun openCompressSetup(files: List<FileEntry>) {
        compressSelection = files
        navigate(Route.CompressSetup)
    }

    fun startCompression(plans: List<CompressionPlan>, preset: CompressionPreset) {
        if (!compression.start(plans, preset)) return
        // Replace the setup screen so Back from progress returns to where the files were picked.
        backStack.removeAt(backStack.lastIndex)
        navigate(Route.Compression)
    }

    fun cancelCompression() = compression.cancel()

    fun applyCompression(approved: Set<Long>, onDone: (ApplyOutcome) -> Unit) {
        viewModelScope.launch {
            val outcome = compression.apply(approved)
            onDone(outcome)
        }
    }

    fun discardCompression(onDone: () -> Unit) {
        viewModelScope.launch {
            compression.discard()
            onDone()
        }
    }

    fun oldDownloadsCutoff(): Long =
        System.currentTimeMillis() - TimeUnit.DAYS.toMillis(OLD_DOWNLOAD_DAYS)

    fun delete(files: Collection<FileEntry>, onDone: (DeleteOutcome) -> Unit) {
        viewModelScope.launch { onDone(repository.delete(files)) }
    }

    companion object {
        const val OLD_DOWNLOAD_DAYS = 90L
    }
}
