package com.ajx.botforge.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class BotColors(
    val bg0: Color,
    val bg1: Color,
    val bg2: Color,
    val bg3: Color,
    val bg4: Color,

    val textHigh: Color,
    val textMid: Color,
    val textLow: Color,
    val textInverse: Color,

    val brand: Color,
    val brandPressed: Color,
    val brandDisabled: Color,
    val brandGhost: Color,

    val success: Color,
    val successGhost: Color,
    val warning: Color,
    val warningGhost: Color,
    val danger: Color,
    val dangerGhost: Color,
    val neutral: Color,
    val neutralGhost: Color,
    val info: Color,
    val infoGhost: Color,

    val line: Color,
    val lineStrong: Color,

    val scrim: Color,

    val isDark: Boolean
)

internal val DarkBotColors = BotColors(
    bg0 = Color(0xFF0D1117),
    bg1 = Color(0xFF151A22),
    bg2 = Color(0xFF1C2330),
    bg3 = Color(0xFF232B39),
    bg4 = Color(0xFF2C3546),

    textHigh = Color(0xFFF0F2F5),
    textMid = Color(0xFF929BAA),
    textLow = Color(0xFF626D7C),
    textInverse = Color(0xFF0D1117),

    brand = Color(0xFF6B96F5),
    brandPressed = Color(0xFF4F7EE0),
    brandDisabled = Color(0xFF2E3849),
    brandGhost = Color(0x1A6B96F5),

    success = Color(0xFF4ECB8C),
    successGhost = Color(0x1F4ECB8C),
    warning = Color(0xFFE8A94C),
    warningGhost = Color(0x1FE8A94C),
    danger = Color(0xFFE8696F),
    dangerGhost = Color(0x1FE8696F),
    neutral = Color(0xFF5A6474),
    neutralGhost = Color(0x1F5A6474),
    info = Color(0xFF5AA9E6),
    infoGhost = Color(0x1F5AA9E6),

    line = Color(0xFF232A36),
    lineStrong = Color(0xFF323B4B),

    scrim = Color(0xB3000000),
    isDark = true
)

internal val LightBotColors = BotColors(
    bg0 = Color(0xFFF5F6F8),
    bg1 = Color(0xFFF7F8FA),
    bg2 = Color(0xFFFFFFFF),
    bg3 = Color(0xFFEDEFF3),
    bg4 = Color(0xFFE3E7ED),

    textHigh = Color(0xFF1A1F26),
    textMid = Color(0xFF5A6472),
    textLow = Color(0xFF8A94A3),
    textInverse = Color(0xFFFFFFFF),

    brand = Color(0xFF2F6BE0),
    brandPressed = Color(0xFF1E56C4),
    brandDisabled = Color(0xFFC6D4EF),
    brandGhost = Color(0x142F6BE0),

    success = Color(0xFF12855B),
    successGhost = Color(0x1A12855B),
    warning = Color(0xFF9A6410),
    warningGhost = Color(0x1A9A6410),
    danger = Color(0xFFC2333B),
    dangerGhost = Color(0x1AC2333B),
    neutral = Color(0xFF6B7280),
    neutralGhost = Color(0x1A6B7280),
    info = Color(0xFF1B6FA8),
    infoGhost = Color(0x1A1B6FA8),

    line = Color(0xFFE4E8EE),
    lineStrong = Color(0xFFCDD4DE),

    scrim = Color(0x66000000),
    isDark = false
)

val LocalBotColors = staticCompositionLocalOf { DarkBotColors }

val botColors: BotColors
    @Composable
    @ReadOnlyComposable
    get() = LocalBotColors.current
