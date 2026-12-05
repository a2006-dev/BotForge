package com.ajx.botforge.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger

class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (!Config.keepAlive) {
            Logger.i("Restart", "保活已关闭，跳过")
            return
        }

        if (Config.userStopped) {
            Logger.i("Restart", "用户曾主动停止服务，不自动拉起")
            return
        }

        if (!Config.canAutoRestart()) {
            Logger.i("Restart", "自动重启已关闭，跳过拉起")
            return
        }
        val app = ctx.applicationContext

        if (BotService.instance != null) {
            Logger.i("Restart", "主服务存活，跳过拉起")
            return
        }
        Logger.w("Restart", "主服务不在，开始拉起")
        runCatching {
            val i = Intent(app, BotService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                app.startForegroundService(i)
            } else {
                app.startService(i)
            }
        }.onFailure {
            Logger.e("Restart", "拉起失败（${it.javaClass.simpleName}）: ${it.message}")
            com.ajx.botforge.data.CrashLog.note("restart.startService", it)

            BotService.scheduleRestart(app, 15_000L)
        }
    }
}
