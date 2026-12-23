package com.hephaestus.app.data

import android.content.Context
import android.os.Environment
import android.os.StatFs
import java.io.File

object Volumes {
    /** Internal storage first, then any mounted SD card or USB drive. */
    fun list(context: Context): List<VolumeInfo> {
        val primary = Environment.getExternalStorageDirectory()
        val roots = mutableListOf(primary)
        // getExternalFilesDirs returns ".../Android/data/<pkg>/files" on each volume;
        // the volume root is everything before "/Android/data".
        context.getExternalFilesDirs(null).drop(1).filterNotNull().forEach { dir ->
            val root = dir.absolutePath.substringBefore("/Android/data", missingDelimiterValue = "")
            if (root.isNotEmpty()) roots += File(root)
        }
        return roots.mapIndexedNotNull { index, root ->
            runCatching {
                val stat = StatFs(root.absolutePath)
                VolumeInfo(
                    path = root.absolutePath,
                    label = if (index == 0) "Internal storage" else "SD card / USB (${root.name})",
                    totalBytes = stat.totalBytes,
                    freeBytes = stat.availableBytes,
                )
            }.getOrNull()
        }
    }
}
