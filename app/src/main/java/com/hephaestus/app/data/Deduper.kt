package com.hephaestus.app.data

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Finds files with identical content, cheapest check first so most files are never read:
 *  1. only files sharing an exact size can be duplicates;
 *  2. of those, hash the first and last 64 KB;
 *  3. full SHA-256 only for files whose partial hashes still match.
 * Hashes from the previous scan are reused when a file's size and modified time are unchanged.
 */
class Deduper(private val onProgress: (ScanProgress) -> Unit) {

    suspend fun hash(files: List<FileEntry>, previous: ScanResult?): List<FileEntry> {
        val cached = previous?.files
            ?.filter { it.partialHash != null }
            ?.associateBy { it.path }
            .orEmpty()
        fun cachedFor(f: FileEntry) =
            cached[f.path]?.takeIf { it.size == f.size && it.modified == f.modified }

        val sameSize = files.filter { it.size >= MIN_SIZE }
            .groupBy { it.size }
            .values.filter { it.size > 1 }
        val candidates = sameSize.flatten()
        val totalBytes = candidates.sumOf { minOf(it.size, 2 * EDGE) }
        val updated = HashMap<String, FileEntry>()
        var doneBytes = 0L

        // Step 2: partial hashes.
        val partial = HashMap<String, String>()
        for (file in candidates) {
            currentCoroutineContext().ensureActive()
            partial[file.path] = cachedFor(file)?.partialHash ?: partialHash(file) ?: continue
            doneBytes += minOf(file.size, 2 * EDGE)
            if (partial.size % 20 == 0) onProgress(ScanProgress.hashing(files.size, doneBytes, totalBytes, file.path))
        }

        // Step 3: full hashes for files whose size and partial hash both match.
        val fullCandidates = candidates
            .filter { it.path in partial }
            .groupBy { it.size to partial.getValue(it.path) }
            .values.filter { it.size > 1 }
            .flatten()
        val fullTotal = fullCandidates.sumOf { it.size }
        var fullDone = 0L
        val full = HashMap<String, String>()
        for (file in fullCandidates) {
            currentCoroutineContext().ensureActive()
            // Files no bigger than both edges were read whole by the partial hash already.
            val hash = if (file.size <= 2 * EDGE) partial.getValue(file.path)
            else cachedFor(file)?.fullHash ?: fullHash(file) { read ->
                onProgress(ScanProgress.hashing(files.size, fullDone + read, fullTotal, file.path))
            }
            fullDone += file.size
            if (hash != null) full[file.path] = hash
        }

        for (file in candidates) {
            val p = partial[file.path] ?: continue
            updated[file.path] = file.withHashes(p, full[file.path])
        }
        return files.map { updated[it.path] ?: it }
    }

    private fun partialHash(file: FileEntry): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        RandomAccessFile(file.path, "r").use { raf ->
            val buffer = ByteArray(EDGE.toInt())
            val headLength = raf.read(buffer)
            if (headLength > 0) digest.update(buffer, 0, headLength)
            if (file.size > 2 * EDGE) {
                raf.seek(file.size - EDGE)
                val tailLength = raf.read(buffer)
                if (tailLength > 0) digest.update(buffer, 0, tailLength)
            }
        }
        digest.digest().toHex()
    }.getOrNull()

    private suspend fun fullHash(file: FileEntry, onRead: (Long) -> Unit): String? {
        val digest = MessageDigest.getInstance("SHA-256")
        return runCatching {
            File(file.path).inputStream().buffered(BUFFER).use { input ->
                val buffer = ByteArray(BUFFER)
                var total = 0L
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                    total += read
                    if (total % PROGRESS_EVERY < BUFFER) onRead(total)
                }
            }
            digest.digest().toHex()
        }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else null }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    companion object {
        /** Smaller files are skipped: they free little space and are mostly app clutter. */
        const val MIN_SIZE = 100L * 1024
        private const val EDGE = 64L * 1024
        private const val BUFFER = 256 * 1024
        private const val PROGRESS_EVERY = 8L * 1024 * 1024
    }
}
