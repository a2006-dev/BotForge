package com.ajx.botforge.ui.data

import com.ajx.botforge.data.Logger
import com.ajx.botforge.qq.BotConnectionState
import com.ajx.botforge.qq.BotManager
import com.ajx.botforge.ui.components.BotStatus
import com.ajx.botforge.ui.components.resolveBotStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DashboardState(
    val serviceRunning: Boolean = false,
    val summary: BotManager.Summary = BotManager.Summary(
        loaded = 0, online = 0, connecting = 0, reconnecting = 0, error = 0, stopped = 0
    ),
    val bots: List<BotConnectionState> = emptyList(),
    val events: List<Logger.Line> = emptyList(),
    val personaCount: Int = 0,
    val modelCount: Int = 0,
    val logTotal: Int = 0
) {
    val abnormalBots: List<BotConnectionState>
        get() = bots.filter {
            it.state == com.ajx.botforge.qq.BotConnState.ERROR ||
                    it.state == com.ajx.botforge.qq.BotConnState.RECONNECTING
        }

    val hasAbnormal: Boolean get() = abnormalBots.isNotEmpty() || summary.error > 0

    val errorEvents: List<Logger.Line>
        get() = events.filter { it.level >= 2 }.take(3)

    val status: BotStatus
        get() {
            val main = bots.maxByOrNull { it.connectedAt }
            return resolveBotStatus(
                running = serviceRunning,
                connected = main?.state == com.ajx.botforge.qq.BotConnState.CONNECTED,
                userStopped = com.ajx.botforge.data.Config.userStopped,
                generation = (main?.generation ?: 0L).toInt(),
                failCount = summary.error
            )
        }

    val uptimeMillis: Long
        get() {
            if (!serviceRunning) return 0L
            val started = bots.map { it.connectedAt }.filter { it > 0L }.minOrNull() ?: return 0L
            return (System.currentTimeMillis() - started).coerceAtLeast(0L)
        }

    val totalReconnects: Int
        get() = bots.sumOf { it.reconnectCount }

    val lastEventTime: String?
        get() = events.firstOrNull()?.time
}

object DashboardStore {

    private val _state = MutableStateFlow(DashboardState())
    val state: StateFlow<DashboardState> = _state.asStateFlow()

    private val repo = BotForgeRepository()

    @Volatile private var installed = false

    fun install() {
        if (installed) return
        installed = true
        com.ajx.botforge.qq.BotStatusRegistry.listener = { _ -> refreshBots() }
        Logger.listener = { line -> onLogLine(line) }
        refreshBots()
    }

    fun uninstall() {
        com.ajx.botforge.qq.BotStatusRegistry.listener = null
        Logger.listener = null
        installed = false
    }

    private fun onLogLine(line: Logger.Line) {
        val cur = _state.value
        _state.value = cur.copy(
            events = (listOf(line) + cur.events).take(6),
            logTotal = cur.logTotal + 1
        )
    }

    suspend fun refreshStatic() {
        val cur = _state.value
        _state.value = cur.copy(
            serviceRunning = repo.isServiceRunning(),
            personaCount = repo.personas().size,
            modelCount = repo.models().size,
            logTotal = repo.logs().size,
            events = repo.logs().takeLast(6).reversed()
        )
    }

    fun refreshBots() {
        _state.value = _state.value.copy(
            summary = BotManager.summary(),
            bots = com.ajx.botforge.qq.BotStatusRegistry.snapshot()
        )
    }

    fun syncService(running: Boolean) {
        _state.value = _state.value.copy(
            serviceRunning = running,
            summary = BotManager.summary()
        )
    }
}