package com.ajx.botforge.ai.tool

import com.ajx.botforge.data.Config
import com.ajx.botforge.data.MemberRegistry
import com.ajx.botforge.data.MemberResolver
import com.ajx.botforge.qq.QqApi
import org.json.JSONArray
import org.json.JSONObject

/**
 * 群管理工具，直接按名字操作。
 *
 * 模型只会说「把小明禁言」，不会说 openid。这里复用 MemberResolver 做名字解析，
 * 重名和找不到都直接失败并说明原因，不替调用方挑一个 —— 禁言和踢人不可撤销。
 */
object GroupAdminTools {
    private fun membersArg(desc: String): JSONObject = JSONObject()
        .put("type", "string")
        .put("description", desc)

    private fun schema(props: JSONObject, required: List<String>): JSONObject = JSONObject()
        .put("type", "object")
        .put("properties", props)
        .put("required", JSONArray(required))

    private fun botOf(ctx: AuditContext): Config.Bot? =
        Config.loadBots().firstOrNull { it.id == ctx.botId }

    private fun needGroupCtx(ctx: AuditContext): String? = when {
        ctx.scene != "group" -> "这个操作只能在群聊里用，当前是 ${ctx.scene}。"
        ctx.groupOpenId.isEmpty() -> "当前会话没有群标识，没法做群管理。"
        else -> null
    }

    private fun namesToIds(
        bot: Config.Bot,
        groupOpenId: String,
        raw: String
    ): Pair<List<String>, List<String>> {
        val names = raw.split(",", "，", " ", "、").map { it.trim() }.filter { it.isNotEmpty() }
        if (names.isEmpty()) return emptyList<String>() to listOf("没有给出要操作的人")
        val ids = mutableListOf<String>()
        val bad = mutableListOf<String>()
        for (n in names) {
            when (val r = MemberResolver.resolve(bot, groupOpenId, n, allowSync = true)) {
                is MemberResolver.Result.Found -> ids.add(r.memberOpenId)
                is MemberResolver.Result.Ambiguous ->
                    bad.add("「$n」重名：" + r.candidates.joinToString("、") + "，请改用 openid")
                is MemberResolver.Result.Missing -> bad.add("「$n」：" + r.reason)
            }
        }
        return ids to bad
    }

    object WhoIsTool : Tool {
        override val name = "find_member"
        override val description =
            "按名字、备注或 openid 片段查群成员，返回 openid 与当前称呼。" +
                "要把某人禁言、踢出、或想知道某个名字对应谁时，先用它确认是谁，别直接猜 openid。"
        override val parameters: JSONObject = schema(
            JSONObject().put("name", membersArg("昵称、备注或 openid 片段")),
            listOf("name")
        )
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            needGroupCtx(ctx)?.let { return ToolResult.fail(it) }
            val bot = botOf(ctx) ?: return ToolResult.fail("当前会话没有关联的机器人")
            val q = args.optString("name").trim()
            if (q.isEmpty()) return ToolResult.fail("没有给出要查的名字")
            MemberResolver.syncNicks(bot, ctx.groupOpenId)
            val hits = MemberRegistry.findByName(bot.id, ctx.groupOpenId, q)
            if (hits.isEmpty()) {
                val why = MemberResolver.nickUnavailableReason()
                return ToolResult.fail(
                    if (why.isNotEmpty()) "没找到「$q」。$why" else "没找到「$q」。"
                )
            }
            val sb = StringBuilder("「$q」匹配到 ${hits.size} 个成员：\n")
            for (m in hits.distinctBy { it.memberOpenId }.take(10)) {
                sb.append("- ${m.displayName()}  openid=${m.memberOpenId}")
                if (m.nick.isNotEmpty()) sb.append("  昵称=${m.nick}")
                if (m.note.isNotEmpty()) sb.append("  备注=${m.note}")
                sb.append("  发言=${m.messageCount}次\n")
            }
            if (hits.size > 1) sb.append("有多个候选，操作前先问清楚是哪一个，不要自己选。")
            return ToolResult.ok(sb.toString().trim())
        }
    }

    object SyncNicksTool : Tool {
        override val name = "sync_member_nicks"
        override val description =
            "刷新本群成员的昵称表。之后就能按名字识别成员。" +
                "这个接口需要 QQ 开放平台给机器人开白名单，没开时会返回失败原因，不要反复重试。"
        override val parameters: JSONObject = noParams()
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            needGroupCtx(ctx)?.let { return ToolResult.fail(it) }
            val bot = botOf(ctx) ?: return ToolResult.fail("当前会话没有关联的机器人")
            val wrote = MemberResolver.syncNicks(bot, ctx.groupOpenId)
            val why = MemberResolver.nickUnavailableReason()
            return if (wrote) {
                ToolResult.ok("已刷新昵称表。")
            } else {
                ToolResult.fail(if (why.isNotEmpty()) why else "没有拿到任何昵称。")
            }
        }
    }

    object MuteTool : Tool {
        override val name = "mute_member"
        override val description =
            "禁言群成员，按名字指定，不用 openid。用户说「把小明禁言十分钟」时直接用，" +
                "不要让他自己去发命令。重名会失败并列出候选，此时先问用户是哪一个。" +
                "机器人必须是群管理员，否则 QQ 会拒绝。"
        override val parameters: JSONObject = schema(
            JSONObject()
                .put("names", membersArg("成员昵称或备注，多个用逗号分隔"))
                .put(
                    "seconds",
                    JSONObject()
                        .put("type", "integer")
                        .put("description", "禁言秒数，默认 600，最长 ${PluginLimits.MAX_MUTE_SECONDS}")
                        .put("minimum", 1)
                        .put("maximum", PluginLimits.MAX_MUTE_SECONDS)
                ),
            listOf("names")
        )
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            needGroupCtx(ctx)?.let { return ToolResult.fail(it) }
            val bot = botOf(ctx) ?: return ToolResult.fail("当前会话没有关联的机器人")
            val raw = args.optString("names")
            val (ids, bad) = namesToIds(bot, ctx.groupOpenId, raw)
            if (bad.isNotEmpty()) return ToolResult.fail(bad.joinToString("；"))
            if (ids.size > PluginLimits.MAX_MUTE_PER_CALL) {
                return ToolResult.fail("单次最多禁言 ${PluginLimits.MAX_MUTE_PER_CALL} 人，这次给了 ${ids.size} 人")
            }
            val seconds = args.optLong("seconds", 600L)
                .coerceIn(1L, PluginLimits.MAX_MUTE_SECONDS)
            val r = QqApi.muteGroupMembers(bot, ctx.groupOpenId, ids.joinToString(","), seconds)
            return if (r.ok) {
                ToolResult.ok("已禁言 ${ids.size} 人，$seconds 秒。")
            } else {
                ToolResult.fail("禁言失败：" + r.describe())
            }
        }
    }

    object KickTool : Tool {
        override val name = "kick_member"
        override val description =
            "把群成员移出群，按名字指定。用户明确说要踢人时才用，这是不可撤销操作。" +
                "重名会失败并列出候选，此时先问清楚是谁。机器人必须是群管理员。"
        override val parameters: JSONObject = schema(
            JSONObject().put("names", membersArg("成员昵称或备注，多个用逗号分隔")),
            listOf("names")
        )
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            needGroupCtx(ctx)?.let { return ToolResult.fail(it) }
            val bot = botOf(ctx) ?: return ToolResult.fail("当前会话没有关联的机器人")
            val (ids, bad) = namesToIds(bot, ctx.groupOpenId, args.optString("names"))
            if (bad.isNotEmpty()) return ToolResult.fail(bad.joinToString("；"))
            if (ids.size > PluginLimits.MAX_KICK_PER_CALL) {
                return ToolResult.fail("单次最多移出 ${PluginLimits.MAX_KICK_PER_CALL} 人")
            }
            val r = QqApi.kickGroupMembers(bot, ctx.groupOpenId, ids.joinToString(","))
            return if (r.ok) ToolResult.ok("已移出 ${ids.size} 人。")
            else ToolResult.fail("移出失败：" + r.describe())
        }
    }

    /** 与 PluginContract 的上限保持一致，避免两处写不同数字。 */
    private object PluginLimits {
        val MAX_MUTE_SECONDS get() = com.ajx.botforge.plugin.PluginContract.MAX_MUTE_SECONDS
        val MAX_MUTE_PER_CALL get() = com.ajx.botforge.plugin.PluginContract.MAX_MUTE_PER_CALL
        val MAX_KICK_PER_CALL get() = com.ajx.botforge.plugin.PluginContract.MAX_KICK_PER_CALL
    }
}