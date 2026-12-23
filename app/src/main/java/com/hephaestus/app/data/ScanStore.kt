package com.hephaestus.app.data

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/**
 * Saves the last scan to a compact binary file so the app opens instantly.
 * Folder sizes are not stored; they are rebuilt from the file list on load.
 */
class ScanStore(private val file: File) {

    fun save(result: ScanResult) {
        val temp = File(file.parentFile, file.name + ".tmp")
        DataOutputStream(BufferedOutputStream(temp.outputStream())).use { out ->
            out.writeInt(VERSION)
            out.writeLong(result.finishedAt)
            out.writeInt(result.volumes.size)
            for (v in result.volumes) {
                out.writeUTF(v.path)
                out.writeUTF(v.label)
                out.writeLong(v.totalBytes)
                out.writeLong(v.freeBytes)
            }
            out.writeInt(result.files.size)
            for (f in result.files) {
                out.writeUTF(f.path)
                out.writeLong(f.size)
                out.writeLong(f.modified)
                out.writeByte(f.category.ordinal)
                out.writeNullableUTF(f.partialHash)
                out.writeNullableUTF(f.fullHash)
            }
        }
        temp.renameTo(file)
    }

    fun load(): ScanResult? {
        if (!file.exists()) return null
        return runCatching {
            DataInputStream(BufferedInputStream(file.inputStream())).use { input ->
                val version = input.readInt()
                if (version !in 1..VERSION) return null
                val finishedAt = input.readLong()
                val volumes = List(input.readInt()) {
                    VolumeInfo(input.readUTF(), input.readUTF(), input.readLong(), input.readLong())
                }
                val categories = FileCategory.entries
                val files = List(input.readInt()) {
                    val entry = FileEntry(input.readUTF(), input.readLong(), input.readLong(), categories[input.readByte().toInt()])
                    // Version 1 files were saved before duplicate hashes existed.
                    if (version >= 2) entry.withHashes(input.readNullableUTF(), input.readNullableUTF()) else entry
                }
                ScanResult(finishedAt, volumes, files)
            }
        }.getOrNull()
    }

    private fun DataOutputStream.writeNullableUTF(value: String?) {
        writeBoolean(value != null)
        if (value != null) writeUTF(value)
    }

    private fun DataInputStream.readNullableUTF(): String? = if (readBoolean()) readUTF() else null

    private companion object {
        const val VERSION = 2
    }
}
