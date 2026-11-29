package com.ajx.botforge.qq

enum class BotConnState {
    STOPPED,
    CONNECTING,
    AUTHENTICATING,
    CONNECTED,
    RECONNECTING,
    ERROR;

    val isOnline: Boolean get() = this == CONNECTED

    val label: String
        get() = when (this) {
            STOPPED -> "已停止"
            CONNECTING -> "连接中"
            AUTHENTICATING -> "鉴权中"
            CONNECTED -> "在线"
            RECONNECTING -> "重连中"
            ERROR -> "异常"
        }
}

data class BotConnectionState(
    val botId: String,
    val botName: String,
    val state: BotConnState = BotConnState.STOPPED,

    val generation: Long = 0L,
    val connectedAt: Long = 0L,
    val lastHeartbeatAt: Long = 0L,
    val lastAckAt: Long = 0L,
    val lastDisconnectAt: Long = 0L,
    val reconnectCount: Int = 0,
    val lastError: String? = null,

    val heartbeatInterval: Long = 0L,

    val ackLatency: Long = -1L
) {

    fun ackLatencyText(): String = when {
        ackLatency < 0 -> "—"
        ackLatency < 1000 -> "${ackLatency}ms"
        else -> "${ackLatency / 1000}s"
    }
}

object BotStatusRegistry {

    private val states = java.util.concurrent.ConcurrentHashMap<String, BotConnectionState>()

    @Volatile
    var listener: ((BotConnectionState) -> Unit)? = null

    fun publish(s: BotConnectionState) {
        states[s.botId] = s
        listener?.invoke(s)
    }

    fun update(botId: String, block: (BotConnectionState) -> BotConnectionState) {
        val cur = states[botId] ?: return
        publish(block(cur))
    }

    fun get(botId: String): BotConnectionState? = states[botId]

    fun snapshot(): List<BotConnectionState> =
        states.values.sortedBy { it.botName }

    fun onlineCount(): Int = states.values.count { it.state.isOnline }

    fun clear() = states.clear()

    fun remove(botId: String) {
        states.remove(botId)
    }
}
