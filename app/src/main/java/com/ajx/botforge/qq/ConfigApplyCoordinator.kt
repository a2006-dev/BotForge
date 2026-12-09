package com.ajx.botforge.qq

import com.ajx.botforge.data.Config
import com.ajx.botforge.data.LoadResult
import com.ajx.botforge.data.Logger
import com.ajx.botforge.ui.text.Txt

object ConfigApplyCoordinator {
    data class ApplyResult(
        val applied: Boolean,
        val running: Boolean,
        val reason: String?
    ) {
        val text: String
            get() = when {
                applied && running -> Txt.APPLY_APPLIED
                applied && !running -> Txt.APPLY_STOPPED
                else -> Txt.APPLY_NOT_APPLIED
            }

        val detail: String
            get() = reason ?: text
    }

    data class BotApplyState(
        val running: Boolean,
        val stale: Boolean
    )

    fun stateOf(bot: Config.Bot): BotApplyState {
        if (!BotManager.isRunning(bot.id)) return BotApplyState(false, false)
        return BotApplyState(true, BotManager.snapshot(bot.id) != bot)
    }

    fun apply(botId: String): ApplyResult {
        if (botId.isEmpty()) {
            return ApplyResult(false, false, Txt.APPLY_REASON_MISSING)
        }
        if (!BotManager.isServiceReady()) {
            return ApplyResult(false, false, Txt.APPLY_REASON_SERVICE_IDLE)
        }
        val loaded = Config.loadBotsResult()
        if (loaded !is LoadResult.Success) {
            val failure = loaded as LoadResult.Failure
            Logger.e("Apply", failure.error)
            return ApplyResult(false, BotManager.isRunning(botId), Txt.APPLY_REASON_UNREADABLE)
        }
        val cfg = (loaded as LoadResult.Success).data.firstOrNull { it.id == botId }
        if (cfg == null) {
            BotManager.stopOne(botId)
            Logger.i("Apply", Txt.APPLY_REASON_DELETED + " " + botId)
            return ApplyResult(true, false, Txt.APPLY_REASON_DELETED)
        }
        if (!cfg.enabled || cfg.appId.isBlank() || cfg.appSecret.isBlank()) {
            BotManager.stopOne(botId)
            val reason = if (!cfg.enabled) Txt.APPLY_REASON_DISABLED else Txt.APPLY_REASON_INCOMPLETE
            Logger.i("Apply", reason + " " + botId)
            return ApplyResult(true, false, reason)
        }
        if (BotManager.startOne(cfg)) {
            Logger.i("Apply", Txt.APPLY_APPLIED + " " + cfg.name)
            return ApplyResult(true, true, null)
        }
        return ApplyResult(false, BotManager.isRunning(botId), Txt.APPLY_REASON_START_FAILED)
    }

    fun applyAll(): ApplyResult {
        if (!BotManager.isServiceReady()) {
            return ApplyResult(false, false, Txt.APPLY_REASON_SERVICE_IDLE)
        }
        if (!BotManager.reloadStored()) {
            return ApplyResult(false, false, Txt.APPLY_REASON_SERVICE_IDLE)
        }
        val running = BotManager.count() > 0
        return ApplyResult(true, running, if (running) null else Txt.APPLY_REASON_IDLE)
    }

    fun remove(botId: String): ApplyResult {
        val stopped = BotManager.stopOne(botId)
        val reason = if (stopped) Txt.APPLY_REASON_STOPPED_OLD else Txt.APPLY_REASON_NOT_RUNNING
        Logger.i("Apply", reason + " " + botId)
        return ApplyResult(true, false, reason)
    }
}
