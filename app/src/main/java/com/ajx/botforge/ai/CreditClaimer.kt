package com.ajx.botforge.ai

import android.content.Context
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.data.SecretStore

object CreditClaimer {

    private const val TICK_MS = 30 * 60 * 1000L

    @Volatile
    private var running = false

    @Volatile
    private var appCtx: Context? = null

    fun start(ctx: Context) {
        appCtx = ctx.applicationContext
        if (running) return
        running = true
        val t = Thread {
            Thread.sleep(60_000L)
            while (running) {
                try {
                    tick()
                } catch (e: Exception) {
                    Logger.w("Credit", "签到异常: " + e.message)
                }
                try {
                    Thread.sleep(TICK_MS)
                } catch (e: InterruptedException) {
                    return@Thread
                }
            }
        }
        t.name = "credit-claimer"
        t.isDaemon = true
        t.start()
    }

    fun stop() {
        running = false
    }

    private fun tick() {
        if (!Config.creditAutoClaim) return
        val accounts = Config.enabledTtsAccounts()
        if (accounts.isEmpty()) return
        val today = dayKey()
        var allDone = true
        for (a in accounts) {
            if (SecretStore.get(SecretStore.ttsAccountCookie(a.id)).isEmpty()) {
                allDone = false
                continue
            }
            if (Config.creditLastClaimDayOf(a.id) == today) continue
            var err = ""
            val r = TtsCloud.claimDaily(a) { err = it }
            if (r == null) {
                allDone = false
                Logger.w("Credit", "账号「" + a.name + "」自动签到失败：" + err)
                continue
            }
            Config.markCreditClaimed(a.id, today)
            Logger.i("Credit", "账号「" + a.name + "」自动签到：" + r)
        }
        if (allDone) Config.creditLastClaimDay = today
    }

    private fun dayKey(): String {
        val f = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        return f.format(java.util.Date())
    }
}
