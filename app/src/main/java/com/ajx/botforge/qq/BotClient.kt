package com.ajx.botforge.qq

import com.ajx.botforge.data.Config
import com.ajx.botforge.data.FriendRegistry
import com.ajx.botforge.data.GroupRegistry
import com.ajx.botforge.data.Logger
import com.ajx.botforge.data.MemberRegistry
import com.ajx.botforge.plugin.PluginHooks
import com.ajx.botforge.ui.text.Txt
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

class BotClient(
    private val cfg: Config.Bot,
    private val handler: (Event) -> Unit
) {
    data class Event(
        val scene: String,
        val groupOpenId: String,
        val userOpenId: String,
        val messageId: String,
        val content: String,
        val raw: JSONObject,

        val images: List<String> = emptyList(),

        val atMe: Boolean = false
    )

    private class Gen(
        val id: Long,
        val ws: WsClient
    ) {
        @Volatile var heartbeatThread: Thread? = null
        @Volatile var sessionId: String = ""
        @Volatile var seq: Int = 0
        @Volatile var interval: Long = 41_250L
        @Volatile var lastAckAt: Long = 0L
        @Volatile var lastSendAt: Long = 0L
        @Volatile var missedAck: Int = 0

        @Volatile var ready: Boolean = false
        @Volatile var connectedAt: Long = 0L

        val aborted = AtomicBoolean(false)
    }

    private val session = QqApi.Session(cfg.appId, cfg.appSecret)
    private val genSeq = AtomicLong(0L)

    @Volatile private var resumeSessionId: String = ""
    @Volatile private var resumeSeq: Int = 0

    @Volatile private var current: Gen? = null
    @Volatile private var runThread: Thread? = null
    @Volatile private var running = false

    private val stableMs = 60_000L

    private val maxBackoffMs = 60_000L
    private val baseBackoffMs = 3_000L

    private val seenTtlMs = 10 * 60_000L

    private val batchMaxMs = 6_000L

    private class Batch(
        val firstAt: Long,
        val events: MutableList<Event> = mutableListOf(),
        var lastAt: Long = firstAt
    )

    private val batches = java.util.concurrent.ConcurrentHashMap<String, Batch>()

    private val batchScheduler = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "group-batch-${cfg.appId}").also { it.isDaemon = true }
    }

    private val seen = object : LinkedHashMap<String, Long>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean =
            size > 400
    }

    /** 已按艾特处理过的消息 id，同样用 LRU，防止同一条 @ 事件重复回。 */
    private val atSeen = object : LinkedHashMap<String, Long>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean =
            size > 200
    }

    fun start() {
        if (running) return
        running = true
        publish(BotConnState.CONNECTING)
        runThread = Thread({ loop() }, "bot-${cfg.appId}").also { it.start() }
        Logger.i("Bot", "启动 ${cfg.name}")
    }

    fun stop() {
        running = false
        val g = current
        g?.aborted?.set(true)
        g?.heartbeatThread?.interrupt()

        runCatching { g?.ws?.close() }
        runCatching { runThread?.interrupt() }
        flushAllBatches()
        runCatching { batchScheduler.shutdownNow() }
        current = null
        publish(BotConnState.STOPPED)
        Logger.i("Bot", "${cfg.name} 已停止")
    }

    fun isRunning() = running

    fun isOnline(): Boolean = current?.ready == true

    fun displayName(): String = current?.let { botNameCache } ?: cfg.name

    @Volatile private var botNameCache: String = ""

    /** READY 里拿到的机器人自身 openid，用于 mentions 缺失时兜底识别 @ 自己。 */
    @Volatile private var botOpenIdCache: String = ""

    private fun loop() {
        var backoff = baseBackoffMs
        var reconnectCount = 0

        while (running) {
            val startedAt = System.currentTimeMillis()
            var cleanExit = false
            try {
                connectAndListen()

                cleanExit = true
            } catch (e: InterruptedException) {
                if (!running) break
                Logger.e("Bot", "${cfg.name} 连接被中断")
            } catch (e: Exception) {
                if (!running) break
                val kind = classify(e)
                publishError("${kind}: ${e.message ?: e.javaClass.simpleName}")
                Logger.e("Bot", "${cfg.name} 【$kind】${e.message ?: e.javaClass.simpleName}")
            }

            if (!running) break

            val lived = System.currentTimeMillis() - startedAt

            if (cleanExit && lived >= stableMs) {
                backoff = baseBackoffMs
                reconnectCount = 0
            } else {
                reconnectCount++
            }

            val jitter = (0..(backoff / 4)).random()
            val wait = min(backoff, maxBackoffMs) + jitter
            publishState(BotConnState.RECONNECTING, reconnectCount = reconnectCount)
            Logger.w(
                "Bot",
                "${cfg.name} ${wait}ms 后重连（第 ${reconnectCount} 次，上次存活 ${lived}ms）"
            )
            sleepQuiet(wait)
            backoff = (backoff * 2).coerceAtMost(maxBackoffMs)
        }

        current = null
        if (!running) publish(BotConnState.STOPPED)
        Logger.i("Bot", "${cfg.name} 循环结束")
    }

    private fun classify(e: Throwable): String {
        val msg = (e.message ?: "").lowercase()
        return when {
            e is java.net.UnknownHostException -> "DNS 解析失败"
            e is java.net.ConnectException -> "TCP 建连失败"
            e is java.net.SocketTimeoutException ->
                if (msg.contains("handshake") || msg.contains("握手")) "握手超时" else "读取超时"
            e is javax.net.ssl.SSLException -> "TLS 握手失败"
            msg.contains("握手失败") -> "WebSocket 握手失败"
            msg.contains("未收到 hello") -> "HELLO 超时"
            msg.contains("首个包不是 hello") -> "HELLO 协议异常"
            msg.contains("socket closed") || msg.contains("socket is closed") -> "连接被关闭"
            e is java.io.EOFException -> "连接被对端关闭"
            e is java.io.IOException -> "网络 IO 异常"
            else -> "未知异常"
        }
    }

    private fun logError(gen: Long, state: String, e: Throwable, reconnect: Int = 0) {
        val kind = com.ajx.botforge.data.ErrorTaxonomy.classify(e)
        val text = com.ajx.botforge.data.ErrorTaxonomy.describe(
            botName = cfg.name,
            generation = gen,
            state = state,
            kind = kind,
            e = e,
            reconnectCount = reconnect
        )
        Logger.e("Bot", text)
    }

    private fun connectAndListen() {
        val gatewayUrl = QqApi.gateway(session)
        val uri = URI(gatewayUrl)
        val host = uri.host ?: "api.sgroup.qq.com"
        val path = uri.path.ifEmpty { "/websocket" }
        val port = if (uri.port > 0) uri.port else 443

        publishState(BotConnState.CONNECTING)
        Logger.i("Bot", "连接网关 $host:$port$path")

        val id = genSeq.incrementAndGet()
        val ws = WsClient(host, port, path) { Logger.i("Bot", "[g$id] $it") }

        val g = Gen(id, ws)

        g.sessionId = resumeSessionId
        g.seq = resumeSeq
        current = g

        try {
            ws.connect(
                connectTimeoutMs = 15_000,
                handshakeTimeoutMs = 20_000,
                readIdleTimeoutMs = 60_000
            )

            val hello = when (val r = ws.readMessage(30_000)) {
                is WsClient.ReadResult.Message -> r.text
                WsClient.ReadResult.Idle -> throw IllegalStateException("未收到 HELLO")
                WsClient.ReadResult.Closed -> throw IllegalStateException("未收到 HELLO，连接已断")
            }
            val helloObj = JSONObject(hello)
            val op = helloObj.optInt("op", -1)
            if (op != 10) throw IllegalStateException("首个包不是 HELLO: op=$op")

            val raw = helloObj.optJSONObject("d")?.optLong("heartbeat_interval", 41_250L) ?: 41_250L
            g.interval = raw.coerceIn(5_000L, 300_000L)
            Logger.i("Bot", "心跳间隔 ${g.interval}ms（服务端下发 ${raw}ms）")
            publishState(BotConnState.AUTHENTICATING, heartbeatInterval = g.interval)

            identify(g)

            startHeartbeat(g)

            while (running && !g.aborted.get() && isCurrent(g)) {
                when (val r = ws.readMessage(idleTimeoutFor(g))) {
                    is WsClient.ReadResult.Message -> dispatch(g, r.text)
                    WsClient.ReadResult.Idle -> {
                        if (!ws.isAlive()) throw IllegalStateException("连接已关闭")
                    }
                    WsClient.ReadResult.Closed -> {
                        Logger.w("Bot", "${cfg.name} 连接关闭（代次 $id）")
                        return
                    }
                }
            }
        } finally {
            g.heartbeatThread?.interrupt()
            runCatching { ws.close() }
            if (isCurrent(g)) {
                current = null
                publishState(BotConnState.RECONNECTING)
            }
        }
    }

    private fun idleTimeoutFor(g: Gen): Int =
        (g.interval * 2).coerceIn(30_000L, 180_000L).toInt()

    private fun isCurrent(g: Gen): Boolean = current?.id == g.id

    private fun identify(g: Gen) {
        QqApi.token(session)
        if (g.sessionId.isNotEmpty() && g.seq > 0) {
            val p = JSONObject().apply {
                put("op", 6)
                put("d", JSONObject().apply {
                    put("token", "QQBot " + session.token)
                    put("session_id", g.sessionId)
                    put("seq", g.seq)
                })
            }
            g.ws.send(p.toString())
            Logger.i("Bot", "发送续连包 seq=${g.seq}")
        } else {
            val p = JSONObject().apply {
                put("op", 2)
                put("d", JSONObject().apply {
                    put("token", "QQBot " + session.token)
                    put("intents", cfg.computedIntents)
                    put("shard", org.json.JSONArray().put(0).put(1))
                    put("properties", JSONObject().apply {
                        put("\$os", "Android")
                        put("\$browser", "BotForge")
                        put("\$device", "android")
                    })
                })
            }
            g.ws.send(p.toString())
            Logger.i("Bot", "发送鉴权包 intents=${cfg.computedIntents}")
        }
    }

    private fun startHeartbeat(g: Gen) {
        g.heartbeatThread = Thread({
            var first = true
            g.lastAckAt = System.currentTimeMillis()
            while (running && !g.aborted.get() && isCurrent(g) && g.ws.isAlive()) {
                if (!first) sleepQuiet(g.interval)
                first = false
                if (!running || g.aborted.get() || !isCurrent(g) || !g.ws.isAlive()) break

                if (g.missedAck >= maxMissedAck) {
                    Logger.w(
                        "Bot",
                        "${cfg.name} 连续 ${g.missedAck} 次心跳无 ACK，" +
                                "距上次 ACK ${System.currentTimeMillis() - g.lastAckAt}ms，主动重连"
                    )
                    runCatching { g.ws.close() }
                    break
                }

                val sinceAck = System.currentTimeMillis() - g.lastAckAt
                if (sinceAck > g.interval * 2 + 3_000L) {
                    g.missedAck++
                    Logger.w("Bot", "${cfg.name} 心跳 ACK 延迟 ${sinceAck}ms（miss=${g.missedAck}）")
                }

                val ok = runCatching {
                    val p = JSONObject().apply {
                        put("op", 1)
                        if (g.seq > 0) put("d", g.seq)
                    }
                    g.lastSendAt = System.currentTimeMillis()
                    g.ws.send(p.toString())
                }.isSuccess
                if (!ok) break
            }
        }, "heartbeat-${cfg.appId}-${g.id}").also { it.isDaemon = true; it.start() }
    }

    private val maxMissedAck = 2

    private fun dispatch(g: Gen, text: String) {
        if (!isCurrent(g)) return

        val obj = try {
            JSONObject(text)
        } catch (e: Exception) {
            return
        }
        val op = obj.optInt("op", -1)
        if (obj.has("s")) {
            g.seq = obj.optInt("s", g.seq)

            resumeSeq = g.seq
        }

        when (op) {
            0 -> {
                val t = obj.optString("t", "")
                when (t) {
                    "READY" -> {
                        val d = obj.optJSONObject("d")
                        g.sessionId = d?.optString("session_id") ?: ""

                        resumeSessionId = g.sessionId
                        resumeSeq = g.seq
                        val user = d?.optJSONObject("user")
                        botNameCache = user?.optString("username") ?: cfg.name
                        botOpenIdCache = user?.optString("id") ?: ""
                        g.ready = true
                        g.connectedAt = System.currentTimeMillis()
                        Logger.i("Bot", "★ 已上线：$botNameCache (session=${g.sessionId.take(8)})")
                        publishState(BotConnState.CONNECTED, connectedAt = g.connectedAt)
                        reportStatus("$botNameCache 已上线")
                        runCatching { Config.clearIntentProbeFailed(cfg.id) }
                    }
                    "RESUMED" -> {
                        g.ready = true
                        g.connectedAt = System.currentTimeMillis()
                        Logger.i("Bot", "会话已恢复")
                        publishState(BotConnState.CONNECTED, connectedAt = g.connectedAt)
                    }
                    "GROUP_AT_MESSAGE_CREATE" -> onGroupMessage(obj, atMeEvent = true)
                    "GROUP_MESSAGE_CREATE" -> onGroupMessage(obj, atMeEvent = false)
                    "C2C_MESSAGE_CREATE" -> onC2cMessage(obj)
                    "GROUP_MEMBER_ADD" -> onGroupMemberAdd(obj)
                    "GROUP_MEMBER_REMOVE" -> onGroupMemberRemove(obj)
                    "GROUP_ADD_ROBOT" -> onGroupAddRobot(obj)
                    "GROUP_DEL_ROBOT" -> onGroupDelRobot(obj)
                    "FRIEND_ADD" -> onFriendAdd(obj)
                    "FRIEND_DEL" -> onFriendDel(obj)
                    "GROUP_MSG_RECEIVE" -> onGroupMsgSwitch(obj, on = true)
                    "GROUP_MSG_REJECT" -> onGroupMsgSwitch(obj, on = false)
                    "INTERACTION_CREATE" -> onInteractionCreate(obj)
                    else -> if (t.isNotEmpty()) Logger.i("Bot", "事件 $t（未处理）")
                }
            }
            11 -> {
                val now = System.currentTimeMillis()
                val latency = if (g.lastSendAt > 0) now - g.lastSendAt else -1L
                g.lastAckAt = now
                g.missedAck = 0
                publishState(BotConnState.CONNECTED, lastAckAt = now, ackLatency = latency)
            }
            7 -> {
                Logger.w("Bot", "${cfg.name} 收到服务端重连指令")
                g.ready = false
                runCatching { g.ws.close() }
            }
            9 -> {
                Logger.w("Bot", "${cfg.name} 会话失效，清空 session 重新鉴权")
                g.sessionId = ""
                g.seq = 0
                g.ready = false

                resumeSessionId = ""
                resumeSeq = 0
                if (cfg.memberEventEnabled) {
                    runCatching { Config.markIntentProbeFailed(cfg.id) }
                    reportStatus(Txt.MEMBER_EVENT_AUTH_HINT)
                }
                QqApi.token(session, force = true)
                runCatching { g.ws.close() }
            }
            else -> {}
        }
    }

    private fun publish(state: BotConnState) {
        val cur = BotStatusRegistry.get(cfg.id)
        BotStatusRegistry.publish(
            (cur ?: BotConnectionState(cfg.id, cfg.name)).copy(
                botId = cfg.id,
                botName = cfg.name,
                state = state,
                generation = current?.id ?: (cur?.generation ?: 0L)
            )
        )
    }

    private fun publishState(
        state: BotConnState,
        connectedAt: Long = 0L,
        heartbeatInterval: Long = 0L,
        lastAckAt: Long = 0L,
        ackLatency: Long = -1L,
        reconnectCount: Int = -1
    ) {
        val cur = BotStatusRegistry.get(cfg.id)
            ?: BotConnectionState(cfg.id, cfg.name)
        BotStatusRegistry.publish(
            cur.copy(
                botId = cfg.id,
                botName = cfg.name,
                state = state,
                generation = current?.id ?: cur.generation,
                connectedAt = if (connectedAt > 0) connectedAt else cur.connectedAt,
                heartbeatInterval = if (heartbeatInterval > 0) heartbeatInterval else cur.heartbeatInterval,
                lastAckAt = if (lastAckAt > 0) lastAckAt else cur.lastAckAt,
                lastHeartbeatAt = current?.lastSendAt ?: cur.lastHeartbeatAt,
                ackLatency = if (ackLatency >= 0) ackLatency else cur.ackLatency,
                reconnectCount = if (reconnectCount >= 0) reconnectCount else cur.reconnectCount,
                lastDisconnectAt = if (state == BotConnState.RECONNECTING)
                    System.currentTimeMillis() else cur.lastDisconnectAt,
                lastError = if (state == BotConnState.CONNECTED) null else cur.lastError
            )
        )
    }

    private fun publishError(msg: String) {
        val cur = BotStatusRegistry.get(cfg.id)
            ?: BotConnectionState(cfg.id, cfg.name)
        BotStatusRegistry.publish(
            cur.copy(
                botId = cfg.id,
                botName = cfg.name,
                state = BotConnState.ERROR,
                generation = current?.id ?: cur.generation,
                lastError = msg,
                lastDisconnectAt = System.currentTimeMillis()
            )
        )
    }

    private fun parseImages(d: JSONObject): List<String> {
        val arr = d.optJSONArray("attachments") ?: return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val a = arr.optJSONObject(i) ?: continue
            val type = a.optString("content_type", "")
            if (!type.startsWith("image/")) continue
            val url = a.optString("url", "")
            if (url.isNotEmpty()) out.add(url)
        }
        return out
    }

    /**
     * 全量模式（GROUP_MESSAGE_CREATE）下，@ 机器人不会单独推 GROUP_AT_MESSAGE_CREATE，
     * 正文里的 @ 会被替换成 <@openid> 占位符。官方在 d.mentions 里给了 is_you 标记，
     * 用它可以判断这条是不是 @ 了本机器人，不必知道机器人自己的 openid。
     */
    private fun mentionOfMe(d: JSONObject): String {
        val self = botOpenIdCache
        if (self.isNotEmpty() && d.optString("content").contains("<@" + self + ">")) return self

        val arr = d.optJSONArray("mentions") ?: return ""
        for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            if (!m.optBoolean("is_you", false)) continue
            if (m.optString("scope", "single") == "all") continue
            val oid = m.optString("member_openid").ifEmpty { m.optString("id") }
            if (oid.isNotEmpty()) return oid
        }
        return ""
    }

    private val AT_PLACEHOLDER = Regex("<@!?([^>]{1,64})>")

    /**
     * 把正文里的 <@openid> 换成昵称。
     *
     * 昵称来源是本地成员表（由群成员列表接口补全），查不到就退回 openid 尾号。
     * 不追求一次就准：接口没开白名单时确实没有昵称，但至少不能把整串 openid 丢给模型。
     */
    private fun resolveMentions(groupOpenId: String, text: String): String {
        if (text.isEmpty() || !text.contains("<@")) return text
        return AT_PLACEHOLDER.replace(text) { m ->
            val oid = m.groupValues[1].trim()
            if (oid.isEmpty()) return@replace "@"
            val name = runCatching {
                com.ajx.botforge.data.MemberRegistry
                    .member(cfg.id, groupOpenId, oid)?.displayName()
            }.getOrNull()
            val shown = name?.takeIf { it.isNotBlank() }
                ?: ("成员" + oid.takeLast(6))
            "@" + shown
        }
    }

    private fun onGroupMessage(obj: JSONObject, atMeEvent: Boolean) {
        val d = obj.optJSONObject("d") ?: return
        val groupOpenId = d.optString("group_openid")
        val msgId = d.optString("id")
        val rawContent = d.optString("content")
        val mine = mentionOfMe(d)
        val atMe = atMeEvent || mine.isNotEmpty()
        // 把 @ 本机器人的占位符号去掉，模型不该看到 <@openid>
        val stripped = if (mine.isEmpty()) rawContent.trim()
            else rawContent.replace("<@" + mine + ">", "").trim()
        // 剩下的 @ 是群里其他人。官方在正文里同样只给 <@openid>，
        // 直接交给模型它就只认识一串 id，既说不清是谁也照着 id 编回复。
        // 这里换成昵称，查不到才退回尾号，保证模型看到的永远是人能读的称呼。
        val named = resolveMentions(groupOpenId, stripped)
        // 只发了一个 @ 时正文会被清空，这里补一句，否则后面会当成空消息丢掉。
        val content = if (named.isEmpty() && atMe) Txt.MSG_AT_ONLY else named
        val author = d.optJSONObject("author")?.optString("member_openid") ?: ""
        val images = parseImages(d)

        if (msgId.isEmpty() || !isFresh(msgId, atMe)) return

        // 插件先拿到每一条群消息：群未配置或未启用 AI 时，群管仍要能看到。
        runCatching { PluginHooks.onGroupMessage(cfg, Event("group", groupOpenId, author, msgId, content, d, images, atMe)) }
            .onFailure { Logger.w("Plugin", "投递群消息事件失败：${it.message}") }

        if (content.isEmpty() && images.isEmpty()) return
        if (cfg.groups.none { it.groupOpenId == groupOpenId }) {
            Logger.i("Bot", "未配置的群 ${groupOpenId}，忽略")
            return
        }

        val ev = Event("group", groupOpenId, author, msgId, content, d, images, atMe)
        Logger.i(
            "Bot",
            "→ 群消息${if (atMe) "（艾特）" else ""} ${content.take(40)}" +
                (if (images.isNotEmpty()) " [图${images.size}]" else "")
        )
        if (!atMeEvent && atMe) Logger.i("Bot", "本条按 @ 占位符判为 @ 我")
        enqueue(ev, atMe)
    }

    private fun batchWindowOf(groupOpenId: String): Long {
        val ms = cfg.groups.firstOrNull { it.groupOpenId == groupOpenId }?.batchWindowMs ?: 0
        return if (ms <= 0) 0L else ms.coerceAtMost(batchMaxMs.toInt()).toLong()
    }

    private fun enqueue(ev: Event, atMe: Boolean) {
        val window = batchWindowOf(ev.groupOpenId)
        if (window <= 0L || atMe) {
            val pending = batches.remove(ev.groupOpenId)
            if (pending != null) dispatchBatch(pending.events + ev) else dispatchOne(ev)
            return
        }
        val now = System.currentTimeMillis()
        val batch = batches.compute(ev.groupOpenId) { _, cur ->
            val b = cur ?: Batch(now)
            synchronized(b) {
                b.events.add(ev)
                b.lastAt = now
            }
            b
        } ?: return
        val due = minOf(batch.lastAt + window, batch.firstAt + batchMaxMs)
        runCatching {
            batchScheduler.schedule(
                { flush(ev.groupOpenId) },
                (due - now).coerceAtLeast(0L),
                java.util.concurrent.TimeUnit.MILLISECONDS
            )
        }
    }

    private fun flush(groupOpenId: String) {
        val batch = batches.remove(groupOpenId) ?: return
        val events = synchronized(batch) { batch.events.toList() }
        if (events.isEmpty()) return
        dispatchBatch(events)
    }

    private fun flushAllBatches() {
        for (key in batches.keys.toList()) flush(key)
    }

    private fun dispatchBatch(events: List<Event>) {
        if (events.size == 1) {
            dispatchOne(events[0])
            return
        }
        val last = events.last()
        val merged = events
            .filter { it.content.isNotEmpty() }
            .joinToString("\n") { ev ->
                if (events.count { it.userOpenId == ev.userOpenId } > 1) ev.content
                else "${ev.userOpenId.takeLast(4)}：${ev.content}"
            }
        val mergedImages = events.flatMap { it.images }.distinct()
        // 引用回复要挂在「@ 我那条」上，而合并后的 messageId 原本取批次最后一条。
        // 如果 @ 我的不是最后一条，就会引用错消息，所以优先取带 atMe 的那条。
        val anchor = events.lastOrNull { it.atMe } ?: last
        Logger.i("Bot", "合并 ${events.size} 条群消息后处理（${last.groupOpenId}）")
        dispatchOne(
            anchor.copy(
                content = merged.ifEmpty { last.content },
                images = mergedImages,
                atMe = events.any { it.atMe }
            )
        )
    }

    private fun dispatchOne(ev: Event) {
        runCatching { handler(ev) }.onFailure {
            Logger.e("Bot", "处理异常：${it.message}")
        }
    }

    private fun onGroupMemberAdd(obj: JSONObject) {
        val d = obj.optJSONObject("d") ?: return
        val groupOpenId = d.optString("group_openid").trim()
        val memberOpenId = d.optString("member_openid").trim()
        if (groupOpenId.isEmpty() || memberOpenId.isEmpty()) return
        runCatching { MemberRegistry.noteMember(cfg.id, groupOpenId, memberOpenId) }
        Logger.i(
            "Bot",
            String.format(Txt.MEMBER_EVENT_ADDED_FMT, groupOpenId.takeLast(6), memberOpenId.takeLast(6))
        )
        runCatching { PluginHooks.onGroupMemberAdd(cfg, groupOpenId, memberOpenId) }
            .onFailure { Logger.w("Plugin", "投递入群事件失败：${it.message}") }
    }

    private fun onGroupMemberRemove(obj: JSONObject) {
        val d = obj.optJSONObject("d") ?: return
        val groupOpenId = d.optString("group_openid").trim()
        val memberOpenId = d.optString("member_openid").trim()
        if (groupOpenId.isEmpty() || memberOpenId.isEmpty()) return
        runCatching { MemberRegistry.markLeft(cfg.id, groupOpenId, memberOpenId) }
        Logger.i(
            "Bot",
            String.format(Txt.MEMBER_EVENT_REMOVED_FMT, groupOpenId.takeLast(6), memberOpenId.takeLast(6))
        )
    }

    private fun onGroupMsgSwitch(obj: JSONObject, on: Boolean) {
        val d = obj.optJSONObject("d") ?: return
        val groupOpenId = d.optString("group_openid").trim()
        val short = groupOpenId.takeLast(6)
        if (on) {
            Logger.i("Bot", String.format(Txt.GROUP_ALLMSG_ON_FMT, short))
        } else {
            Logger.w("Bot", String.format(Txt.GROUP_ALLMSG_OFF_FMT, short))
        }
        runCatching { GroupRegistry.noteAllMsg(cfg.id, groupOpenId, on) }
    }

    private fun onGroupAddRobot(obj: JSONObject) {
        val d = obj.optJSONObject("d") ?: return
        val groupOpenId = d.optString("group_openid").trim()
        val opMemberOpenId = d.optString("op_member_openid").trim()

        val saved = runCatching {
            GroupRegistry.noteMembership(
                botId = cfg.id,
                groupOpenId = groupOpenId,
                membership = GroupRegistry.Membership.JOINED,
                source = GroupRegistry.Source.GROUP_ADD_ROBOT,
                opMemberOpenId = opMemberOpenId
            )
        }.getOrDefault(false)

        val text = groupEventText(
            action = Txt.GROUP_ROBOT_ADDED,
            groupOpenId = groupOpenId,
            opMemberOpenId = opMemberOpenId,
            saved = saved
        )
        Logger.i("Bot", "★ $text")
        val known = cfg.groups.any { it.groupOpenId == groupOpenId }
        val notice = if (known) text else text + "；" + Txt.GROUP_ROBOT_ADDED_HINT
        reportStatus(notice)
    }

    private fun onGroupDelRobot(obj: JSONObject) {
        val d = obj.optJSONObject("d") ?: return
        val groupOpenId = d.optString("group_openid").trim()
        val opMemberOpenId = d.optString("op_member_openid").trim()

        val saved = runCatching {
            GroupRegistry.noteMembership(
                botId = cfg.id,
                groupOpenId = groupOpenId,
                membership = GroupRegistry.Membership.LEFT,
                source = GroupRegistry.Source.GROUP_DEL_ROBOT,
                opMemberOpenId = opMemberOpenId
            )
        }.getOrDefault(false)

        val text = groupEventText(
            action = Txt.GROUP_ROBOT_REMOVED,
            groupOpenId = groupOpenId,
            opMemberOpenId = opMemberOpenId,
            saved = saved
        )
        Logger.w("Bot", "★ $text")
        reportStatus(text)
    }

    private fun groupEventText(
        action: String,
        groupOpenId: String,
        opMemberOpenId: String,
        saved: Boolean
    ): String {
        val idText = if (groupOpenId.isNotEmpty())
            String.format(Txt.GROUP_EVENT_OPENID_FMT, action, groupOpenId)
        else
            String.format(Txt.GROUP_EVENT_NO_OPENID_FMT, action)
        val opText = if (opMemberOpenId.isNotEmpty())
            String.format(Txt.GROUP_EVENT_OP_MEMBER_FMT, opMemberOpenId)
        else
            Txt.GROUP_EVENT_OP_MEMBER_MISSING
        val regText = when {
            saved -> Txt.GROUP_EVENT_REGISTERED
            groupOpenId.isEmpty() -> Txt.GROUP_EVENT_REGISTER_SKIPPED
            else -> Txt.GROUP_EVENT_REGISTER_FAILED
        }
        return "$idText；$opText；$regText"
    }

    private fun friendOpenId(d: JSONObject): String =
        d.optString("openid").ifEmpty { d.optString("user_openid") }

    private fun onFriendAdd(obj: JSONObject) {
        val d = obj.optJSONObject("d") ?: return
        val oid = friendOpenId(d)
        Logger.i("Bot", "★ 有新好友添加机器人：OpenID = $oid")
        if (oid.isNotEmpty()) {
            runCatching {
                FriendRegistry.noteFriendEvent(
                    botId = cfg.id,
                    userOpenId = oid,
                    membership = FriendRegistry.Membership.FRIEND,
                    source = FriendRegistry.Source.FRIEND_ADD
                )
            }
            reportStatus("新好友：$oid")
        }
    }

    private fun onInteractionCreate(obj: JSONObject) {
        val d = obj.optJSONObject("d") ?: return
        val interactionId = d.optString("id")
        val data = d.optJSONObject("data") ?: return
        val resolved = data.optJSONObject("resolved")
        val buttonId = resolved?.optString("button_id")
            ?: data.optString("button_id")
        val userData = resolved?.optString("button_data")
            ?: data.optString("button_data")
        val scene = when (d.optInt("chat_type", 0)) {
            1, 2 -> "group"
            else -> if (d.optString("group_openid").isNotEmpty()) "group" else "c2c"
        }
        val groupOpenId = d.optString("group_openid")
        val userOpenId = d.optString("group_member_openid").ifEmpty { d.optString("user_openid") }
        val text = userData.ifEmpty { buttonId }
        Logger.i("Bot", "按钮交互 $interactionId scene=$scene data=${text.take(60)}")

        runCatching { QqApi.ackInteraction(session, interactionId, 0) }

        if (text.isEmpty()) return
        if (interactionId.isEmpty()) return
        synchronized(seen) {
            if (seen.containsKey(interactionId)) {
                Logger.i("Bot", "重复按钮交互，跳过")
                return
            }
            seen[interactionId] = System.currentTimeMillis()
        }
        val ev = Event(scene, groupOpenId, userOpenId, interactionId, text, d)
        runCatching {
            handler(ev)
        }.onFailure { Logger.e("Bot", "按钮交互处理异常：${it.message}") }
    }

    private fun onFriendDel(obj: JSONObject) {
        val d = obj.optJSONObject("d") ?: return
        val oid = friendOpenId(d)
        Logger.i("Bot", "好友删除：${oid.ifEmpty { "?" }}")
        if (oid.isNotEmpty()) {
            runCatching {
                FriendRegistry.noteFriendEvent(
                    botId = cfg.id,
                    userOpenId = oid,
                    membership = FriendRegistry.Membership.UNFRIENDED,
                    source = FriendRegistry.Source.FRIEND_DEL
                )
            }
            reportStatus("好友删除：$oid")
        }
    }

    private fun onC2cMessage(obj: JSONObject) {
        val d = obj.optJSONObject("d") ?: return
        val userOpenId = d.optJSONObject("author")?.optString("user_openid")
            ?: d.optString("user_openid")
        val msgId = d.optString("id")
        val content = d.optString("content").trim()
        val images = parseImages(d)

        if (!accept("c2c:$userOpenId", msgId, content, images.isNotEmpty())) return

        runCatching {
            FriendRegistry.noteC2cActivity(
                botId = cfg.id,
                userOpenId = userOpenId
            )
        }

        val ev = Event("c2c", "", userOpenId, msgId, content, d, images)
        Logger.i(
            "Bot",
            "→ 私聊消息 ${content.take(40)}${if (images.isNotEmpty()) " [图${images.size}]" else ""}"
        )
        runCatching { handler(ev) }.onFailure {
            Logger.e("Bot", "处理异常：${it.message}")
        }
    }

    private fun accept(key: String, msgId: String, content: String, hasImage: Boolean = false): Boolean {
        if (msgId.isEmpty()) return false
        if (content.isEmpty() && !hasImage) return false

        if (key.startsWith("c2c:")) return isFresh(msgId, atMe = false)

        if (cfg.groups.none { it.groupOpenId == key }) {
            Logger.i("Bot", "未配置的群 $key，忽略")
            return false
        }
        return isFresh(msgId, atMe = false)
    }

    private fun pruneSeen(now: Long) {
        synchronized(seen) {
            val it = seen.entries.iterator()
            while (it.hasNext()) {
                if (now - it.next().value > seenTtlMs) it.remove()
            }
            val at = atSeen.entries.iterator()
            while (at.hasNext()) {
                if (now - at.next().value > seenTtlMs) at.remove()
            }
        }
    }

    /**
     * 同一条 @ 消息 QQ 会同时推 GROUP_AT_MESSAGE_CREATE 和 GROUP_MESSAGE_CREATE，id 相同。
     * 先到的普通消息若把 id 占住，真正的 @ 事件就会被当成重复丢掉，
     * 结果开了「只回复艾特」之后永远不会回。带 atMe 的那份必须放行一次。
     */
    private fun isFresh(msgId: String, atMe: Boolean): Boolean {
        synchronized(seen) {
            pruneSeen(System.currentTimeMillis())
            val known = seen[msgId]
            if (known != null) {
                if (atMe && !atSeen.contains(msgId)) {
                    atSeen[msgId] = System.currentTimeMillis()
                    Logger.i("Bot", "该消息的 @ 事件后到，按艾特处理")
                    return true
                }
                Logger.i("Bot", "重复消息，跳过")
                return false
            }
            seen[msgId] = System.currentTimeMillis()
            if (atMe) atSeen[msgId] = System.currentTimeMillis()
        }
        return true
    }

    private fun reportStatus(s: String) {
        runCatching { com.ajx.botforge.service.BotService.instance?.updateStatus(s) }
    }

    private fun sleepQuiet(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (_: InterruptedException) {
        }
    }
}
