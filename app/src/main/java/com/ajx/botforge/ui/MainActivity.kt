package com.ajx.botforge.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.LoadResult
import com.ajx.botforge.data.Logger
import com.ajx.botforge.permission.PermissionGuide
import com.ajx.botforge.qq.BotManager
import com.ajx.botforge.service.BotService
import com.ajx.botforge.service.ShizukuKeepAlive
import com.ajx.botforge.ui.data.UiPrefs
import com.ajx.botforge.ui.navigation.AppNavHost
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.BotForgeTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        seedIfEmpty()

        val native = NativeActions()

        val firstRun = !getSharedPreferences("perms", MODE_PRIVATE)
            .getBoolean("guided", false)
        PermissionGuide.ensureAll(this, jumpSettings = firstRun)
        if (firstRun) {
            getSharedPreferences("perms", MODE_PRIVATE).edit()
                .putBoolean("guided", true).apply()
        }

        setContent {
            val themeMode by UiPrefs.themeMode.collectAsState()
            BotForgeTheme(themeMode = themeMode) {
                AppNavHost(
                    onRequestBattery = { native.requestBatteryWhitelist() },
                    onRequestOverlay = { native.requestOverlay() },
                    onApplyShizuku = { native.applyShizuku() },
                    onReloadBots = { native.reloadBots() },
                    onToggleService = { native.toggleService() },
                    onRequestPermissions = { PermissionGuide.ensureAll(this, true) }
                )
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        permissions.forEachIndexed { i, p ->
            val ok = grantResults.getOrNull(i) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            Logger.i("Permission", "$p = $ok")
        }
    }

    private fun seedIfEmpty() {
        val models = Config.loadModelsResult()
        if (models !is LoadResult.Success) {
            Logger.w("Main", Txt.CONFIG_ERROR_DESC_FMT.format(Txt.TITLE_MODELS))
            return
        }
        if (models.data.isNotEmpty()) return
        runCatching {
            Config.saveModels(
                mutableListOf(
                    Config.Model(
                        id = Config.newId("m"),
                        name = "默认模型",
                        baseUrl = "https://api.openai.com/v1",
                        apiKey = "",
                        model = "gpt-4o-mini"
                    )
                )
            )
        }.onSuccess {
            Logger.i("Main", "未检测到模型配置，已写入默认占位模型")
        }.onFailure {
            Logger.w("Main", "默认模型写入失败：${it.message ?: it.javaClass.simpleName}")
        }
    }

    inner class NativeActions {

        fun toggleService() {
            if (BotService.instance != null) {
                startService(
                    Intent(this@MainActivity, BotService::class.java)
                        .setAction(BotService.ACTION_STOP)
                )
            } else {
                val loaded = Config.loadBotsResult()
                if (loaded !is LoadResult.Success) {
                    toast(Txt.CONFIG_ERROR_DESC_FMT.format(Txt.TITLE_BOTS))
                    return
                }
                val enabled = loaded.data.filter { it.enabled }
                if (enabled.isEmpty()) {
                    toast("没有已启用的机器人，请先在「机器人」里启用一个")
                    return
                }
                BotService.start(this@MainActivity)
            }
        }

        fun requestBatteryWhitelist() {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            if (pm.isIgnoringBatteryOptimizations(packageName)) {
                toast("已在电池白名单")
                return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                runCatching {
                    startActivity(
                        Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:$packageName")
                        )
                    )
                }.onFailure {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            }
        }

        fun requestOverlay() {
            if (Settings.canDrawOverlays(this@MainActivity)) {
                toast("已授权悬浮窗")
                return
            }
            runCatching {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        }

        fun applyShizuku() {
            val st = ShizukuKeepAlive.status(this@MainActivity)
            if (!st.running) {
                toast("Shizuku 未运行，请先打开 Shizuku")
                return
            }
            if (!st.granted) {
                toast("正在请求 Shizuku 授权…")
                ShizukuKeepAlive.request(this@MainActivity)
                return
            }
            val a = ShizukuKeepAlive.whitelistBattery(this@MainActivity)
            val b = ShizukuKeepAlive.allowBackground(this@MainActivity)
            toast(if (a && b) "已放开后台限制" else "部分完成，详见日志")
        }

        fun reloadBots() {
            BotManager.reload(this@MainActivity)
            toast("已重载机器人配置")
        }

        private fun toast(msg: String) {
            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
        }
    }
}