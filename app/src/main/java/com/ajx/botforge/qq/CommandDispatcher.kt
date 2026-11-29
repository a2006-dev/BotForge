package com.ajx.botforge.qq

import android.content.Context
import com.ajx.botforge.ai.Memory
import com.ajx.botforge.ai.tool.AskGate
import com.ajx.botforge.data.AuthStore
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.plugin.PluginGuard
import com.ajx.botforge.plugin.PluginRegistry
import com.ajx.botforge.plugin.PluginRunner

/**
 * 指令路由：内置指令与插件指令。
 *
 * 抽出的原因：指令是消息主流程之外的第二套入口，一旦认领就整条消息结束，
 * 不会再走模型。它自己有一份很长的分支表（主人绑定、授权、ASK 确认）、
 * 一套插件查找与白名单校验，和「怎么问模型」毫无关系。混在主流程里，
 * handle 的主线会被这些分支切碎，改一条指令也得先翻过模型调用那段。
 *
 * 语义与原 MessageHandler 内部实现逐字一致：分支顺序、变量名、
 * 所有用户可见文案（含 TXT_NEEDED 标记）都没有动。发送统一走
 * ReplySender，与本文件拆分前调的是同一份实现。
 */
object CommandDispatcher {

    // ------------------------------------------------------------ 内置指令
    fun handleCommand(
        ctx: Context,
        bot: Config.Bot,
        ev: BotClient.Event,
        text: String
    ): Boolean {
        // 命令名解析：只取第一个词，且必须对「全角空格 / 连续空白 / CQ 前缀」都成立。
        // 旧实现用 substringBefore(' ')，只认半角空格：用户用全角空格分隔时
        // cmd 会变成整串「/绑定主人　ABC123」，匹配不到任何分支，于是消息
        // 掉进模型当成闲聊，表现为「机器人答非所问」。
        val head = text.trimStart()
            .replace(Regex("^\\[CQ:[^\\]]*\\]"), "")
            .trimStart()
        val cmd = head.split(Regex("[\\s\\u3000]+"), limit = 2)
            .firstOrNull().orEmpty().lowercase()
        val memKey = if (ev.scene == "group") {
            "${bot.id}_g_${ev.groupOpenId}"
        } else {
            "${bot.id}_c_${ev.userOpenId}"
        }
        return when (cmd) {
            "/reset", "/清空" -> {
                Memory.clear(ctx, memKey)
                ReplySender.reply(bot, ev, "上下文已清空。")
                true
            }
            "/ping", "/在吗" -> {
                ReplySender.reply(bot, ev, "在。")
                true
            }
            "/help", "/帮助" -> {
                ReplySender.reply(bot, ev, helpText())
                true
            }
            // ------------------------------------------------ 主人绑定
            // 参考云崽：#设置主人 → 机器人回验证码 → 用户原样回复。
            // 本项目把「生成」放在 APP 里（避免任何人在群里就能触发绑定流程，
            // 那样等于把主人位开放给第一个看到消息的人），
            // 群里只负责「校验并绑定」，所以这里只有一条指令。
            "/绑定主人", "/bindowner", "/设置主人" -> {
                // 与 cmd 解析保持同一套分隔规则（半角空格 / 全角空格 / 连续空白均可）
                val code = head.split(Regex("[\\s\\u3000]+"), limit = 2)
                    .getOrNull(1).orEmpty().trim()
                if (code.isEmpty()) {
                    ReplySender.reply(
                        bot, ev,
                        "用法：/绑定主人 验证码\n" +
                            "验证码请先在 BotForge APP 的「主人绑定」页点「生成验证码」，\n" +
                            "再点「复制命令」，把复制到的整行直接发给我即可。"
                    )
                    return true
                }
                if (AuthStore.hasOwner) {
                    val isMe = AuthStore.ownerOpenId == ev.userOpenId
                    ReplySender.reply(
                        bot, ev,
                        if (isMe) "你已经是主人了，无需重复绑定。"
                        else "本机器人已绑定主人，如需更换请先在 APP 里解除绑定。"
                    )
                    return true
                }
                val r = AuthStore.consumeCode(code)
                r.onSuccess {
                    AuthStore.bindOwner(ev.userOpenId, ev.raw.optString("username", ""))
                    Logger.i("Auth", "主人已绑定：${AuthStore.mask(ev.userOpenId)}")
                    ReplySender.reply(
                        bot, ev,
                        "✅ 绑定成功，你现在是本机器人的主人。\n" +
                            "openid：${AuthStore.mask(ev.userOpenId)}\n" +
                            "发送 /help 查看可用指令。"
                    )
                }.onFailure { e ->
                    ReplySender.reply(bot, ev, "❌ " + (e.message ?: "绑定失败"))
                }
                true
            }
            "/解除主人", "/unbindowner" -> {
                if (!AuthStore.isOwnerOnly(ev.userOpenId)) {
                    ReplySender.reply(bot, ev, "⛔ 只有主人本人可以解除绑定。")
                    return true
                }
                AuthStore.unbindOwner()
                ReplySender.reply(bot, ev, "已解除主人绑定。")
                true
            }
            // ------------------------------------------------ 授权管理
            "/授权", "/addadmin" -> {
                if (!AuthStore.isOwnerOnly(ev.userOpenId)) {
                    ReplySender.reply(bot, ev, "⛔ 只有主人可以授予管理员。")
                    return true
                }
                val arg = text.trim().split(Regex("\\s+")).getOrNull(1).orEmpty()
                // 不带参数 = 把当前群设为管理员范围，授权给「发送者」自身。
                // 这是群里最常用的路径：主人在某个群里发 /授权，就把自己设成该群管理员。
                val target = if (arg.isEmpty()) ev.userOpenId else arg
                val scope = if (ev.scene == "group") ev.groupOpenId else ""
                val r = AuthStore.addAdmin(
                    AuthStore.Admin(openId = target, scope = scope, note = "由主人授权")
                )
                ReplySender.reply(
                    bot, ev,
                    r.fold(
                        onSuccess = {
                            "✅ 已授权管理员：${AuthStore.mask(target)}\n" +
                                "范围：" + (if (scope.isEmpty()) "全局（任何场景生效）" else "仅本群")
                        },
                        onFailure = { "❌ " + (it.message ?: "授权失败") }
                    )
                )
                true
            }
            "/取消授权", "/rmadmin" -> {
                if (!AuthStore.isOwnerOnly(ev.userOpenId)) {
                    ReplySender.reply(bot, ev, "⛔ 只有主人可以撤销管理员。")
                    return true
                }
                val arg = text.trim().split(Regex("\\s+")).getOrNull(1).orEmpty()
                val target = if (arg.isEmpty()) ev.userOpenId else arg
                val scope = if (ev.scene == "group") ev.groupOpenId else ""
                // 先尝试精确匹配（同群），再退化到全局条目
                var ok = AuthStore.removeAdmin(target, scope)
                if (!ok) ok = AuthStore.removeAdmin(target, "")
                ReplySender.reply(
                    bot, ev,
                    if (ok) "已撤销管理员：${AuthStore.mask(target)}" else "未找到该管理员。"
                )
                true
            }
            // ------------------------------------------------ ASK 档工具确认
            // AskGate 只登记确认码、不发消息（工具层拿不到会话上下文），
            // 所以「把码变成放行」的唯一入口就是这里的两个指令。
            // 只认主人本人：确认等于放行一次高权限调用，管理员也不行。
            "/确认", "/ask-ok" -> {
                if (!AuthStore.isOwnerOnly(ev.userOpenId)) {
                    ReplySender.reply(bot, ev, "⛔ 只有主人可以确认工具调用。")
                    // TXT_NEEDED: AskDenyNotOwner = "⛔ 只有主人可以确认工具调用。"
                    return true
                }
                // 与 cmd 解析保持同一套分隔规则（半角空格 / 全角空格 / 连续空白均可）
                val code = head.split(Regex("[\\s\\u3000]+"), limit = 2)
                    .getOrNull(1).orEmpty().trim()
                if (code.isEmpty()) {
                    ReplySender.reply(
                        bot, ev,
                        "用法：/确认 确认码\n" +
                            "确认码由机器人在工具被拦下时给出，6 位，60 秒内有效且只能用一次。"
                    )
                    // TXT_NEEDED: AskConfirmUsage = "用法：/确认 确认码\n确认码由机器人在工具被拦下时给出，6 位，60 秒内有效且只能用一次。"
                    return true
                }
                // 先取详情再消费：confirm 成功后这条待确认就没了，事后查不到放行的是哪个工具。
                val p = AskGate.pending(code)
                val who = p?.let { "「${it.toolName}」" }.orEmpty()
                if (AskGate.confirm(code)) {
                    Logger.i("Ask", "主人已确认 ASK 工具：${p?.pkgId}/${p?.toolName}")
                    ReplySender.reply(bot, ev, "✅ 已确认$who，让模型再调用一次就会真实执行。")
                    // TXT_NEEDED: AskConfirmed = "✅ 已确认$who，让模型再调用一次就会真实执行。"
                } else {
                    ReplySender.reply(bot, ev, "❌ 确认码不存在或已过期，请让模型重新发起调用拿新码。")
                    // TXT_NEEDED: AskConfirmInvalid = "❌ 确认码不存在或已过期，请让模型重新发起调用拿新码。"
                }
                true
            }
            "/拒绝", "/ask-no" -> {
                if (!AuthStore.isOwnerOnly(ev.userOpenId)) {
                    ReplySender.reply(bot, ev, "⛔ 只有主人可以拒绝工具调用。")
                    // TXT_NEEDED: AskDenyNotOwner2 = "⛔ 只有主人可以拒绝工具调用。"
                    return true
                }
                val code = head.split(Regex("[\\s\\u3000]+"), limit = 2)
                    .getOrNull(1).orEmpty().trim()
                if (code.isEmpty()) {
                    ReplySender.reply(
                        bot, ev,
                        "用法：/拒绝 确认码\n" +
                            "拒绝会同时撤销该工具已有的授权，下次调用要重新确认。"
                    )
                    // TXT_NEEDED: AskDenyUsage = "用法：/拒绝 确认码\n拒绝会同时撤销该工具已有的授权，下次调用要重新确认。"
                    return true
                }
                val p = AskGate.pending(code)
                val who = p?.let { "「${it.toolName}」" }.orEmpty()
                if (AskGate.deny(code)) {
                    Logger.i("Ask", "主人已拒绝 ASK 工具：${p?.pkgId}/${p?.toolName}")
                    ReplySender.reply(bot, ev, "🚫 已拒绝$who，该工具之前的授权也已撤销。")
                    // TXT_NEEDED: AskDenied = "🚫 已拒绝$who，该工具之前的授权也已撤销。"
                } else {
                    ReplySender.reply(bot, ev, "❌ 确认码不存在或已过期，无需拒绝。")
                    // TXT_NEEDED: AskDenyInvalid = "❌ 确认码不存在或已过期，无需拒绝。"
                }
                true
            }
            else -> handlePlugin(ctx, bot, ev, text, cmd)
        }
    }

    /**
     * 插件路由。返回 true 表示该消息已被插件处理。
     * 安全约束：
     *  - scope 未声明 group 的插件，群里不会执行
     *  - confirm 为 true 的指令需要二次确认（当前先提示，不执行）
     */
    fun handlePlugin(
        ctx: Context,
        bot: Config.Bot,
        ev: BotClient.Event,
        text: String,
        cmdWithSlash: String
    ): Boolean {
        if (!cmdWithSlash.startsWith("/")) return false
        val name = cmdWithSlash.removePrefix("/")
        if (name.isEmpty()) return false

        // /插件 列表
        if (name == "plugins" || name == "插件") {
            val list = PluginRegistry.groups()
            if (list.isEmpty()) {
                ReplySender.reply(bot, ev, "还没有安装任何插件。\n把插件目录放到：\n${PluginRegistry.rootDir()?.absolutePath ?: "-"}")
            } else {
                val sb = StringBuilder("已安装 ${list.size} 个插件\n")
                for (p in list) {
                    sb.append("\n${p.name} v${p.version}  (${p.id})\n")
                    for (c in p.commands) sb.append("  ${c.usage}\n")
                }
                ReplySender.reply(bot, ev, sb.toString().trim())
            }
            return true
        }

        // /reload-plugins 重新扫描
        if (name == "reload-plugins" || name == "重载插件") {
            PluginRegistry.reload()
            ReplySender.reply(bot, ev, "已重新扫描，当前 ${PluginRegistry.groups().size} 个插件，${PluginRegistry.commandNames().size} 条指令。")
            return true
        }

        // /whoami 查看自己的 openid（配白名单用）
        if (name == "whoami" || name == "我是谁") {
            val sb = StringBuilder()
            sb.append("场景：").append(if (ev.scene == "group") "群聊" else "私聊").append("\n")
            sb.append("你的 openid：\n").append(ev.userOpenId).append("\n")
            // 群友辨别的核心：把当前角色直接告诉用户，
            // 否则用户根本不知道自己在这个群里算什麼身份（官方不给 QQ 号，只能靠 openid）。
            val role = AuthStore.roleOf(ev.userOpenId, ev.groupOpenId)
            sb.append("\n你在本场景的身份：").append(role.label).append("\n")
            if (role == AuthStore.Role.USER && AuthStore.hasOwner) {
                sb.append("（如需管理员权限，请让主人发送 /授权 ").append(ev.userOpenId).append("）\n")
            }
            if (ev.scene == "group") {
                sb.append("\n本群 openid：\n").append(ev.groupOpenId).append("\n")
                sb.append("注意：QQ 官方不提供真实群号，只有这个加密 openid。\n")
            }
            // 同一用户跨群 openid 不同，把这一点明说，
            // 否则用户会疑惑「为什么我在 A 群是管理员，在 B 群不是」。
            sb.append("\n提示：同一账号在不同群/单聊里的 openid 不同，\n授权只在对应场景生效。\n")
            sb.append("\n白名单用户数：").append(PluginGuard.allowedUsers().size)
            sb.append("\n群聊插件：").append(if (PluginGuard.groupEnabled) "已开启" else "未开启")
            ReplySender.reply(bot, ev, sb.toString())
            return true
        }

        // /allow <openid> 把某个 openid 加入插件白名单
        // 安全设计：谁都能发这条，但只能在自己还没被限制时用一次；
        // 一旦白名单非空，非白名单用户连 /allow 都调不动（下面有 check）。
        if (name == "allow" || name == "允许") {
            val target = text.trim().split(Regex("\\s+")).getOrNull(1)
                ?: ev.userOpenId   // 不带参数就允许自己
            val users = PluginGuard.allowedUsers()
            if (users.isNotEmpty() && !users.contains(ev.userOpenId)) {
                ReplySender.reply(bot, ev, "⛔ 白名单已配置，你没有权限修改。")
                return true
            }
            PluginGuard.addUser(target)
            ReplySender.reply(bot, ev, "已把 $target 加入插件白名单。\n当前共 ${PluginGuard.allowedUsers().size} 人。")
            return true
        }

        // /disallow <openid> 移出白名单
        if (name == "disallow" || name == "禁止") {
            val users = PluginGuard.allowedUsers()
            if (users.isNotEmpty() && !users.contains(ev.userOpenId)) {
                ReplySender.reply(bot, ev, "⛔ 你不在插件白名单里，无权操作。")
                return true
            }
            val target = text.trim().split(Regex("\\s+")).getOrNull(1)
            if (target == null) {
                ReplySender.reply(bot, ev, "用法：/disallow <openid>")
                return true
            }
            PluginGuard.removeUser(target)
            ReplySender.reply(bot, ev, "已移除 $target。剩余 ${PluginGuard.allowedUsers().size} 人。")
            return true
        }

        val pc = PluginRegistry.find(name) ?: return false

        // P6 安全层：白名单校验
        val deny = PluginGuard.check(ev.scene, ev.userOpenId, ev.groupOpenId)
        if (deny != null) {
            PluginGuard.audit(ev.scene, ev.userOpenId, ev.groupOpenId, pc.command, false, deny)
            ReplySender.reply(bot, ev, "⛔ $deny\n发送 /whoami 查看你的 openid")
            return true
        }

        // 人物维度闸门：群在白名单里只说明「这个群允许跑插件」，不代表群里
        // 任何人都能触发。PluginGuard.check 的群聊分支只判群（它没有管理员
        // 概念），发言者还必须是主人或本群管理员。判据与 Agent 工具链路的
        // ContextBuilder.botAllowedTools 保持一致，避免两条路两套规则。
        //
        // 私聊不在这里判：私聊白名单本身就是人维度（allowedUsers），再加一道
        // 会让被 /allow 授权的人反而用不了自己的白名单。
        if (ev.scene == "group" && !AuthStore.isPrivileged(ev.userOpenId, ev.groupOpenId)) {
            val why = "你需要是主人或本群管理员才能触发插件指令"
            PluginGuard.audit(ev.scene, ev.userOpenId, ev.groupOpenId, pc.command, false, why)
            ReplySender.reply(bot, ev, "⛔ $why\n发送 /whoami 查看你的 openid 与角色")
            return true
        }

        if (!pc.allows(ev.scene)) {
            ReplySender.reply(bot, ev, "指令 /${pc.command} 不允许在${if (ev.scene == "group") "群聊" else "私聊"}中使用。")
            return true
        }

        if (pc.confirm) {
            ReplySender.reply(bot, ev, "指令 /${pc.command} 需要确认后执行（确认功能尚未开放）。")
            return true
        }

        // 参数：指令名之后的部分按空白切分
        val args = text.trim().split(Regex("\\s+")).drop(1)
        val r = PluginRunner.run(pc, args, ctx)
        PluginGuard.audit(ev.scene, ev.userOpenId, ev.groupOpenId, pc.command, r.ok, r.output)
        val body = if (r.ok) r.output else "❌ ${r.output}"
        ReplySender.reply(bot, ev, body)
        return true
    }

    /** 生成帮助文本，内置指令 + 当前场景可用的插件指令 */
    fun helpText(): String {
        val sb = StringBuilder("内置指令\n")
        sb.append("/{reset,clear} 清空上下文\n/{ping,在吗} 测试在线\n/{help,帮助} 本说明\n")
        sb.append("/{whoami,我是谁} 查看我的 openid 与角色\n")
        sb.append("/allow 把自己加入插件白名单\n")
        sb.append("/plugins 插件列表 · /reload-plugins 重扫目录\n")
        // 权限相关指令只在有主人才提示，避免无关用户看到一堆用不了的命令
        if (AuthStore.hasOwner) {
            sb.append("\n权限指令\n")
            sb.append("/绑定主人 验证码 — 首次绑定（验证码在 APP 生成）\n")
            sb.append("/授权 [openid] — 主人授予管理员，群内使用则限本群\n")
            sb.append("/取消授权 [openid] — 主人撤销管理员\n")
            sb.append("/解除主人 — 主人解除绑定\n")
        }
        val plug = PluginRegistry.groups()
        if (plug.isEmpty()) {
            sb.append("\n（未安装插件）")
        } else {
            sb.append("\n插件指令\n")
            for (p in plug) {
                for (c in p.commands) {
                    sb.append(c.usage).append(" — ").append(c.description).append("\n")
                }
            }
            sb.append("\n放插件到：\n").append(PluginRegistry.rootDir()?.absolutePath ?: "-")
        }
        return sb.toString().trim()
    }
}