package com.ajx.botforge.service

import android.content.Context
import android.content.pm.PackageManager
import com.ajx.botforge.data.Logger
import rikka.shizuku.Shizuku

object ShizukuKeepAlive {

    private const val TAG = "Shizuku"
    private const val REQUEST_CODE = 4213

    class State(
        val installed: Boolean = false,
        val running: Boolean = false,
        val granted: Boolean = false,
        val available: Boolean = false,
        val version: String = ""
    )

    fun status(ctx: Context): State {
        rememberContext(ctx)
        val installed = try {
            ctx.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
        val running = runCatching {
            @Suppress("DEPRECATION")
            Shizuku.pingBinder()
        }.getOrDefault(false)

        val granted = running && runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        val available = running && runCatching { !Shizuku.isPreV11() }.getOrDefault(false)

        return State(installed, running, granted, available)
    }

    fun request(ctx: Context) {
        rememberContext(ctx)
        runCatching {
            if (!Shizuku.pingBinder()) {
                Logger.w(TAG, "Shizuku 服务未运行，请先启动 Shizuku")
                return
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                Logger.i(TAG, "已有授权")
                return
            }
            ensureListener()
            Shizuku.requestPermission(REQUEST_CODE)
            Logger.i(TAG, "已发起授权请求，请在 Shizuku 弹窗中允许")
        }.onFailure { Logger.e(TAG, "请求授权失败: ${it.message}") }
    }

    @Volatile
    private var listenerRegistered = false

    @Volatile
    private var appContext: Context? = null

    private fun rememberContext(ctx: Context) {
        if (appContext == null) {
            appContext = ctx.applicationContext ?: ctx
        }
    }

    private val permissionListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode != REQUEST_CODE) return@OnRequestPermissionResultListener
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                Logger.i(TAG, "用户已授权 Shizuku 提权")

                appContext?.let { c ->
                    runCatching { startService(c) }
                        .onFailure { Logger.w(TAG, "授权后拉起服务失败: ${it.message}") }
                }
            } else {
                Logger.w(TAG, "用户拒绝授权 Shizuku（grantResult=$grantResult）")
            }
        }

    private fun ensureListener() {
        if (listenerRegistered) return
        synchronized(this) {
            if (listenerRegistered) return
            runCatching {
                Shizuku.addRequestPermissionResultListener(permissionListener)
                listenerRegistered = true
                Logger.i(TAG, "已注册授权结果监听")
            }.onFailure { Logger.e(TAG, "注册授权监听失败: ${it.message}") }
        }
    }

    fun startService(ctx: Context): Boolean {
        val st = status(ctx)
        if (!st.running) {
            Logger.w(TAG, "Shizuku 未运行，跳过提权拉起")
            return false
        }
        if (!st.granted) {
            Logger.w(TAG, "未获得 Shizuku 授权，跳过提权拉起")
            return false
        }

        val pkg = ctx.packageName
        val cmds = listOf(

            "am start-foreground-service -n $pkg/com.ajx.botforge.service.BotService",

            "am start-service -n $pkg/com.ajx.botforge.service.BotService"
        )
        return try {
            for (cmd in cmds) {
                val result = exec(cmd)
                Logger.i(TAG, "提权执行: $cmd → ${result.take(120)}")
                if (result.contains("Starting service") || result.contains("Starting foreground")) {
                    return true
                }
            }
            false
        } catch (e: Exception) {
            Logger.e(TAG, "提权拉起异常: ${e.message}")
            false
        }
    }

    @Suppress("PrivateAPI", "DiscouragedPrivateApi")
    private fun newProcess(cmdArray: Array<String>): Process {
        val cls = Shizuku::class.java
        val m = cls.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java
        )
        m.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        return m.invoke(null, cmdArray, null, null) as Process
    }

    fun exec(cmd: String): String {
        return try {
            if (!Shizuku.pingBinder()) return "ERROR: Shizuku 未运行"
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                return "ERROR: 未授权"
            }
            val proc = newProcess(arrayOf("sh", "-c", cmd))
            val out = proc.inputStream.bufferedReader().use { it.readText() }
            val err = proc.errorStream.bufferedReader().use { it.readText() }
            proc.waitFor()
            (out + err).trim()
        } catch (e: Throwable) {

            try {
                val p = Runtime.getRuntime().exec(arrayOf("sh", "-c", cmd))
                val out = p.inputStream.bufferedReader().use { it.readText() }
                val err = p.errorStream.bufferedReader().use { it.readText() }
                p.waitFor()
                (out + err).trim()
            } catch (e2: Exception) {
                "ERROR: ${e2.message}"
            }
        }
    }

    fun whitelistBattery(ctx: Context): Boolean {
        val pkg = ctx.packageName

        val r = exec("cmd deviceidle whitelist +$pkg 2>&1")
        val ok = !r.contains("Error") && !r.contains("Exception") && !r.contains("Unknown")
        Logger.i(TAG, "电池白名单: ${if (ok) "已加入" else r.take(100)}")
        return ok
    }

    fun allowBackground(ctx: Context): Boolean {
        val pkg = ctx.packageName
        val r = exec("cmd appops set $pkg RUN_IN_BACKGROUND allow; " +
                "cmd appops set $pkg RUN_ANY_IN_BACKGROUND allow; " +
                "cmd appops set $pkg START_FOREGROUND allow")
        Logger.i(TAG, "后台权限: ${r.take(120).ifEmpty { "ok" }}")
        return true
    }
}
