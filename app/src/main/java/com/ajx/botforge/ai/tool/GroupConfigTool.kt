package com.ajx.botforge.ai.tool

import com.ajx.botforge.data.AuthStore
import com.ajx.botforge.data.Config
import org.json.JSONArray
import org.json.JSONObject

/**
 * 让模型通过对话改「本群」的配置。
 *
 * 为什么单独做一个工具：群配置存在 Bot 的 groups 数组里，不是全局 Config，
 * 改一项要读整份 bots、替换目标群、再写回。这件事不该让模型拼 JSON。
 *
 * 权限：群配置影响本群所有人，所以要求发话人是主人或管理员，
 * 而且只能改自己所在的这个群 —— 不接受模型指定别的群。
 */
object GroupConfigTool {
    private data class Field(
        val key: String,
        val label: String,
        val desc: String,
        val kind: String,
        val options: List<String> = emptyList(),
        val min: Int = 0,
        val max: Int = 0
    )

    private val FIELDS = listOf(
        Field("enabled", "在本群启用", "关掉后机器人在这个群完全不说话", "bool"),
        Field("require_at", "必须 @ 才回", "开着时只有 @ 机器人才回复，其它消息只进上下文", "bool"),
        Field("tools_enabled", "允许用工具", "关掉后本群不能用命令、插件等工具", "bool"),
        Field("voice_enabled", "允许语音回复", "开着时本群可能收到语音", "bool"),
        Field("meme_enabled", "允许发表情", "关掉后本群不发图片表情", "bool"),
        Field(
            "reply_chance", "回复概率", "0 到 100，被 @ 之外的消息按这个概率决定回不回",
            "int", min = 0, max = 100
        ),
        Field(
            "batch_window_ms", "连续消息合并窗口", "毫秒。刚回过一句后这段时间内不再接话",
            "int", min = 0, max = 60000
        ),
        Field("quiet_range", "免打扰时段", "格式 23:00-8:00，留空表示没有", "text"),
        Field("tool_allow", "允许的工具白名单", "逗号分隔，留空表示全部允许", "text"),
        Field("plugin_allow", "允许的插件白名单", "逗号分隔，留空表示全部允许", "text")
    )

    private fun schema(): JSONObject {
        val props = JSONObject()
        for (f in FIELDS) {
            val o = JSONObject().put("description", f.label + "：" + f.desc)
            when (f.kind) {
                "bool" -> o.put("type", "boolean")
                "int" -> o.put("type", "integer").put("minimum", f.min).put("maximum", f.max)
                else -> o.put("type", "string")
            }
            props.put(f.key, o)
        }
        return JSONObject()
            .put("type", "object")
            .put("properties", JSONObject().put("changes", JSONObject()
                .put("type", "object")
                .put("properties", props)
                .put("description", "要改的项。只写需要改的，没写的保持原样")))
            .put("required", JSONArray().put("changes"))
    }

    /**
     * 群配置影响所有人，要求主人或管理员。
     *
     * 这里用群内的角色判断，不用 isOwnerOnly：管理员管本群秩序是合理的，
     * 但他改不了别的群，也改不了全局设置。
     */
    private fun guard(ctx: AuditContext): String? {
        if (ctx.scene != "group") return "群配置只能在群聊里改，现在不是群聊场景。"
        val uid = ctx.userOpenId.orEmpty()
        if (uid.isEmpty()) return "拿不到当前用户身份，无法确认权限，这次不改。"
        if (!AuthStore.isPrivileged(uid, ctx.groupOpenId)) {
            return "群配置只有主人或管理员能改。你不是，这次不改；需要调整让主人或管理员来说。"
        }
        return null
    }

    private fun parseBool(raw: String): Boolean? = when (raw.trim().lowercase()) {
        "true", "1", "on", "开", "开启", "是" -> true
        "false", "0", "off", "关", "关闭", "否" -> false
        else -> null
    }

    object GetTool : Tool {
        override val name = "get_group_config"
        override val description =
            "查看本群当前的机器人配置（是否启用、是否必须 @、回复概率、免打扰时段等）。" +
                "用户问「这个群现在什么设置」时用它。只有主人或管理员能看。"
        override val parameters: JSONObject = noParams()
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            guard(ctx)?.let { return ToolResult.fail(it) }
            val bot = Config.loadBots().firstOrNull { it.id == ctx.botId }
                ?: return ToolResult.fail("找不到当前机器人配置")
            val g = bot.groups.firstOrNull { it.groupOpenId == ctx.groupOpenId }
                ?: return ToolResult.fail("这个群还没加进配置，先在 App 里加一下")
            val sb = StringBuilder("本群配置：\n")
            sb.append("- enabled = ${g.enabled}  在本群启用\n")
            sb.append("- require_at = ${g.requireAt}  必须 @ 才回\n")
            sb.append("- tools_enabled = ${g.toolsEnabled}  允许用工具\n")
            sb.append("- voice_enabled = ${g.voiceEnabled}  允许语音回复\n")
            sb.append("- meme_enabled = ${g.memeEnabled}  允许发表情\n")
            sb.append("- reply_chance = ${g.replyChance}  回复概率 0~100\n")
            sb.append("- batch_window_ms = ${g.batchWindowMs}  连续消息合并窗口\n")
            sb.append("- quiet_range = ${g.quietRange.ifEmpty { "（无）" }}  免打扰时段\n")
            sb.append("- tool_allow = ${g.toolAllow.ifEmpty { "（全部）" }}  工具白名单\n")
            sb.append("- plugin_allow = ${g.pluginAllow.ifEmpty { "（全部）" }}  插件白名单\n")
            sb.append("\n改动用 set_group_config。")
            return ToolResult.ok(sb.toString().trim())
        }
    }

    object SetTool : Tool {
        override val name = "set_group_config"
        override val description =
            "修改本群的机器人配置并立即生效，例如「这个群别 @ 也回」「回复概率调到 30」「晚上 11 点后别说话」。" +
                "只有主人或管理员能改，且只能改当前所在的群。" +
                "key 只能取 get_group_config 里出现过的；值超范围会失败并说明范围，不要重试同样的值。"
        override val parameters: JSONObject = schema()
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            guard(ctx)?.let { return ToolResult.fail(it) }
            val changes = args.optJSONObject("changes")
                ?: return ToolResult.fail("没有给出要改的内容")

            val bots = Config.loadBots()
            val bi = bots.indexOfFirst { it.id == ctx.botId }
            if (bi < 0) return ToolResult.fail("找不到当前机器人配置")
            val bot = bots[bi]
            val gi = bot.groups.indexOfFirst { it.groupOpenId == ctx.groupOpenId }
            if (gi < 0) return ToolResult.fail("这个群还没加进配置，先在 App 里加一下")
            val old = bot.groups[gi]

            var g = old
            val done = ArrayList<String>(4)
            val it = changes.keys()
            while (it.hasNext()) {
                val key = it.next()
                val f = FIELDS.firstOrNull { it.key == key }
                    ?: return ToolResult.fail(
                        "没有「$key」这个群配置项。可改的有：" + FIELDS.joinToString("、") { it.key }
                    )
                val raw = changes.opt(key)?.toString() ?: ""
                when (f.key) {
                    "enabled" -> g = g.copy(enabled = parseBool(raw)
                        ?: return ToolResult.fail("「${f.label}」只接受 true 或 false"))
                    "require_at" -> g = g.copy(requireAt = parseBool(raw)
                        ?: return ToolResult.fail("「${f.label}」只接受 true 或 false"))
                    "tools_enabled" -> g = g.copy(toolsEnabled = parseBool(raw)
                        ?: return ToolResult.fail("「${f.label}」只接受 true 或 false"))
                    "voice_enabled" -> g = g.copy(voiceEnabled = parseBool(raw)
                        ?: return ToolResult.fail("「${f.label}」只接受 true 或 false"))
                    "meme_enabled" -> g = g.copy(memeEnabled = parseBool(raw)
                        ?: return ToolResult.fail("「${f.label}」只接受 true 或 false"))
                    "reply_chance" -> {
                        val v = raw.trim().toIntOrNull()
                            ?: return ToolResult.fail("「${f.label}」需要一个 0~100 的整数")
                        if (v !in f.min..f.max) {
                            return ToolResult.fail("「${f.label}」取值 ${f.min}~${f.max}，$v 超出范围")
                        }
                        g = g.copy(replyChance = v)
                    }
                    "batch_window_ms" -> {
                        val v = raw.trim().toIntOrNull()
                            ?: return ToolResult.fail("「${f.label}」需要一个整数毫秒值")
                        if (v !in f.min..f.max) {
                            return ToolResult.fail("「${f.label}」取值 ${f.min}~${f.max}，$v 超出范围")
                        }
                        g = g.copy(batchWindowMs = v)
                    }
                    "quiet_range" -> g = g.copy(quietRange = raw.trim())
                    "tool_allow" -> g = g.copy(toolAllow = raw.trim())
                    "plugin_allow" -> g = g.copy(pluginAllow = raw.trim())
                }
                done.add(f.label)
            }

            val groups = bot.groups.toMutableList()
            groups[gi] = g
            bots[bi] = bot.copy(groups = groups)
            Config.saveBots(bots)
            return ToolResult.ok("本群已更新：" + done.joinToString("、"))
        }
    }
}
