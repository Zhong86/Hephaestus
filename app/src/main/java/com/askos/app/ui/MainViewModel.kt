package com.askos.app.ui

import android.app.Application
import android.os.Environment
import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.askos.app.data.AppSettings
import com.askos.app.data.DeleteOutcome
import com.askos.app.data.FileCategory
import com.askos.app.data.FileEntry
import com.askos.app.data.StorageRepository
import com.askos.app.data.ThemeMode
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed interface Route {
    data object Dashboard : Route
    data object LargestFiles : Route
    data object OldDownloads : Route
    data object Duplicates : Route
    data class Category(val category: FileCategory) : Route
    /** [path] null lists the storage volumes themselves. */
    data class Folders(val path: String?) : Route
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = StorageRepository(application)
    private val settings = AppSettings.get(application)

    val result = repository.result
    val scanState = repository.scanState
    val themeMode = settings.themeMode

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

    fun setThemeMode(mode: ThemeMode) = settings.setThemeMode(mode)

    fun oldDownloadsCutoff(): Long =
        System.currentTimeMillis() - TimeUnit.DAYS.toMillis(OLD_DOWNLOAD_DAYS)

    fun delete(files: Collection<FileEntry>, onDone: (DeleteOutcome) -> Unit) {
        viewModelScope.launch { onDone(repository.delete(files)) }
    }

    companion object {
        const val OLD_DOWNLOAD_DAYS = 90L
    }
}
