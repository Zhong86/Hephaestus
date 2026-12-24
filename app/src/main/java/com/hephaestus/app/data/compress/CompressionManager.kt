package com.hephaestus.app.data.compress

import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.os.Environment
import androidx.core.content.ContextCompat
import com.hephaestus.app.data.FileCategory
import com.hephaestus.app.data.FileEntry
import com.hephaestus.app.data.StorageRepository
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ApplyOutcome(val replaced: Int, val savedBytes: Long, val failed: List<String>)

/**
 * Runs one compression batch at a time. Copies are written to a hidden staging folder
 * on the same storage as the originals; nothing is replaced until [apply] is called
 * with the files the user approved.
 */
class CompressionManager private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val store = CompressionStore(File(appContext.filesDir, "compression.json"))
    private val repository = StorageRepository.get(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private val _items = MutableStateFlow<List<CompressionItem>>(emptyList())
    /** The current batch: running, or finished and waiting for review. Empty when idle. */
    val items: StateFlow<List<CompressionItem>> = _items.asStateFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _currentProgress = MutableStateFlow(0f)
    /** How far along the file being compressed is, from 0 to 1. Stays at 0 for images. */
    val currentProgress: StateFlow<Float> = _currentProgress.asStateFlow()

    var preset: CompressionPreset = CompressionPreset.BALANCED
        private set

    init {
        store.load()?.let { (savedPreset, saved) ->
            // Items still queued were interrupted (app killed mid-batch); they have no copy.
            val finished = saved.filter { it.status != ItemStatus.QUEUED }
            preset = savedPreset
            _items.value = finished
            if (finished.isEmpty()) store.clear() else store.save(savedPreset, finished)
        }
    }

    /** Starts compressing; returns false if a batch is already running or waiting for review. */
    fun start(plans: List<CompressionPlan>, preset: CompressionPreset): Boolean {
        if (_running.value || _items.value.isNotEmpty()) return false
        val now = System.currentTimeMillis()
        val items = plans.filter { it.skipReason == null }.mapIndexed { index, plan ->
            val id = now + index
            val staging = stagingDir(plan.file.path)
            CompressionItem(
                id = id,
                originalPath = plan.file.path,
                originalSize = plan.file.size,
                originalModified = plan.file.modified,
                copyPath = File(staging, "${id}_${plan.file.name.substringBeforeLast('.')}.${plan.extension}").path,
                estimatedBytes = plan.estimatedBytes,
            )
        }
        if (items.isEmpty()) return false
        val plansByPath = plans.associateBy { it.file.path }
        this.preset = preset
        _items.value = items
        _running.value = true
        store.save(preset, items)
        ContextCompat.startForegroundService(appContext, Intent(appContext, CompressionService::class.java))

        job = scope.launch {
            try {
                for (item in items) {
                    ensureActive()
                    _currentProgress.value = 0f
                    val copy = File(item.copyPath)
                    val updated = try {
                        copy.parentFile?.mkdirs()
                        check(copy.parentFile!!.usableSpace > item.estimatedBytes * 5 / 4) { "Not enough free space" }
                        plansByPath.getValue(item.originalPath).compress(appContext, copy) { _currentProgress.value = it }
                        item.copy(status = ItemStatus.DONE, copySize = copy.length())
                    } catch (e: CancellationException) {
                        copy.delete()
                        throw e
                    } catch (e: OutOfMemoryError) {
                        copy.delete()
                        item.copy(status = ItemStatus.FAILED, error = "Too large to process")
                    } catch (e: Exception) {
                        copy.delete()
                        item.copy(status = ItemStatus.FAILED, error = e.message ?: "Couldn't compress")
                    }
                    update(updated)
                }
            } finally {
                withContext(NonCancellable) {
                    // On cancel, keep finished copies for review and drop the rest.
                    val finished = _items.value.filter { it.status != ItemStatus.QUEUED }
                    _items.value = finished
                    if (finished.isEmpty()) store.clear() else store.save(preset, finished)
                    _running.value = false
                }
            }
        }
        return true
    }

    fun cancel() {
        job?.cancel()
    }

    /** Replaces approved originals with their copies and discards everything else. */
    suspend fun apply(approved: Set<Long>): ApplyOutcome = withContext(Dispatchers.IO) {
        val removed = HashSet<String>()
        val added = mutableListOf<FileEntry>()
        val failed = mutableListOf<String>()
        val scan = mutableListOf<String>()
        var saved = 0L
        for (item in _items.value) {
            if (item.status == ItemStatus.DONE && item.id in approved) {
                runCatching { replace(item) }
                    .onSuccess { entry ->
                        removed += item.originalPath
                        added += entry
                        scan += item.originalPath
                        scan += entry.path
                        saved += item.originalSize - entry.size
                    }
                    .onFailure { failed += item.name }
            } else {
                File(item.copyPath).delete()
            }
        }
        if (scan.isNotEmpty()) MediaScannerConnection.scanFile(appContext, scan.toTypedArray(), null, null)
        repository.replaceFiles(removed, added)
        finishBatch()
        ApplyOutcome(added.size, saved, failed)
    }

    /** Deletes every copy and forgets the batch, leaving all originals untouched. */
    suspend fun discard() = withContext(Dispatchers.IO) {
        _items.value.forEach { File(it.copyPath).delete() }
        finishBatch()
    }

    private fun finishBatch() {
        _items.value.map { File(it.copyPath).parentFile }.distinct().forEach { dir ->
            File(dir, ".nomedia").delete()
            dir?.delete() // only succeeds when empty
            dir?.parentFile?.delete()
        }
        _items.value = emptyList()
        store.clear()
    }

    /**
     * Moves the copy next to the original under the original's name (the extension can
     * change, e.g. PNG to JPG), then deletes the original. The copy is moved in first
     * under a temporary name so the original is only removed once its replacement is in place.
     */
    private fun replace(item: CompressionItem): FileEntry {
        val original = File(item.originalPath)
        val copy = File(item.copyPath)
        check(copy.exists()) { "Copy is missing" }
        check(original.length() == item.originalSize) { "Original changed since it was compressed" }
        val dir = checkNotNull(original.parentFile)
        val ext = copy.extension
        val temp = File(dir, ".hephaestus-${item.id}.$ext")
        if (!copy.renameTo(temp)) {
            copy.copyTo(temp, overwrite = true)
            copy.delete()
        }
        if (!original.delete() && original.exists()) {
            temp.delete()
            error("Couldn't delete original")
        }
        var target = File(dir, "${original.nameWithoutExtension}.$ext")
        var n = 1
        while (target.exists()) target = File(dir, "${original.nameWithoutExtension} (${n++}).$ext")
        if (!temp.renameTo(target)) {
            temp.copyTo(target)
            temp.delete()
        }
        target.setLastModified(item.originalModified)
        return FileEntry(target.path, target.length(), item.originalModified, FileCategory.of(target.name))
    }

    private fun update(item: CompressionItem) {
        _items.value = _items.value.map { if (it.id == item.id) item else it }
        store.save(preset, _items.value)
    }

    private fun stagingDir(path: String): File {
        val root = repository.result.value?.volumeOf(path)?.path
            ?: Environment.getExternalStorageDirectory().absolutePath
        return File(root, "$STAGING_DIR/pending").apply {
            mkdirs()
            runCatching { File(this, ".nomedia").createNewFile() }
        }
    }

    companion object {
        /** Hidden folder at the root of each volume holding copies awaiting review. */
        const val STAGING_DIR = ".hephaestus"

        @Volatile private var instance: CompressionManager? = null

        fun get(context: Context): CompressionManager =
            instance ?: synchronized(this) {
                instance ?: CompressionManager(context.applicationContext).also { instance = it }
            }
    }
}
