package com.ajx.botforge.qq

import com.ajx.botforge.App
import com.ajx.botforge.ai.tool.AskGate
import com.ajx.botforge.data.Logger
import com.ajx.botforge.ui.text.Txt
import java.io.File
import java.util.concurrent.atomic.AtomicLong

object MediaOutbox {

    enum class Kind { IMAGE, FILE }

    enum class State { PENDING, SENDING, SENT, FAILED }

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
        val requestId: String = "",
        var botId: String = "",
        var sourceMessageId: String = "",
        var state: State = State.PENDING,
        var failReason: String = ""
    )

    internal const val TTL_MS: Long = 10 * 60 * 1000L

    private const val MAX_NAME = 120

    private val lock = Any()
    private val queue = ArrayList<Item>()
    private val requestSeed = AtomicLong(0L)

    private val bound = ThreadLocal<Recipient?>()
    private val boundBot = ThreadLocal<String?>()
    private val boundMessage = ThreadLocal<String?>()

    private fun dir(): File = File(App.instance.cacheDir, "media_outbox")

    fun bindSession(
        scene: String,
        userOpenId: String,
        groupOpenId: String,
        botId: String = "",
        sourceMessageId: String = ""
    ) {
        bound.set(Recipient.of(scene, userOpenId, groupOpenId))
        boundBot.set(botId)
        boundMessage.set(sourceMessageId)
    }

    // 绑定是线程级的，用完必须解开，否则同线程下一轮的消息会沿用这里的接收方
    fun unbindSession() {
        bound.remove()
        boundBot.remove()
        boundMessage.remove()
    }

    private fun ambientRecipient(): Recipient? {
        val key = runCatching { AskGate.currentSession() }.getOrNull().orEmpty()
        val sep = key.indexOf(':')
        if (sep <= 0 || sep >= key.length - 1) return null
        val scene = key.substring(0, sep)
        if (scene != "group" && scene != "c2c") return null
        return Recipient(scene, key.substring(sep + 1))
    }

    private fun describe(to: Recipient?): String =
        if (to == null) "无归属" else "${to.scene}:${to.openId}"

    private fun newRequestId(now: Long): String = "req-$now-${requestSeed.incrementAndGet()}"

    fun submit(bytes: ByteArray, fileName: String, kind: Kind, note: String = ""): String? {
        val now = System.currentTimeMillis()
        pruneExpired(now)
        val to = bound.get() ?: ambientRecipient()
        val botId = boundBot.get().orEmpty()
        val sourceMessageId = boundMessage.get().orEmpty()
        val requestId = newRequestId(now)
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
        synchronized(lock) {
            queue.add(
                Item(
                    file = f,
                    kind = kind,
                    name = f.name,
                    createdAt = now,
                    note = note,
                    to = to,
                    requestId = requestId,
                    botId = botId,
                    sourceMessageId = sourceMessageId
                )
            )
        }
        if (to == null) {
            Logger.w("Media", "已登记待发文件 ${f.name} 但没有会话归属，等过期清理（$requestId）")
        } else {
            Logger.i(
                "Media",
                "已登记待发文件 ${f.name}（${bytes.size} 字节）→ ${describe(to)}（$requestId）"
            )
        }
        return f.name
    }

    fun claimFor(
        to: Recipient,
        requestId: String,
        botId: String = "",
        sinceMs: Long = 0L,
        sourceMessageId: String = ""
    ): List<Item> = claim(to, requestId, botId, sinceMs, sourceMessageId)

    fun claimAllFor(
        to: Recipient,
        botId: String = "",
        sinceMs: Long = 0L,
        sourceMessageId: String = ""
    ): List<Item> = claim(to, "", botId, sinceMs, sourceMessageId)

    private fun claim(
        to: Recipient,
        requestId: String,
        botId: String,
        sinceMs: Long,
        sourceMessageId: String
    ): List<Item> {
        pruneExpired()
        val out = ArrayList<Item>()
        synchronized(lock) {
            for (item in queue) {
                if (!claimInto(item, to, requestId, botId, sinceMs)) continue
                if (item.botId.isEmpty()) item.botId = botId
                if (item.sourceMessageId.isEmpty()) item.sourceMessageId = sourceMessageId
                out.add(item)
            }
            out.sortBy { it.createdAt }
        }
        return out
    }

    fun markSent(item: Item) {
        var done: Item? = null
        synchronized(lock) {
            val q = locate(item)
            if (q != null) {
                q.state = State.SENT
                q.failReason = ""
                queue.remove(q)
                done = q
            }
        }
        val f = done ?: return
        runCatching { f.file.delete() }
    }

    fun markFailed(item: Item, reason: String) {
        synchronized(lock) {
            val q = locate(item)
            if (q != null) applyFailure(q, reason)
        }
    }

    fun pruneExpired(nowMs: Long = System.currentTimeMillis()) {
        val dead = ArrayList<Item>()
        var stuckCount = 0
        synchronized(lock) {
            val iter = queue.iterator()
            while (iter.hasNext()) {
                val item = iter.next()
                if (withinTtl(item, nowMs)) continue
                iter.remove()
                dead.add(item)
                if (item.state == State.SENDING) stuckCount++
            }
        }
        if (dead.isEmpty()) return
        for (item in dead) {
            runCatching { item.file.delete() }
        }
        Logger.i("Media", "清理过期待发文件 ${dead.size} 个")
        if (stuckCount > 0) {
            Logger.w(
                "Media",
                String.format(Txt.MEDIA_PRUNE_STUCK_FMT, stuckCount, TTL_MS / 1000L)
            )
        }
    }

    internal fun matches(item: Item, to: Recipient, botId: String): Boolean {
        if (item.to != to) return false
        if (item.botId.isEmpty() || botId.isEmpty()) return true
        return item.botId == botId
    }

    internal fun claimable(
        item: Item,
        to: Recipient,
        requestId: String,
        botId: String,
        sinceMs: Long = 0L
    ): Boolean {
        if (item.state != State.PENDING) return false
        if (requestId.isNotEmpty() && item.requestId != requestId) return false
        if (sinceMs > 0L && item.createdAt < sinceMs) return false
        return matches(item, to, botId)
    }

    internal fun claimInto(
        item: Item,
        to: Recipient,
        requestId: String,
        botId: String,
        sinceMs: Long = 0L
    ): Boolean {
        if (!claimable(item, to, requestId, botId, sinceMs)) return false
        item.state = State.SENDING
        return true
    }

    internal fun applyFailure(item: Item, reason: String): State {
        item.state = State.FAILED
        item.failReason = if (reason.isBlank()) Txt.MEDIA_FAIL_NO_REASON else reason
        return item.state
    }

    internal fun withinTtl(item: Item, nowMs: Long): Boolean = nowMs - item.createdAt <= TTL_MS

    private fun locate(item: Item): Item? {
        for (q in queue) {
            if (q === item) return q
        }
        for (q in queue) {
            val sameKey = q.requestId == item.requestId &&
                q.createdAt == item.createdAt &&
                q.name == item.name
            if (sameKey) return q
        }
        return null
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