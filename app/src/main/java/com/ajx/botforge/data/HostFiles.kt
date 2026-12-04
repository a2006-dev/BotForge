package com.ajx.botforge.data

import android.net.Uri
import android.provider.MediaStore
import com.ajx.botforge.App
import java.io.File

object HostFiles {

    data class Entry(val name: String, val size: Long, private val loader: () -> ByteArray?) {
        fun readBytes(): ByteArray? = runCatching { loader() }.getOrNull()
    }

    fun find(path: String): Entry? {
        if (path.isBlank()) return null
        val f = File(path)
        if (f.isFile && f.canRead()) {
            return Entry(f.name, f.length()) { f.readBytes() }
        }
        val uri = byData(path) ?: byName(f.name) ?: return null
        val ctx = App.instance
        return Entry(f.name, sizeOf(uri)) {
            ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }
    }

    private fun sizeOf(uri: Uri): Long = runCatching {
        App.instance.contentResolver.query(
            uri, arrayOf(MediaStore.MediaColumns.SIZE), null, null, null
        )?.use { c -> if (c.moveToFirst()) c.getLong(0) else -1L } ?: -1L
    }.getOrDefault(-1L)

    private fun byData(path: String): Uri? {
        val sel = MediaStore.MediaColumns.DATA + "=?"
        return query(sel, arrayOf(path))
    }

    private fun byName(name: String): Uri? {
        if (name.isEmpty()) return null
        val sel = MediaStore.MediaColumns.DISPLAY_NAME + "=?"
        return query(sel, arrayOf(name))
    }

    private fun query(sel: String, args: Array<String>): Uri? {
        val cols = arrayOf(MediaStore.MediaColumns._ID)
        val buckets = ArrayList<Uri>(4)
        @Suppress("DEPRECATION")
        buckets.add(MediaStore.Files.getContentUri("external"))
        buckets.add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        buckets.add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            buckets.add(MediaStore.Downloads.EXTERNAL_CONTENT_URI)
        }
        for (base in buckets) {
            val found = runCatching {
                App.instance.contentResolver.query(
                    base, cols, sel, args, MediaStore.MediaColumns.DATE_MODIFIED + " DESC"
                )?.use { c ->
                    if (c.moveToFirst()) Uri.withAppendedPath(base, c.getLong(0).toString()) else null
                }
            }.getOrNull()
            if (found != null) return found
        }
        return null
    }
}