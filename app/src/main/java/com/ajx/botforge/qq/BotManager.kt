package com.ajx.botforge.qq

import android.content.Context
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.LoadResult
import com.ajx.botforge.data.Logger
import com.ajx.botforge.service.BotService

object BotManager {

    private val clients = java.util.LinkedHashMap<String, BotClient>()
    private val snapshots = java.util.LinkedHashMap<String, Config.Bot>()
    private val lock = Any()
    private val applyLock = java.util.concurrent.locks.ReentrantLock()
    private var appCtx: Context? = null

    private val worker = java.util.concurrent.Executors.newFixedThreadPool(4) { r ->
        Thread(r, "msg-worker").also { it.isDaemon = true }
    }

    data class Summary(
        val loaded: Int,
        val online: Int,
        val connecting: Int,
        val reconnecting: Int,
        val error: Int,
        val stopped: Int
    ) {
        val hasAny: Boolean get() = loaded > 0

        val text: String
            get() = when {
                loaded == 0 -> "未运行"
                online == loaded -> "全部在线 · $online"
                online > 0 -> "部分在线 · $online/$loaded"
                reconnecting > 0 -> "重连中 · 0/$loaded 在线"
                connecting > 0 -> "连接中 · 0/$loaded 在线"
                error > 0 -> "异常 · 0/$loaded 在线"
                else -> "已停止"
            }
    }

    fun start(ctx: Context) {
        appCtx = ctx.applicationContext
        val loaded = Config.loadBotsResult()
        if (loaded !is LoadResult.Success) {
            val failure = loaded as LoadResult.Failure
            Logger.e("Manager", failure.error)
            return
        }
        val bots = (loaded as LoadResult.Success).data.filter { runnable(it) }
        if (bots.isEmpty()) {
            Logger.w("Manager", "没有可用的 Bot 配置，请先在界面添加")
            return
        }

        bots.forEach { cfg ->
            if (isRunning(cfg.id)) return@forEach
            startOne(cfg)
        }
        BotService.instance?.updateStatus(summary().text)
    }

    fun startOne(cfg: Config.Bot): Boolean {
        if (!runnable(cfg)) return false
        if (appCtx == null) {
            Logger.w("Manager", "appCtx 为空，无法启动单个 Bot: ${cfg.name}")
            return false
        }
        applyLock.lock()
        try {
            val old = synchronized(lock) { clients.remove(cfg.id) }
            synchronized(lock) { snapshots.remove(cfg.id) }
            old?.stop()
            BotStatusRegistry.remove(cfg.id)
            val c = createClient(cfg)
            synchronized(lock) {
                clients[cfg.id] = c
                snapshots[cfg.id] = cfg
            }
            c.start()
            Logger.i("Manager", "启动 Bot: ${cfg.name} (${cfg.appId})")
            BotService.instance?.updateStatus(summary().text)
            return true
        } finally {
            applyLock.unlock()
        }
    }

    fun stopOne(botId: String): Boolean {
        applyLock.lock()
        try {
            val old = synchronized(lock) { clients.remove(botId) }
            synchronized(lock) { snapshots.remove(botId) }
            if (old == null) return false
            old.stop()
            BotStatusRegistry.remove(botId)
            Logger.i("Manager", "已停止 Bot: $botId")
            BotService.instance?.updateStatus(summary().text)
            return true
        } finally {
            applyLock.unlock()
        }
    }

    fun stop() {
        applyLock.lock()
        try {
            val all = synchronized(lock) {
                val v = clients.values.toList()
                clients.clear()
                snapshots.clear()
                v
            }
            all.forEach { it.stop() }
        } finally {
            applyLock.unlock()
        }
        BotStatusRegistry.clear()
        BotService.instance?.updateStatus("已停止")
    }

    fun reload(ctx: Context) {
        Logger.i("Manager", "重新加载所有 Bot")
        stop()
        start(ctx)
    }

    fun reloadStored(): Boolean {
        val ctx = appCtx ?: return false
        reload(ctx)
        return true
    }

    fun isRunning(botId: String): Boolean = synchronized(lock) { clients.containsKey(botId) }

    fun snapshot(botId: String): Config.Bot? = synchronized(lock) { snapshots[botId] }

    fun isOnline(botId: String): Boolean = synchronized(lock) {
        clients[botId]?.isOnline() == true
    }

    fun isServiceReady(): Boolean = appCtx != null && BotService.instance != null

    fun count(): Int = synchronized(lock) { clients.size }

    fun onlineCount(): Int = synchronized(lock) {
        clients.keys.count { id -> BotStatusRegistry.get(id)?.state?.isOnline == true }
    }

    fun summary(): Summary {
        val ids = synchronized(lock) { clients.keys.toList() }
        val states = ids.mapNotNull { BotStatusRegistry.get(it)?.state }
        return Summary(
            loaded = ids.size,
            online = states.count { it == BotConnState.CONNECTED },
            connecting = states.count {
                it == BotConnState.CONNECTING || it == BotConnState.AUTHENTICATING
            },
            reconnecting = states.count { it == BotConnState.RECONNECTING },
            error = states.count { it == BotConnState.ERROR },
            stopped = states.count { it == BotConnState.STOPPED } +
                (ids.size - states.size)
        )
    }

    fun status(): String {
        val s = summary()
        return when {
            s.loaded == 0 -> "未运行"
            s.online == s.loaded -> "运行中 (${s.online} 在线)"
            s.online > 0 -> "部分在线 (${s.online}/${s.loaded})"
            s.reconnecting > 0 -> "重连中 (0/${s.loaded} 在线)"
            s.connecting > 0 -> "连接中 (0/${s.loaded} 在线)"
            s.error > 0 -> "异常 (0/${s.loaded} 在线)"
            else -> "已停止"
        }
    }

    fun states(): List<BotConnectionState> {
        val ids = synchronized(lock) { clients.keys.toList() }
        return ids.mapNotNull { BotStatusRegistry.get(it) }
    }

    private fun runnable(cfg: Config.Bot): Boolean =
        cfg.enabled && cfg.appId.isNotBlank() && cfg.appSecret.isNotBlank()

    private fun createClient(cfg: Config.Bot): BotClient = BotClient(cfg) { ev ->

        val ctx0 = appCtx
        if (ctx0 == null) {
            Logger.w("Manager", "appCtx 为空，丢弃消息")
        } else {
            worker.execute {
                runCatching { MessageHandler.handle(ctx0, cfg, ev) }
                    .onFailure { Logger.e("Manager", "处理异常: ${it.message}") }
            }
        }
    }
}