package com.ajx.botforge.qq

import java.util.Locale

enum class FileType(val code: Int) {
    IMAGE(1),
    VIDEO(2),
    VOICE(3),
    FILE(4)
}

object MediaUpload {

    const val MAX_NAME_LEN = 100

    private const val MB = 1024L * 1024L

    private const val IMAGE_MAX = 10L * MB

    private const val VIDEO_MAX = 30L * MB

    private const val VOICE_MAX = 2L * MB

    private const val FILE_MAX = 100L * MB

    private val IMAGE_EXT = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "heic", "heif")

    private val VIDEO_EXT = setOf("mp4", "mov", "m4v", "avi", "mkv", "flv")

    private val VOICE_EXT = setOf("silk", "slk", "amr", "mp3", "wav", "m4a", "ogg")

    private val MIME_BY_EXT = mapOf(
        "png" to "image/png",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "gif" to "image/gif",
        "webp" to "image/webp",
        "bmp" to "image/bmp",
        "heic" to "image/heic",
        "heif" to "image/heif",
        "mp4" to "video/mp4",
        "mov" to "video/quicktime",
        "m4v" to "video/x-m4v",
        "silk" to "audio/silk",
        "slk" to "audio/silk",
        "amr" to "audio/amr",
        "mp3" to "audio/mpeg",
        "wav" to "audio/wav",
        "m4a" to "audio/mp4",
        "ogg" to "audio/ogg",
        "txt" to "text/plain",
        "md" to "text/markdown",
        "csv" to "text/csv",
        "json" to "application/json",
        "xml" to "application/xml",
        "pdf" to "application/pdf",
        "zip" to "application/zip",
        "rar" to "application/vnd.rar",
        "7z" to "application/x-7z-compressed",
        "apk" to "application/vnd.android.package-archive"
    )

    fun inferFileType(fileName: String, mime: String?): FileType {
        when (extensionOf(fileName)) {
            in IMAGE_EXT -> return FileType.IMAGE
            in VIDEO_EXT -> return FileType.VIDEO
            in VOICE_EXT -> return FileType.VOICE
        }

        val m = mime?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when {
            m.startsWith("image/") -> FileType.IMAGE
            m.startsWith("video/") -> FileType.VIDEO
            m.startsWith("audio/") -> FileType.VOICE
            else -> FileType.FILE
        }
    }

    fun inferMime(fileName: String): String =
        MIME_BY_EXT[extensionOf(fileName)] ?: "application/octet-stream"

    fun checkSize(type: FileType, bytes: Long): String? {
        if (bytes <= 0L) return "文件内容为空（0 字节）"
        val limit = limitOf(type)
        if (bytes <= limit) return null

        return "文件过大：${humanSize(bytes)} 超过${labelOf(type)}上限 ${humanSize(limit)}" +
            "（实际 $bytes 字节 / 上限 $limit 字节；本地保守预检，需真机验证）"
    }

    fun sanitizeFileName(name: String): String {
        var s = name.substringAfterLast('/').substringAfterLast('\\')
        s = s.replace("..", "")
        s = s.filter { it.code >= 0x20 && it.code != 0x7F }
        s = s.trim()

        if (s.isEmpty() || s.all { it == '.' }) return "file"
        if (s.length <= MAX_NAME_LEN) return s
        val ext = extensionOf(s)
        if (ext.isEmpty()) return s.substring(0, MAX_NAME_LEN)
        val keep = MAX_NAME_LEN - ext.length - 1
        if (keep <= 0) return s.substring(0, MAX_NAME_LEN)
        return s.substring(0, keep) + "." + ext
    }

    fun limitOf(type: FileType): Long = when (type) {
        FileType.IMAGE -> IMAGE_MAX
        FileType.VIDEO -> VIDEO_MAX
        FileType.VOICE -> VOICE_MAX
        FileType.FILE -> FILE_MAX
    }

    private fun extensionOf(fileName: String): String {
        val base = fileName.substringAfterLast('/').substringAfterLast('\\')
        val dot = base.lastIndexOf('.')
        if (dot < 0 || dot == base.length - 1) return ""
        return base.substring(dot + 1).lowercase(Locale.ROOT)
    }

    private fun labelOf(type: FileType): String = when (type) {
        FileType.IMAGE -> "图片"
        FileType.VIDEO -> "视频"
        FileType.VOICE -> "语音"
        FileType.FILE -> "文件"
    }

    private fun humanSize(bytes: Long): String =
        String.format(Locale.ROOT, "%.1fMB", bytes.toDouble() / (1024.0 * 1024.0))
}
