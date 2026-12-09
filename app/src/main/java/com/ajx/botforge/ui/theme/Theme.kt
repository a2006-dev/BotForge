package com.ajx.botforge.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.ajx.botforge.data.Config

private fun m3From(c: BotColors) = if (c.isDark) {
    darkColorScheme(
        primary = c.brand,
        onPrimary = Color.White,
        primaryContainer = c.brandGhost,
        onPrimaryContainer = c.brand,
        secondary = c.textMid,
        onSecondary = c.bg1,
        secondaryContainer = c.bg3,
        onSecondaryContainer = c.textHigh,
        tertiary = c.info,
        onTertiary = Color.White,
        tertiaryContainer = c.infoGhost,
        onTertiaryContainer = c.info,
        background = c.bg1,
        onBackground = c.textHigh,
        surface = c.bg1,
        onSurface = c.textHigh,
        surfaceVariant = c.bg2,
        onSurfaceVariant = c.textMid,
        surfaceContainer = c.bg2,
        surfaceContainerHigh = c.bg3,
        surfaceContainerHighest = c.bg4,
        surfaceContainerLow = c.bg1,
        surfaceContainerLowest = c.bg0,
        error = c.danger,
        onError = Color.White,
        errorContainer = c.dangerGhost,
        onErrorContainer = c.danger,
        outline = c.lineStrong,
        outlineVariant = c.line,
        scrim = c.scrim,
        inverseSurface = c.textHigh,
        inverseOnSurface = c.bg1,
        inversePrimary = c.brandPressed
    )
} else {
    lightColorScheme(
        primary = c.brand,
        onPrimary = Color.White,
        primaryContainer = c.brandGhost,
        onPrimaryContainer = c.brandPressed,
        secondary = c.textMid,
        onSecondary = Color.White,
        secondaryContainer = c.bg3,
        onSecondaryContainer = c.textHigh,
        tertiary = c.info,
        onTertiary = Color.White,
        tertiaryContainer = c.infoGhost,
        onTertiaryContainer = c.info,
        background = c.bg1,
        onBackground = c.textHigh,
        surface = c.bg2,
        onSurface = c.textHigh,
        surfaceVariant = c.bg3,
        onSurfaceVariant = c.textMid,
        surfaceContainer = c.bg2,
        surfaceContainerHigh = c.bg3,
        surfaceContainerHighest = c.bg4,
        surfaceContainerLow = c.bg1,
        surfaceContainerLowest = Color.White,
        error = c.danger,
        onError = Color.White,
        errorContainer = c.dangerGhost,
        onErrorContainer = c.danger,
        outline = c.lineStrong,
        outlineVariant = c.line,
        scrim = c.scrim,
        inverseSurface = c.textHigh,
        inverseOnSurface = Color.White,
        inversePrimary = c.brandPressed
    )
}

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.name == key } ?: SYSTEM
    }
}

@Composable
fun BotForgeTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (useDark) DarkBotColors else LightBotColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !useDark
            controller.isAppearanceLightNavigationBars = !useDark
        }
    }

    CompositionLocalProvider(LocalBotColors provides colors) {
        MaterialTheme(
            colorScheme = m3From(colors),
            typography = BotForgeTypography,
            shapes = BotForgeShapes
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = colors.bg1
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.systemBars)
                ) {
                    content()
                }
            }
        }
    }
}

fun currentThemeMode(): ThemeMode = runCatching {
    ThemeMode.fromKey(Config.themeMode)
}.getOrDefault(ThemeMode.SYSTEM)
