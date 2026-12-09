package com.ajx.botforge.qq

import android.content.Context
import com.ajx.botforge.ai.Memory
import com.ajx.botforge.ai.Tts
import com.ajx.botforge.ai.TtsCloud
import com.ajx.botforge.ai.tool.AskGate
import com.ajx.botforge.data.AuthStore
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.data.MemberRegistry
import com.ajx.botforge.plugin.PluginBridge
import com.ajx.botforge.plugin.PluginGuard
import com.ajx.botforge.plugin.PluginRegistry
import com.ajx.botforge.plugin.PluginRunner
import com.ajx.botforge.ui.text.Txt
import java.util.Locale

object CommandDispatcher {
    private enum class Prefix {
        OPTIONAL,
        REQUIRED
    }

    private val COMMANDS: Map<String, Prefix> = mapOf(
        "reset" to Prefix.OPTIONAL,
        Txt.CMD_WORD_RESET to Prefix.OPTIONAL,
        "ping" to Prefix.OPTIONAL,
        Txt.CMD_WORD_PING to Prefix.OPTIONAL,
        "voicetest" to Prefix.REQUIRED,
        Txt.CMD_WORD_VOICE_TEST to Prefix.REQUIRED,
        "help" to Prefix.OPTIONAL,
        Txt.CMD_WORD_HELP to Prefix.OPTIONAL,
        Txt.CMD_WORD_CONFIRM to Prefix.OPTIONAL,
        "ask-ok" to Prefix.OPTIONAL,
        Txt.CMD_WORD_REJECT to Prefix.OPTIONAL,
        "ask-no" to Prefix.OPTIONAL,
        "plugins" to Prefix.OPTIONAL,
        Txt.CMD_WORD_PLUGINS to Prefix.OPTIONAL,
        "reload-plugins" to Prefix.OPTIONAL,
        Txt.CMD_WORD_RELOAD to Prefix.OPTIONAL,
        "whoami" to Prefix.OPTIONAL,
        Txt.CMD_WORD_WHOAMI to Prefix.OPTIONAL,
        Txt.CMD_WORD_BIND to Prefix.REQUIRED,
        "bindowner" to Prefix.REQUIRED,
        Txt.CMD_WORD_BIND_ALT to Prefix.REQUIRED,
        Txt.CMD_WORD_UNBIND to Prefix.REQUIRED,
        "unbindowner" to Prefix.REQUIRED,
        Txt.CMD_WORD_GRANT to Prefix.REQUIRED,
        "addadmin" to Prefix.REQUIRED,
        Txt.CMD_WORD_REVOKE to Prefix.REQUIRED,
        "rmadmin" to Prefix.REQUIRED,
        "allow" to Prefix.REQUIRED,
        Txt.CMD_WORD_ALLOW to Prefix.REQUIRED,
        "disallow" to Prefix.REQUIRED,
        Txt.CMD_WORD_DISALLOW to Prefix.REQUIRED
    )

    private val BARE_NEEDS_ARG = setOf(Txt.CMD_WORD_CONFIRM, "ask-ok", Txt.CMD_WORD_REJECT, "ask-no")

    private fun synthesize(ctx: Context, text: String): Pair<String, ByteArray>? {
        var err = ""
        val wav = if (Config.ttsBackend == "cloud") {
            val accounts = Config.enabledTtsAccounts()
            val active = accounts.firstOrNull { it.id == Config.ttsActiveAccountId }
                ?: accounts.firstOrNull()
            if (active == null) {
                Logger.w("Api", "语音合成失败：没有启用的 BreezeBlue 账号")
                return null
            }
            TtsCloud.synth(active, text) { err = it }
        } else {
            Tts.synth(ctx, text) { err = it }
        }
        if (wav == null) {
            Logger.w("Api", "语音合成失败：$err")
            return null
        }
        return "tts.wav" to wav
    }

    private fun splitPrefix(firstToken: String): Pair<String, Boolean> {
        val t = firstToken.trim()
        if (t.startsWith("/") || t.startsWith("／")) {
            return t.substring(1).trim().lowercase() to true
        }
        return t.lowercase() to false
    }

    private fun accept(cmd: String, explicitSlash: Boolean, arg: String): Boolean {
        if (cmd.isEmpty()) return false
        val policy = COMMANDS[cmd]
        if (policy == null) return explicitSlash
        if (policy == Prefix.REQUIRED && !explicitSlash) return false
        if (!explicitSlash) {
            if (cmd in BARE_NEEDS_ARG) {
                if (arg.isEmpty()) return false
            } else if (arg.isNotEmpty()) {
                return false
            }
        }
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
        val memKey = if (ev.scene == "group") {
            "${bot.id}_g_${ev.groupOpenId}"
        } else {
            "${bot.id}_c_${ev.userOpenId}"
        }

        val session = AskGate.sessionKey(ev.scene, ev.userOpenId, ev.groupOpenId)
        return when (cmd) {
            "reset", Txt.CMD_WORD_RESET -> {
                Memory.clear(ctx, memKey)
                ReplySender.reply(bot, ev, Txt.CMD_RESET_DONE)
                true
            }
            "ping", Txt.CMD_WORD_PING -> {
                ReplySender.reply(bot, ev, Txt.CMD_PING_ALIVE)
                true
            }
            "voicetest", Txt.CMD_WORD_VOICE_TEST -> {
                if (!AuthStore.isOwnerOnly(ev.userOpenId)) {
                    ReplySender.reply(bot, ev, Txt.VOICE_TEST_DENIED)
                    return true
                }
                val sample = synthesize(ctx, Txt.VOICE_TEST_TEXT)
                if (sample == null) {
                    ReplySender.reply(bot, ev, Txt.VOICE_TEST_UNAVAILABLE)
                    return true
                }
                val (name, bytes) = sample
                val target = if (ev.scene == "group") ev.groupOpenId else ev.userOpenId
                Logger.i(
                    "Api",
                    "语音测试：${name}，${bytes.size} 字节，接收方 ${ev.scene}:$target"
                )
                val msgId = ev.messageId.ifEmpty { null }
                val ok = runCatching {
                    QqApi.sendVoice(
                        bot, ev.scene, target, name, bytes, msgId,
                        ReplySender.allocSeq(msgId)
                    )
                }.getOrElse { e ->
                    Logger.w("Api", "语音测试抛异常：${e.javaClass.simpleName}: ${e.message}")
                    false
                }
                ReplySender.reply(
                    bot, ev,
                    if (ok) Txt.VOICE_TEST_OK else Txt.VOICE_TEST_FAILED
                )
                true
            }
            "help", Txt.CMD_WORD_HELP -> {
                ReplySender.reply(bot, ev, helpText())
                true
            }

            Txt.CMD_WORD_BIND, "bindowner", Txt.CMD_WORD_BIND_ALT -> {
                if (arg.isEmpty()) {
                    ReplySender.reply(
                        bot, ev,
                        Txt.CMD_BIND_USAGE + "\n" + Txt.CMD_BIND_HINT
                    )
                    return true
                }
                if (AuthStore.hasOwner) {
                    val isMe = AuthStore.ownerOpenId == ev.userOpenId
                    ReplySender.reply(
                        bot, ev,
                        if (isMe) Txt.CMD_BIND_ALREADY_SELF
                        else Txt.CMD_BIND_ALREADY_OTHER
                    )
                    return true
                }
                val r = AuthStore.consumeCode(arg)
                r.onSuccess {
                    AuthStore.bindOwner(ev.userOpenId, ev.raw.optString("username", ""))
                    Logger.i(
                        "Auth",
                        String.format(Locale.US, Txt.CMD_BIND_OWNER_FMT, AuthStore.mask(ev.userOpenId))
                    )
                    val nm = if (ev.scene == "group") OwnerClaim.lastClaimName(ev.userOpenId) else ""
                    if (nm.isNotBlank()) {
                        runCatching { MemberRegistry.setNote(bot.id, ev.groupOpenId, ev.userOpenId, nm) }
                    }
                    ReplySender.reply(
                        bot, ev,
                        Txt.CMD_BIND_OK + "\n" +
                            (if (nm.isNotBlank()) String.format(Txt.OWNER_VERIFY_DONE_FMT, nm) + "\n" else "") +
                            Txt.CMD_WHOAMI_OPENID + AuthStore.mask(ev.userOpenId) + "\n" +
                            Txt.CMD_BIND_OK_HINT
                    )
                }.onFailure { e ->
                    ReplySender.reply(bot, ev, e.message ?: Txt.CMD_BIND_FAILED)
                }
                true
            }
            Txt.CMD_WORD_UNBIND, "unbindowner" -> {
                if (!AuthStore.isOwnerOnly(ev.userOpenId)) {
                    ReplySender.reply(bot, ev, Txt.CMD_UNBIND_DENIED)
                    return true
                }
                AuthStore.unbindOwner()
                ReplySender.reply(bot, ev, Txt.CMD_UNBIND_OK)
                true
            }

            Txt.CMD_WORD_GRANT, "addadmin" -> {
                if (!AuthStore.isOwnerOnly(ev.userOpenId)) {
                    ReplySender.reply(bot, ev, Txt.CMD_GRANT_DENIED)
                    return true
                }

                val target = if (arg.isEmpty()) ev.userOpenId else arg
                val scope = if (ev.scene == "group") ev.groupOpenId else ""
                val r = AuthStore.addAdmin(
                    AuthStore.Admin(openId = target, scope = scope, note = Txt.CMD_GRANT_REASON)
                )
                ReplySender.reply(
                    bot, ev,
                    r.fold(
                        onSuccess = {
                            String.format(Locale.US, Txt.CMD_GRANT_OK_FMT, AuthStore.mask(target)) + "\n" +
                                Txt.CMD_GRANT_SCOPE_LABEL +
                                (if (scope.isEmpty()) Txt.CMD_SCOPE_ALL else Txt.CMD_SCOPE_GROUP_ONLY)
                        },
                        onFailure = { it.message ?: Txt.CMD_GRANT_FAILED }
                    )
                )
                true
            }
            Txt.CMD_WORD_REVOKE, "rmadmin" -> {
                if (!AuthStore.isOwnerOnly(ev.userOpenId)) {
                    ReplySender.reply(bot, ev, Txt.CMD_REVOKE_DENIED)
                    return true
                }
                val target = if (arg.isEmpty()) ev.userOpenId else arg
                val scope = if (ev.scene == "group") ev.groupOpenId else ""
                var ok = AuthStore.removeAdmin(target, scope)
                if (!ok) ok = AuthStore.removeAdmin(target, "")
                ReplySender.reply(
                    bot, ev,
                    if (ok) String.format(Locale.US, Txt.CMD_REVOKE_OK_FMT, AuthStore.mask(target))
                    else Txt.CMD_REVOKE_NOT_FOUND
                )
                true
            }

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
            else -> handlePlugin(ctx, bot, ev, cmd, arg)
        }
    }

    fun handlePlugin(
        ctx: Context,
        bot: Config.Bot,
        ev: BotClient.Event,
        name: String,
        arg: String
    ): Boolean {
        if (name.isEmpty()) return false
        if (name == "plugins" || name == Txt.CMD_WORD_PLUGINS) {
            val list = PluginRegistry.groups()
            if (list.isEmpty()) {
                ReplySender.reply(
                    bot, ev,
                    String.format(
                        Locale.US, Txt.CMD_PLUGIN_EMPTY_FMT,
                        PluginRegistry.containerDir()
                    )
                )
            } else {
                val sb = StringBuilder(String.format(Locale.US, Txt.CMD_PLUGIN_COUNT_FMT, list.size) + "\n")
                for (p in list) {
                    sb.append("\n${p.name} v${p.version}  (${p.id})\n")
                    for (c in p.commands) sb.append("  ${c.usage}\n")
                }
                ReplySender.reply(bot, ev, sb.toString().trim())
            }
            return true
        }

        if (name == "reload-plugins" || name == Txt.CMD_WORD_RELOAD) {
            PluginRegistry.reload()
            ReplySender.reply(
                bot, ev,
                String.format(
                    Locale.US, Txt.CMD_RELOAD_OK_FMT,
                    PluginRegistry.groups().size, PluginRegistry.commandNames().size
                )
            )
            return true
        }

        if (name == "whoami" || name == Txt.CMD_WORD_WHOAMI) {
            val sb = StringBuilder()
            sb.append(Txt.CMD_WHOAMI_SCENE)
                .append(if (ev.scene == "group") Txt.CMD_SCENE_GROUP else Txt.CMD_SCENE_C2C)
                .append("\n")
            sb.append(Txt.CMD_WHOAMI_OPENID).append("\n").append(ev.userOpenId).append("\n")
            val role = AuthStore.roleOf(ev.userOpenId, ev.groupOpenId)
            sb.append("\n").append(Txt.CMD_WHOAMI_ROLE).append(role.label).append("\n")
            if (role == AuthStore.Role.USER && AuthStore.hasOwner) {
                sb.append(String.format(Locale.US, Txt.CMD_WHOAMI_GRANT_HINT_FMT, ev.userOpenId))
                    .append("\n")
            }
            if (ev.scene == "group") {
                sb.append("\n").append(Txt.CMD_WHOAMI_GROUP_OPENID).append("\n")
                    .append(ev.groupOpenId).append("\n")
                sb.append(Txt.CMD_WHOAMI_GROUP_NOTE).append("\n")
            }

            sb.append("\n").append(Txt.CMD_WHOAMI_SCOPE_NOTE).append("\n")
            sb.append("\n").append(Txt.CMD_WHOAMI_ALLOWED).append(PluginGuard.allowedUsers().size)
            sb.append("\n").append(Txt.CMD_WHOAMI_GROUP_PLUGIN)
                .append(if (PluginGuard.groupEnabled) Txt.CMD_STATE_ON else Txt.CMD_STATE_OFF)
            ReplySender.reply(bot, ev, sb.toString())
            return true
        }

        if (name == "allow" || name == Txt.CMD_WORD_ALLOW) {
            if (!AuthStore.isPrivileged(ev.userOpenId, ev.groupOpenId)) {
                ReplySender.reply(bot, ev, Txt.CMD_ALLOW_DENIED)
                return true
            }

            val target = if (arg.isEmpty()) ev.userOpenId else arg
            PluginGuard.addUser(target)
            ReplySender.reply(
                bot, ev,
                String.format(
                    Locale.US, Txt.CMD_ALLOW_OK_FMT,
                    target, PluginGuard.allowedUsers().size
                )
            )
            return true
        }

        if (name == "disallow" || name == Txt.CMD_WORD_DISALLOW) {
            if (!AuthStore.isPrivileged(ev.userOpenId, ev.groupOpenId)) {
                ReplySender.reply(bot, ev, Txt.CMD_ALLOW_DENIED)
                return true
            }
            if (arg.isEmpty()) {
                ReplySender.reply(bot, ev, Txt.CMD_DISALLOW_USAGE)
                return true
            }
            PluginGuard.removeUser(arg)
            ReplySender.reply(
                bot, ev,
                String.format(Locale.US, Txt.CMD_DISALLOW_OK_FMT, arg, PluginGuard.allowedUsers().size)
            )
            return true
        }

        val pc = PluginRegistry.find(name) ?: return false
        val deny = pluginGate(ev)
        if (deny != null) {
            PluginGuard.audit(ev.scene, ev.userOpenId, ev.groupOpenId, pc.command, false, deny)
            ReplySender.reply(bot, ev, String.format(Locale.US, Txt.CMD_DENY_FMT, deny))
            return true
        }

        if (!pc.allows(ev.scene)) {
            ReplySender.reply(
                bot, ev,
                String.format(
                    Locale.US, Txt.CMD_PLUGIN_SCOPE_DENIED_FMT, pc.command,
                    if (ev.scene == "group") Txt.CMD_SCENE_GROUP else Txt.CMD_SCENE_C2C
                )
            )
            return true
        }

        if (ev.scene == "group") {
            val host = PluginRegistry.findHostOf(pc.command)
            if (!ContextBuilder.pluginAllowed(bot, ev, pc.command, host)) {
                val msg = String.format(Locale.US, Txt.CMD_PLUGIN_GROUP_BLOCKED_FMT, pc.command)
                PluginGuard.audit(ev.scene, ev.userOpenId, ev.groupOpenId, pc.command, false, msg)
                ReplySender.reply(bot, ev, msg)
                return true
            }
        }

        if (pc.confirm) {
            ReplySender.reply(
                bot, ev,
                String.format(Locale.US, Txt.CMD_PLUGIN_CONFIRM_UNSUPPORTED_FMT, pc.command)
            )
            return true
        }

        val args = if (arg.isEmpty()) emptyList() else arg.split(Regex("[\\s\\u3000]+"))
        val r = PluginRunner.run(pc, args, ctx, bridgeOf(bot, ev, arg))
        PluginGuard.audit(ev.scene, ev.userOpenId, ev.groupOpenId, pc.command, r.ok, r.output)
        ReplySender.reply(bot, ev, r.output)
        return true
    }

    private fun bridgeOf(bot: Config.Bot, ev: BotClient.Event, arg: String): PluginBridge.Ctx =
        PluginBridge.Ctx(
            bot = bot,
            scene = ev.scene,
            groupOpenId = ev.groupOpenId,
            userOpenId = ev.userOpenId,
            messageId = ev.messageId,
            text = arg,
            appContext = ctxOf(bot)
        )

    private fun ctxOf(bot: Config.Bot): android.content.Context =
        com.ajx.botforge.App.instance

    private fun pluginGate(ev: BotClient.Event): String? =
        PluginGuard.gate(ev.scene, ev.userOpenId, ev.groupOpenId)

    fun helpText(): String {
        val sb = StringBuilder()
        sb.append(Txt.HELP_TITLE_BUILTIN).append("\n")
        sb.append(Txt.HELP_LINE_RESET).append("\n")
        sb.append(Txt.HELP_LINE_PING).append("\n")
        sb.append(Txt.HELP_LINE_HELP).append("\n")
        sb.append(Txt.HELP_LINE_WHOAMI).append("\n")
        sb.append(Txt.HELP_LINE_ALIAS).append("\n")
        sb.append(Txt.HELP_LINE_NL_PLUGIN).append("\n")
        sb.append(Txt.HELP_LINE_PLUGINS).append("\n")
        sb.append(Txt.HELP_LINE_ASK).append("\n")
        if (AuthStore.hasOwner) {
            sb.append("\n").append(Txt.HELP_TITLE_PREFIX_REQUIRED).append("\n")
            sb.append(Txt.HELP_LINE_BIND).append("\n")
            sb.append(Txt.HELP_LINE_GRANT).append("\n")
            sb.append(Txt.HELP_LINE_REVOKE).append("\n")
            sb.append(Txt.HELP_LINE_UNBIND).append("\n")
            sb.append(Txt.HELP_LINE_ALLOW).append("\n")
            sb.append(Txt.HELP_LINE_DISALLOW).append("\n")
            sb.append(Txt.HELP_LINE_VOICE_TEST).append("\n")
        }
        val plug = PluginRegistry.groups()
        if (plug.isEmpty()) {
            sb.append("\n").append(Txt.HELP_EMPTY_PLUGIN)
        } else {
            sb.append("\n").append(Txt.HELP_TITLE_PLUGIN).append("\n")
            for (p in plug) {
                for (c in p.commands) {
                    sb.append(c.usage).append(" — ").append(c.description).append("\n")
                }
            }
            sb.append("\n").append(Txt.HELP_PLUGIN_DIR).append("\n")
                .append(PluginRegistry.containerDir())
        }
        return sb.toString().trim()
    }
}
