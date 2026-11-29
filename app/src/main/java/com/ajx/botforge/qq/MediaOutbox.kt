package com.ajx.botforge.qq

import com.ajx.botforge.App
import com.ajx.botforge.data.Logger
import java.io.File

object MediaOutbox {

    enum class Kind { IMAGE, FILE }

    data class Recipient(val scene: String, val openId: String) {
        companion object {

            fun of(scene: String, userOpenId: String, groupOpenId: String): Recipient? {
                val openId = when (scene) {
                    "group" -> groupOpenId
                    "c2c" -> userOpenId
                    else -> ""
                }
                return if (openId.isEmpty()) null else Recipient(scene, openId)
            }
        }
    }

    data class Item(
        val file: File,
        val kind: Kind,
        val name: String,
        val createdAt: Long,
        val note: String,
        val to: Recipient?,
    )

    private const val TTL_MS: Long = 10 * 60 * 1000L

    private const val MAX_NAME = 120

    private val lock = Any()
    private val queue = ArrayList<Item>()

    private val bound = ThreadLocal<Recipient?>()

    private fun dir(): File = File(App.instance.cacheDir, "media_outbox")

    fun bindSession(scene: String, userOpenId: String, groupOpenId: String) {
        bound.set(Recipient.of(scene, userOpenId, groupOpenId))
    }

    private fun describe(to: Recipient?): String =
        if (to == null) "无归属" else "${to.scene}:${to.openId}"

    fun submit(bytes: ByteArray, fileName: String, kind: Kind, note: String = ""): String? {
        val now = System.currentTimeMillis()
        pruneExpired(now)
        val to = bound.get()
        val f = try {
            val d = dir()
            if (!d.exists() && !d.mkdirs()) {
                Logger.w("Media", "暂存目录创建失败: ${d.absolutePath}")
                return null
            }
            createUnique(d, sanitize(fileName))
        } catch (e: Exception) {

            Logger.w("Media", "创建暂存文件失败: ${e.message}")
            return null
        }
        try {
            f.writeBytes(bytes)
        } catch (e: Exception) {
            Logger.w("Media", "写入暂存文件失败: ${e.message}")
            runCatching { f.delete() }
            return null
        }
        synchronized(lock) { queue.add(Item(f, kind, f.name, now, note, to)) }
        if (to == null) {

            Logger.w("Media", "已登记待发文件 ${f.name} 但没有会话归属，不会被发出，等过期清理")
        } else {
            Logger.i("Media", "已登记待发文件 ${f.name}（${bytes.size} 字节）→ ${describe(to)}")
        }
        return f.name
    }

    fun pendingFor(to: Recipient, sinceMs: Long): List<Item> {
        pruneExpired()
        synchronized(lock) {
            val out = ArrayList<Item>()
            for (item in queue) {
                if (item.to != to) continue
                if (item.createdAt < sinceMs) continue
                out.add(item)
            }
            out.sortBy { it.createdAt }
            return out
        }
    }

    fun consume(item: Item) {
        synchronized(lock) { queue.remove(item) }
        runCatching { item.file.delete() }
    }

    fun pruneExpired(nowMs: Long = System.currentTimeMillis()) {
        val dead = ArrayList<Item>()
        synchronized(lock) {
            val iter = queue.iterator()
            while (iter.hasNext()) {
                val item = iter.next()
                if (nowMs - item.createdAt > TTL_MS) {
                    iter.remove()
                    dead.add(item)
                }
            }
        }
        if (dead.isEmpty()) return
        for (item in dead) {
            runCatching { item.file.delete() }
        }
        Logger.i("Media", "清理过期待发文件 ${dead.size} 个")
    }

    private fun createUnique(d: File, name: String): File {
        val first = File(d, name)
        if (first.createNewFile()) return first
        val stem = name.substringBeforeLast('.', name)
        val ext = if (name.contains('.')) "." + name.substringAfterLast('.') else ""
        var i = 1
        while (i < 1000) {
            val f = File(d, "$stem-$i$ext")
            if (f.createNewFile()) return f
            i++
        }

        val last = File(d, "$stem-${System.currentTimeMillis()}$ext")
        if (!last.createNewFile()) throw IllegalStateException("无法创建暂存文件：${last.name}")
        return last
    }

    private fun sanitize(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
        val sb = StringBuilder(base.length)
        for (ch in base) {
            val keep = ch.isLetterOrDigit() || ch == '.' || ch == '-' || ch == '_'
            sb.append(if (keep) ch else '_')
        }
        val stripped = sb.toString().trim().trimStart('.')
        val name = if (stripped.isEmpty()) "file" else stripped
        return if (name.length > MAX_NAME) name.take(MAX_NAME) else name
    }
}
