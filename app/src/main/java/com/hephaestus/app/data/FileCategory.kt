package com.hephaestus.app.data

enum class FileCategory(val label: String) {
    VIDEO("Videos"),
    IMAGE("Images"),
    AUDIO("Audio"),
    DOCUMENT("Documents"),
    ARCHIVE("Archives"),
    APK("APKs"),
    OTHER("Other");

    companion object {
        private val byExtension: Map<String, FileCategory> = buildMap {
            fun put(category: FileCategory, vararg extensions: String) =
                extensions.forEach { put(it, category) }
            put(VIDEO, "mp4", "mkv", "webm", "mov", "avi", "3gp", "3g2", "m4v", "ts", "flv", "wmv", "mpg", "mpeg")
            put(IMAGE, "jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "avif", "dng", "raw", "svg", "tif", "tiff")
            put(AUDIO, "mp3", "m4a", "aac", "ogg", "opus", "flac", "wav", "amr", "wma", "mid", "midi")
            put(DOCUMENT, "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "txt", "md", "rtf", "csv", "epub", "html", "htm", "json", "xml")
            put(ARCHIVE, "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "zst")
            put(APK, "apk", "apks", "xapk", "apkm")
        }

        fun of(fileName: String): FileCategory {
            val dot = fileName.lastIndexOf('.')
            if (dot < 0 || dot == fileName.length - 1) return OTHER
            return byExtension[fileName.substring(dot + 1).lowercase()] ?: OTHER
        }
    }
}
