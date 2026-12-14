package com.ajx.botforge.qq

import android.content.Context
import com.ajx.botforge.ai.tool.AskGate
import com.ajx.botforge.data.AuthStore
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.ui.text.Txt
import java.util.Locale

object CommandDispatcher {
    /**
     * 只剩安全相关的两条。
     *
     * 其余命令（帮助、我是谁、插件列表、清空、授权、允许……）都删掉了：
     * 这些能力现在由 AI 通过工具直接完成，不需要用户记命令。
     * 「确认 / 拒绝」必须留成命令 —— 它要输入一次性验证码，
     * 走自然语言就等于让模型自己替用户点同意，安全阀会失效。
     *
     * 插件指令不在这里：用户打「/xxx」不会触发插件，插件只由 AI 通过 run_plugin 调用。
     */
    private val COMMANDS = setOf(
        Txt.CMD_WORD_CONFIRM,
        "ask-ok",
        Txt.CMD_WORD_REJECT,
        "ask-no"
    )

    private fun splitPrefix(firstToken: String): Pair<String, Boolean> {
        val t = firstToken.trim()
        if (t.startsWith("/") || t.startsWith("／")) {
            return t.substring(1).trim().lowercase() to true
        }
        return t.lowercase() to false
    }

    /**
     * 只放行 COMMANDS 里的两条。
     *
     * 这里必须 return false 而不是 return explicitSlash —— 后者会让「/任意文字」
     * 继续落到插件分发上，等于斜杠入口没关。参数缺了先放进来，交给下面回用法提示，
     * 比静默吞掉更清楚。
     */
    private fun accept(cmd: String, explicitSlash: Boolean, arg: String): Boolean {
        if (cmd.isEmpty()) return false
        if (cmd !in COMMANDS) return false
        if (!explicitSlash && arg.isEmpty()) return false
        return true
    }

    fun handleCommand(
        ctx: Context,
        bot: Config.Bot,
        ev: BotClient.Event,
        text: String
    ): Boolean {
        val head = SelfIntro.clean(text)
            .replace(Regex("^\\[CQ:[^\\]]*\\]"), "")
            .trimStart()
        val tokens = head.split(Regex("[\\s\\u3000]+"), limit = 2)
        val first = tokens.firstOrNull().orEmpty()
        val arg = tokens.getOrNull(1).orEmpty().trim()
        val (cmd, explicitSlash) = splitPrefix(first)
        if (!accept(cmd, explicitSlash, arg)) return false

        val session = AskGate.sessionKey(ev.scene, ev.userOpenId, ev.groupOpenId)
        return when (cmd) {
            Txt.CMD_WORD_CONFIRM, "ask-ok" -> {
                if (!AuthStore.isOwnerOnly(ev.userOpenId)) {
                    ReplySender.reply(bot, ev, Txt.ASK_CONFIRM_NOT_OWNER)
                    return true
                }
                if (arg.isEmpty()) {
                    ReplySender.reply(bot, ev, Txt.ASK_CONFIRM_USAGE)
                    return true
                }

                val p = AskGate.pending(arg)
                val out = AskGate.confirm(arg, session)
                when (out) {
                    AskGate.Outcome.OK -> {
                        Logger.i(
                            "Ask",
                            String.format(Locale.US, Txt.CMD_ASK_OK_FMT, p?.pkgId, p?.toolName)
                        )
                        ReplySender.reply(
                            bot, ev,
                            p?.let { String.format(Txt.ASK_CONFIRM_OK_FMT, it.toolName) }
                                ?: Txt.ASK_CONFIRM_OK
                        )
                    }
                    AskGate.Outcome.FOREIGN -> {
                        Logger.w(
                            "Ask",
                            String.format(
                                Locale.US, Txt.CMD_ASK_OK_CROSS_SESSION_FMT,
                                p?.sessionKey, session
                            )
                        )
                        ReplySender.reply(bot, ev, Txt.ASK_CONFIRM_FOREIGN)
                    }
                    AskGate.Outcome.INVALID -> {
                        ReplySender.reply(bot, ev, Txt.ASK_CONFIRM_INVALID)
                    }
                }
                true
            }
            Txt.CMD_WORD_REJECT, "ask-no" -> {
                if (!AuthStore.isOwnerOnly(ev.userOpenId)) {
                    ReplySender.reply(bot, ev, Txt.ASK_DENY_NOT_OWNER)
                    return true
                }
                if (arg.isEmpty()) {
                    ReplySender.reply(bot, ev, Txt.ASK_DENY_USAGE)
                    return true
                }
                val p = AskGate.pending(arg)
                val out = AskGate.deny(arg, session)
                when (out) {
                    AskGate.Outcome.OK -> {
                        Logger.i(
                            "Ask",
                            String.format(Locale.US, Txt.CMD_ASK_NO_FMT, p?.pkgId, p?.toolName)
                        )
                        ReplySender.reply(
                            bot, ev,
                            p?.let { String.format(Txt.ASK_DENY_OK_FMT, it.toolName) }
                                ?: Txt.ASK_DENY_OK
                        )
                    }
                    AskGate.Outcome.FOREIGN -> {
                        Logger.w(
                            "Ask",
                            String.format(
                                Locale.US, Txt.CMD_ASK_NO_CROSS_SESSION_FMT,
                                p?.sessionKey, session
                            )
                        )
                        ReplySender.reply(bot, ev, Txt.ASK_DENY_FOREIGN)
                    }
                    AskGate.Outcome.INVALID -> {
                        ReplySender.reply(bot, ev, Txt.ASK_DENY_INVALID)
                    }
                }
                true
            }
            else -> false
        }
    }

}
