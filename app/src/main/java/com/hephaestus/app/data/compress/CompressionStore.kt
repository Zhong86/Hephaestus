package com.hephaestus.app.data.compress

import com.hephaestus.app.data.FileCategory
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

enum class ItemStatus { QUEUED, DONE, FAILED }

/** One file in a compression batch. The copy waits in [copyPath] until the user reviews it. */
data class CompressionItem(
    val id: Long,
    val originalPath: String,
    val originalSize: Long,
    val originalModified: Long,
    val copyPath: String,
    val estimatedBytes: Long,
    val status: ItemStatus = ItemStatus.QUEUED,
    val copySize: Long = 0,
    val error: String? = null,
) {
    val name: String get() = originalPath.substringAfterLast('/')
    val category: FileCategory get() = FileCategory.of(name)
    val savedBytes: Long get() = originalSize - copySize
    /** A copy that isn't smaller is flagged and starts out rejected. */
    val worthKeeping: Boolean get() = status == ItemStatus.DONE && copySize < originalSize
}

/** Keeps the current batch on disk so unfinished reviews survive the app being closed. */
class CompressionStore(private val file: File) {

    fun save(preset: CompressionPreset, items: List<CompressionItem>) {
        val json = JSONObject()
            .put("preset", preset.name)
            .put("items", JSONArray(items.map { it.toJson() }))
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(json.toString())
        temp.renameTo(file)
    }

    fun load(): Pair<CompressionPreset, List<CompressionItem>>? = runCatching {
        if (!file.exists()) return null
        val json = JSONObject(file.readText())
        val items = json.getJSONArray("items")
        CompressionPreset.valueOf(json.getString("preset")) to List(items.length()) { items.getJSONObject(it).toItem() }
    }.getOrNull()

    fun clear() {
        file.delete()
    }

    private fun CompressionItem.toJson() = JSONObject()
        .put("id", id)
        .put("originalPath", originalPath)
        .put("originalSize", originalSize)
        .put("originalModified", originalModified)
        .put("copyPath", copyPath)
        .put("estimatedBytes", estimatedBytes)
        .put("status", status.name)
        .put("copySize", copySize)
        .put("error", error ?: JSONObject.NULL)

    private fun JSONObject.toItem() = CompressionItem(
        id = getLong("id"),
        originalPath = getString("originalPath"),
        originalSize = getLong("originalSize"),
        originalModified = getLong("originalModified"),
        copyPath = getString("copyPath"),
        estimatedBytes = getLong("estimatedBytes"),
        status = ItemStatus.valueOf(getString("status")),
        copySize = getLong("copySize"),
        error = if (isNull("error")) null else getString("error"),
    )
}
