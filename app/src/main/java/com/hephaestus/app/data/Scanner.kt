package com.hephaestus.app.data

import android.os.Build
import com.hephaestus.app.data.compress.CompressionManager
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

data class ScanProgress(
    val filesFound: Int,
    val currentFolder: String,
    val phase: Phase = Phase.FINDING_FILES,
    val doneBytes: Long = 0,
    val totalBytes: Long = 0,
) {
    enum class Phase { FINDING_FILES, CHECKING_DUPLICATES }

    companion object {
        fun hashing(filesFound: Int, doneBytes: Long, totalBytes: Long, path: String) = ScanProgress(
            filesFound, path.substringBeforeLast('/'), Phase.CHECKING_DUPLICATES, doneBytes, totalBytes,
        )
    }
}

/** Walks every volume and collects all regular files. Call from a background dispatcher. */
class Scanner(private val onProgress: (ScanProgress) -> Unit) {

    suspend fun scan(volumes: List<VolumeInfo>): List<FileEntry> {
        val files = ArrayList<FileEntry>(50_000)
        for (volume in volumes) walk(File(volume.path), volume.path, files)
        onProgress(ScanProgress(files.size, ""))
        return files
    }

    private suspend fun walk(root: File, rootPath: String, out: MutableList<FileEntry>) {
        val pending = ArrayDeque<File>().apply { add(root) }
        while (pending.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val dir = pending.removeLast()
            if (isUnreadableAppData(dir.absolutePath, rootPath)) continue
            // Hephaestus's own staging folder holds copies awaiting review, not user files.
            if (dir.absolutePath == "$rootPath/${CompressionManager.STAGING_DIR}") continue
            val children = dir.listFiles() ?: continue
            val canonicalDir = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) dir.canonicalFile else null
            for (child in children) {
                if (isSymlink(child, canonicalDir)) continue
                if (child.isDirectory) {
                    pending.add(child)
                } else if (child.isFile) {
                    out += FileEntry(
                        path = child.absolutePath,
                        size = child.length(),
                        modified = child.lastModified(),
                        category = FileCategory.of(child.name),
                    )
                    if (out.size % PROGRESS_EVERY == 0) onProgress(ScanProgress(out.size, dir.absolutePath))
                }
            }
        }
    }

    // Android 11+ hides other apps' private folders even with All files access.
    private fun isUnreadableAppData(path: String, rootPath: String): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            (path == "$rootPath/Android/data" || path == "$rootPath/Android/obb")

    // Before Android 8 there is no Files API: a child is a link if resolving it
    // moves it out of its (already resolved) parent folder.
    private fun isSymlink(file: File, canonicalDir: File?): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Files.isSymbolicLink(file.toPath())
        } else {
            val inResolvedDir = File(checkNotNull(canonicalDir), file.name)
            runCatching { inResolvedDir.canonicalPath != inResolvedDir.absolutePath }.getOrDefault(false)
        }

    private companion object {
        const val PROGRESS_EVERY = 250
    }
}
