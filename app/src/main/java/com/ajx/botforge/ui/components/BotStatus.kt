package com.ajx.botforge.ui.components

import com.ajx.botforge.ui.text.Txt

enum class BotStatus(
    val label: String,
    val tone: StatusTone,
    val hint: String
) {
    ONLINE(Txt.BOT_STATE_ONLINE, StatusTone.Success, Txt.BOT_HINT_ONLINE),
    CONNECTING(Txt.BOT_STATE_CONNECTING, StatusTone.Info, Txt.BOT_HINT_CONNECTING),
    RECONNECTING(Txt.BOT_STATE_RECONNECTING, StatusTone.Warning, Txt.BOT_HINT_RECONNECTING),
    ERROR(Txt.BOT_STATE_ERROR, StatusTone.Danger, Txt.BOT_HINT_ERROR),
    PAUSED(Txt.BOT_STATE_PAUSED, StatusTone.Neutral, Txt.BOT_PAUSED_DESC),
    OFFLINE(Txt.BOT_STATE_OFFLINE, StatusTone.Neutral, Txt.BOT_OFFLINE_DESC);

    val isHealthy: Boolean get() = this == ONLINE

    val needsAttention: Boolean get() = this == ERROR || this == RECONNECTING
}

fun resolveBotStatus(
    running: Boolean,
    connected: Boolean,
    userStopped: Boolean = false,
    generation: Int = 1,
    failCount: Int = 0
): BotStatus = when {
    !running && userStopped -> BotStatus.PAUSED
    !running -> BotStatus.OFFLINE
    connected -> BotStatus.ONLINE
    failCount >= 3 -> BotStatus.ERROR
    generation >= 2 -> BotStatus.RECONNECTING
    else -> BotStatus.CONNECTING
}
