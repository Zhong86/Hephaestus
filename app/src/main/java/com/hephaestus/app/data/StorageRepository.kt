package com.hephaestus.app.data

import android.content.Context
import android.media.MediaScannerConnection
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface ScanState {
    data object Idle : ScanState
    data class Scanning(val progress: ScanProgress) : ScanState
}

class DeleteOutcome(val deletedCount: Int, val freedBytes: Long, val failed: List<String>)

class StorageRepository private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val store = ScanStore(File(appContext.filesDir, "last_scan.bin"))
    private val mutex = Mutex()

    private val _result = MutableStateFlow<ScanResult?>(null)
    val result: StateFlow<ScanResult?> = _result.asStateFlow()

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    suspend fun loadSaved() = withContext(Dispatchers.IO) {
        if (_result.value == null) _result.value = store.load()
    }

    suspend fun scan() = withContext(Dispatchers.IO) {
        mutex.withLock {
            _scanState.value = ScanState.Scanning(ScanProgress(0, ""))
            try {
                val volumes = Volumes.list(appContext)
                val report: (ScanProgress) -> Unit = { _scanState.value = ScanState.Scanning(it) }
                val found = Scanner(report).scan(volumes)
                val files = Deduper(report).hash(found, previous = _result.value)
                val result = ScanResult(System.currentTimeMillis(), volumes, files)
                store.save(result)
                _result.value = result
            } finally {
                _scanState.value = ScanState.Idle
            }
        }
    }

    /** Permanently deletes files, updates the saved scan and tells the media library. */
    suspend fun delete(files: Collection<FileEntry>): DeleteOutcome = withContext(Dispatchers.IO) {
        mutex.withLock {
            val deleted = HashSet<String>()
            val failed = mutableListOf<String>()
            var freed = 0L
            for (entry in files) {
                val file = File(entry.path)
                // A file that is already gone counts as deleted so the list stays accurate.
                if (file.delete() || !file.exists()) {
                    deleted += entry.path
                    freed += entry.size
                } else {
                    failed += entry.path
                }
            }
            if (deleted.isNotEmpty()) {
                MediaScannerConnection.scanFile(appContext, deleted.toTypedArray(), null, null)
                _result.value?.let { current ->
                    val updated = current.without(deleted, Volumes.list(appContext))
                    store.save(updated)
                    _result.value = updated
                }
            }
            DeleteOutcome(deleted.size, freed, failed)
        }
    }

    /** Swaps files in the saved scan, e.g. originals replaced by compressed copies. */
    suspend fun replaceFiles(removed: Set<String>, added: List<FileEntry>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _result.value ?: return@withLock
            val updated = ScanResult(
                current.finishedAt,
                Volumes.list(appContext),
                current.files.filterNot { it.path in removed } + added,
            )
            store.save(updated)
            _result.value = updated
        }
    }

    companion object {
        @Volatile private var instance: StorageRepository? = null

        fun get(context: Context): StorageRepository =
            instance ?: synchronized(this) {
                instance ?: StorageRepository(context.applicationContext).also { instance = it }
            }
    }
}
