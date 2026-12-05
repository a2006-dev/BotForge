package com.ajx.botforge.ui.data

import com.ajx.botforge.data.Logger
import com.ajx.botforge.qq.BotConnectionState
import com.ajx.botforge.qq.BotManager
import com.ajx.botforge.service.BotService
import com.ajx.botforge.ui.components.BotStatus
import com.ajx.botforge.ui.components.resolveBotStatus
import com.ajx.botforge.ui.text.Txt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ServiceAggregate {
    STOPPED,
    STARTING,
    ALL_ONLINE,
    PARTIAL_ONLINE,
    ALL_CONNECTING,
    HAS_ERROR
}

enum class ServiceAction {
    IDLE,
    STARTING,
    STOPPING
}

data class DashboardState(
    val serviceRunning: Boolean = false,
    val summary: BotManager.Summary = BotManager.Summary(
        loaded = 0, online = 0, connecting = 0, reconnecting = 0, error = 0, stopped = 0
    ),
    val bots: List<BotConnectionState> = emptyList(),
    val events: List<Logger.Line> = emptyList(),
    val personaCount: Int = 0,
    val modelCount: Int = 0,
    val logTotal: Int = 0,
    val serviceStartedAt: Long = 0L,
    val serviceAction: ServiceAction = ServiceAction.IDLE,
    val serviceActionError: String? = null,
    val usage: com.ajx.botforge.data.Usage.Bucket = com.ajx.botforge.data.Usage.Bucket(),
    val usageModels: List<com.ajx.botforge.data.Usage.ModelStat> = emptyList()
) {
    val abnormalBots: List<BotConnectionState>
        get() = bots.filter {
            it.state == com.ajx.botforge.qq.BotConnState.ERROR ||
                    it.state == com.ajx.botforge.qq.BotConnState.RECONNECTING
        }

    val hasAbnormal: Boolean get() = abnormalBots.isNotEmpty() || summary.error > 0

    val errorEvents: List<Logger.Line>
        get() = events.filter { it.level >= 2 }.take(3)

    val aggregate: ServiceAggregate
        get() {
            val s = summary
            if (!serviceRunning) return ServiceAggregate.STOPPED
            if (serviceAction == ServiceAction.STARTING) return ServiceAggregate.STARTING
            if (s.error > 0) return ServiceAggregate.HAS_ERROR
            if (s.loaded > 0 && s.online == s.loaded) return ServiceAggregate.ALL_ONLINE
            if (s.online > 0 && s.online < s.loaded) return ServiceAggregate.PARTIAL_ONLINE
            if (s.loaded > 0 && s.online == 0 && s.connecting + s.reconnecting == s.loaded) {
                return ServiceAggregate.ALL_CONNECTING
            }
            return ServiceAggregate.PARTIAL_ONLINE
        }

    val heroStatus: BotStatus
        get() = when (aggregate) {
            ServiceAggregate.STOPPED ->
                if (com.ajx.botforge.data.Config.userStopped) BotStatus.PAUSED else BotStatus.OFFLINE
            ServiceAggregate.STARTING -> BotStatus.CONNECTING
            ServiceAggregate.ALL_ONLINE -> BotStatus.ONLINE
            ServiceAggregate.PARTIAL_ONLINE -> BotStatus.CONNECTING
            ServiceAggregate.ALL_CONNECTING -> BotStatus.CONNECTING
            ServiceAggregate.HAS_ERROR -> BotStatus.ERROR
        }

    val heroSubtitle: String
        get() {
            val s = summary
            return when (aggregate) {
                ServiceAggregate.STOPPED -> Txt.DASH_SUMMARY_STOPPED
                ServiceAggregate.STARTING -> Txt.DASH_HERO_STARTING
                ServiceAggregate.ALL_ONLINE ->
                    String.format(Txt.DASH_SUMMARY_ONLINE_FMT, s.online)
                ServiceAggregate.PARTIAL_ONLINE -> String.format(
                    Txt.DASH_SUMMARY_PARTIAL_FMT, s.online, s.loaded, s.loaded - s.online
                )
                ServiceAggregate.ALL_CONNECTING ->
                    if (s.loaded == 0) Txt.DASH_SUMMARY_NO_BOT
                    else String.format(Txt.DASH_SUMMARY_CONNECTING_FMT, s.loaded)
                ServiceAggregate.HAS_ERROR ->
                    String.format(Txt.DASH_HERO_ERROR_FMT, s.error, s.loaded)
            }
        }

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
            if (!serviceRunning || serviceStartedAt <= 0L) return 0L
            return (System.currentTimeMillis() - serviceStartedAt).coerceAtLeast(0L)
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
        val running = repo.isServiceRunning()
        _state.value = cur.copy(
            serviceRunning = running,
            serviceStartedAt = if (running) BotService.startedAt else 0L,
            personaCount = repo.personas().size,
            modelCount = repo.models().size,
            logTotal = repo.logs().size,
            events = repo.logs().takeLast(6).reversed(),
            usage = com.ajx.botforge.data.Usage.total(),
            usageModels = com.ajx.botforge.data.Usage.snapshot()
        )
        settleAction()
    }

    /** 只刷新用量统计：纯内存读取，不碰文件，可以高频调用。 */
    fun refreshUsage() {
        _state.value = _state.value.copy(
            usage = com.ajx.botforge.data.Usage.total(),
            usageModels = com.ajx.botforge.data.Usage.snapshot()
        )
    }

    fun refreshBots() {
        _state.value = _state.value.copy(
            summary = BotManager.summary(),
            bots = com.ajx.botforge.qq.BotStatusRegistry.snapshot()
        )
    }

    fun syncService(running: Boolean) {
        val cur = _state.value
        _state.value = cur.copy(
            serviceRunning = running,
            serviceStartedAt = if (running) BotService.startedAt else 0L,
            summary = BotManager.summary()
        )
        settleAction()
    }

    fun beginStart() {
        _state.value = _state.value.copy(
            serviceAction = ServiceAction.STARTING,
            serviceActionError = null
        )
    }

    fun beginStop() {
        _state.value = _state.value.copy(
            serviceAction = ServiceAction.STOPPING,
            serviceActionError = null
        )
    }

    fun actionFailed(message: String) {
        _state.value = _state.value.copy(
            serviceAction = ServiceAction.IDLE,
            serviceActionError = message
        )
    }

    fun clearActionError() {
        _state.value = _state.value.copy(serviceActionError = null)
    }

    fun pollService() {
        syncService(repo.isServiceRunning())
    }

    private fun settleAction() {
        val cur = _state.value
        val done = when (cur.serviceAction) {
            ServiceAction.IDLE -> false
            ServiceAction.STARTING -> cur.serviceRunning
            ServiceAction.STOPPING -> !cur.serviceRunning
        }
        if (done) {
            _state.value = cur.copy(
                serviceAction = ServiceAction.IDLE,
                serviceActionError = null
            )
        }
    }
}
