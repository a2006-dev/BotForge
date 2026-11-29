package com.ajx.botforge.ui.data

import android.content.Context
import com.ajx.botforge.data.Config

object UiPrefs {
    private val _themeMode = kotlinx.coroutines.flow.MutableStateFlow(
        com.ajx.botforge.ui.theme.ThemeMode.SYSTEM
    )
    val themeMode: kotlinx.coroutines.flow.StateFlow<com.ajx.botforge.ui.theme.ThemeMode> =
        _themeMode

    fun load() {
        _themeMode.value = com.ajx.botforge.ui.theme.currentThemeMode()
    }

    fun setThemeMode(mode: com.ajx.botforge.ui.theme.ThemeMode) {
        Config.themeMode = mode.name
        _themeMode.value = mode
    }
}

object Onboarding {
    fun shouldShow(ctx: Context): Boolean {
        if (Config.onboarded) return false
        val hasBot = runCatching { Config.loadBots().isNotEmpty() }.getOrDefault(false)
        return !hasBot
    }

    fun markDone() {
        Config.onboarded = true
    }
}
