package com.ajx.botforge.qq

import android.content.Context
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.service.BotService

object BotManager {

    private val clients = mutableMapOf<String, BotClient>()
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
        val bots = Config.loadBots()
            .filter { it.enabled && it.appId.isNotBlank() && it.appSecret.isNotBlank() }
        if (bots.isEmpty()) {
            Logger.w("Manager", "没有可用的 Bot 配置，请先在界面添加")
            return
        }

        bots.forEach { cfg ->
            if (clients.containsKey(cfg.id)) return@forEach
            val c = BotClient(cfg) { ev ->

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
            clients[cfg.id] = c
            c.start()
            Logger.i("Manager", "启动 Bot: ${cfg.name} (${cfg.appId})")
        }
        BotService.instance?.updateStatus(summary().text)
    }

    fun stop() {
        clients.values.forEach { it.stop() }
        clients.clear()
        BotStatusRegistry.clear()
        BotService.instance?.updateStatus("已停止")
    }

    fun reload(ctx: Context) {
        Logger.i("Manager", "重新加载所有 Bot")
        stop()
        start(ctx)
    }

    fun count(): Int = clients.size

    fun onlineCount(): Int = clients.keys.count { id ->
        BotStatusRegistry.get(id)?.state?.isOnline == true
    }

    fun summary(): Summary {
        val states = clients.keys.mapNotNull { BotStatusRegistry.get(it)?.state }
        return Summary(
            loaded = clients.size,
            online = states.count { it == BotConnState.CONNECTED },
            connecting = states.count {
                it == BotConnState.CONNECTING || it == BotConnState.AUTHENTICATING
            },
            reconnecting = states.count { it == BotConnState.RECONNECTING },
            error = states.count { it == BotConnState.ERROR },
            stopped = states.count { it == BotConnState.STOPPED } +
                (clients.size - states.size)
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

    fun states(): List<BotConnectionState> =
        clients.keys.mapNotNull { BotStatusRegistry.get(it) }
}
