package com.ajx.botforge.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val action = intent.action ?: return
        Logger.i("Boot", "收到广播: $action")

        if (!Config.autoStart) {
            Logger.i("Boot", "开机自启已关闭，忽略")
            return
        }
        if (Config.userStopped) {
            Logger.i("Boot", "用户曾主动停止服务，开机不自动拉起")
            return
        }
        if (!Config.canAutoRestart()) {
            Logger.i("Boot", "自动拉起已关闭，忽略")
            return
        }

        val ok = ShizukuKeepAlive.startService(ctx.applicationContext)
        Logger.i("Boot", "Shizuku 提权拉起: $ok")

        val started = BotService.start(ctx.applicationContext)
        Logger.i("Boot", "直接拉起主服务: $started")
        BotService.scheduleRestart(ctx.applicationContext, 5000L)
    }
}
