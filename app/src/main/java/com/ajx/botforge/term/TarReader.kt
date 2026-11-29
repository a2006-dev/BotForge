package com.ajx.botforge.term

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream

internal class TarReader(private val input: InputStream) {

    private companion object {
        const val BLOCK = 512
        const val TYPE_FILE = '0'.code.toByte()
        const val TYPE_FILE_OLD = 0.toByte()
        const val TYPE_SYMLINK = '2'.code.toByte()
        const val TYPE_DIR = '5'.code.toByte()
        const val TYPE_LONGNAME = 'L'.code.toByte()
        const val TYPE_PAX = 'x'.code.toByte()
        const val TYPE_PAX_GLOBAL = 'g'.code.toByte()
    }

    class Entry(
        val name: String,
        val size: Long,
        val type: Byte,
        val linkName: String,
        val mode: Int
    ) {
        val isDirectory: Boolean get() = type == TYPE_DIR || name.endsWith("/")
        val isSymlink: Boolean get() = type == TYPE_SYMLINK
        val isFile: Boolean get() = type == TYPE_FILE || type == TYPE_FILE_OLD
    }

    private var bodyLeft = 0L
    private var currentSize = 0L
    private var pendingLongName: String? = null

    fun nextEntry(): Entry? {
        finishEntry()
        while (true) {
            val header = readBlock() ?: return null
            if (header.all { it == 0.toByte() }) return null

            val size = parseOctal(header, 124, 12)
            val type = header[156]
            val rawName = readString(header, 0, 100)
            val mode = parseOctal(header, 100, 8).toInt()
            val linkName = readString(header, 157, 100)

            when (type) {
                TYPE_LONGNAME -> {
                    pendingLongName = readAllBody(size).trimEnd('\u0000')
                    continue
                }
                TYPE_PAX, TYPE_PAX_GLOBAL -> {
                    readAllBody(size).lineSequence()
                        .firstOrNull { it.startsWith("path=") }
                        ?.let { pendingLongName = it.removePrefix("path=").trim() }
                    continue
                }
                else -> {
                    val name = (pendingLongName ?: rawName).removePrefix("./")
                    pendingLongName = null
                    currentSize = size
                    bodyLeft = if (type == TYPE_DIR) 0 else size
                    return Entry(name, size, type, linkName, mode)
                }
            }
        }
    }

    fun copyBody(out: OutputStream): Long {
        var written = 0L
        val buf = ByteArray(32 * 1024)
        while (bodyLeft > 0) {
            val n = input.read(buf, 0, minOf(buf.size.toLong(), bodyLeft).toInt())
            if (n < 0) break
            out.write(buf, 0, n)
            bodyLeft -= n
            written += n
        }
        return written
    }

    private fun finishEntry() {
        if (currentSize <= 0 && bodyLeft <= 0) return
        skipFully(bodyLeft)
        bodyLeft = 0
        val consumed = currentSize
        val pad = (BLOCK - (consumed % BLOCK)) % BLOCK
        skipFully(pad)
        currentSize = 0
    }

    private fun readAllBody(size: Long): String {
        val out = ByteArrayOutputStream()
        var left = size
        val buf = ByteArray(16 * 1024)
        while (left > 0) {
            val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
            if (n < 0) break
            out.write(buf, 0, n)
            left -= n
        }
        skipFully((BLOCK - (size % BLOCK)) % BLOCK)
        return out.toString("UTF-8")
    }

    private fun readBlock(): ByteArray? {
        val buf = ByteArray(BLOCK)
        var read = 0
        while (read < BLOCK) {
            val n = input.read(buf, read, BLOCK - read)
            if (n < 0) return if (read == 0) null else buf
            read += n
        }
        return buf
    }

    private fun skipFully(n: Long) {
        if (n <= 0) return
        var left = n
        val buf = ByteArray(BLOCK)
        while (left > 0) {
            val k = input.read(buf, 0, minOf(BLOCK.toLong(), left).toInt())
            if (k < 0) return
            left -= k
        }
    }

    private fun readString(b: ByteArray, off: Int, len: Int): String {
        var end = off
        while (end < off + len && b[end] != 0.toByte()) end++
        return String(b, off, end - off, Charsets.UTF_8)
    }

    private fun parseOctal(b: ByteArray, off: Int, len: Int): Long {
        if (b[off].toInt() and 0x80 != 0) {
            var v = 0L
            for (i in 1 until len) v = (v shl 8) or (b[off + i].toLong() and 0xFF)
            return v
        }
        var v = 0L
        for (i in off until off + len) {
            val c = b[i].toInt()
            if (c == 0 || c == ' '.code) continue
            if (c < '0'.code || c > '7'.code) continue
            v = v * 8 + (c - '0'.code)
        }
        return v
    }
}