package com.askos.app.data

class FileEntry(
    val path: String,
    val size: Long,
    val modified: Long,
    val category: FileCategory,
) {
    val name: String get() = path.substringAfterLast('/')
    val parent: String get() = path.substringBeforeLast('/')
}

class FolderEntry(val path: String, val size: Long, val fileCount: Int) {
    val name: String get() = path.substringAfterLast('/')
    val parent: String get() = path.substringBeforeLast('/')
}

data class VolumeInfo(
    val path: String,
    val label: String,
    val totalBytes: Long,
    val freeBytes: Long,
) {
    val usedBytes: Long get() = totalBytes - freeBytes
}

class CategoryTotal(val category: FileCategory, val bytes: Long, val count: Int)

/** One finished scan. Immutable: deleting files produces a new instance via [without]. */
class ScanResult(
    val finishedAt: Long,
    val volumes: List<VolumeInfo>,
    val files: List<FileEntry>,
) {
    /** Every folder that contains files, keyed by path, with sizes including subfolders. */
    val folders: Map<String, FolderEntry> by lazy { buildFolders() }

    val largestFiles: List<FileEntry> by lazy { files.sortedByDescending { it.size }.take(LARGEST_LIMIT) }

    fun volumeOf(path: String): VolumeInfo? =
        volumes.firstOrNull { path == it.path || path.startsWith(it.path + "/") }

    fun scannedBytes(volume: VolumeInfo): Long =
        filesIn(volume).sumOf { it.size }

    fun categoryTotals(volume: VolumeInfo? = null): List<CategoryTotal> {
        val source = if (volume == null) files else filesIn(volume)
        return source.groupBy { it.category }
            .map { (category, list) -> CategoryTotal(category, list.sumOf { it.size }, list.size) }
            .sortedByDescending { it.bytes }
    }

    fun filesOf(category: FileCategory): List<FileEntry> =
        files.filter { it.category == category }.sortedByDescending { it.size }

    fun subfolders(path: String): List<FolderEntry> =
        folders.values.filter { it.parent == path }.sortedByDescending { it.size }

    fun filesDirectlyIn(path: String): List<FileEntry> =
        files.filter { it.parent == path }.sortedByDescending { it.size }

    fun oldFilesUnder(root: String, olderThan: Long): List<FileEntry> =
        files.filter { it.path.startsWith("$root/") && it.modified < olderThan }
            .sortedBy { it.modified }

    fun without(deleted: Set<String>, refreshedVolumes: List<VolumeInfo>): ScanResult =
        ScanResult(finishedAt, refreshedVolumes, files.filterNot { it.path in deleted })

    private fun filesIn(volume: VolumeInfo) = files.filter { it.path.startsWith(volume.path + "/") }

    private fun buildFolders(): Map<String, FolderEntry> {
        val sizes = HashMap<String, Long>()
        val counts = HashMap<String, Int>()
        for (file in files) {
            val root = volumeOf(file.path)?.path ?: continue
            var dir = file.parent
            // Credit the file to every ancestor folder up to (and including) the volume root.
            while (dir.length >= root.length) {
                sizes[dir] = (sizes[dir] ?: 0L) + file.size
                counts[dir] = (counts[dir] ?: 0) + 1
                if (dir == root) break
                dir = dir.substringBeforeLast('/')
            }
        }
        return sizes.mapValues { (path, size) -> FolderEntry(path, size, counts.getValue(path)) }
    }

    companion object {
        const val LARGEST_LIMIT = 300
    }
}
