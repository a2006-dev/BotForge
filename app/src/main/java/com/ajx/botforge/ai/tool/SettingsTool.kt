package com.ajx.botforge.ai.tool

import com.ajx.botforge.data.AuthStore
import com.ajx.botforge.data.Config
import org.json.JSONArray
import org.json.JSONObject

/**
 * 让模型通过对话读写设置。
 *
 * 设置项是一个显式白名单，不是反射遍历：
 * 模型只能碰这里列出来的项，每项都写明取值范围和影响。
 * 不开放的东西（模型密钥、access token、机器人凭据）不在这里出现，
 * 也就不存在「模型自己决定改什么」的越权路径。
 */
object SettingsTool {
    private data class Entry(
        val key: String,
        val label: String,
        val type: String,
        val desc: String,
        val min: Int = 0,
        val max: Int = 0,
        val options: List<String> = emptyList(),
        val get: () -> String,
        val set: (String) -> String
    )

    private fun boolEntry(
        key: String,
        label: String,
        desc: String,
        getter: () -> Boolean,
        setter: (Boolean) -> Unit
    ) = Entry(
        key = key,
        label = label,
        type = "boolean",
        desc = desc,
        get = { if (getter()) "true" else "false" },
        set = { raw ->
            val v = parseBool(raw) ?: throw IllegalArgumentException("「$label」只接受 true 或 false")
            setter(v)
            if (getter()) "true" else "false"
        }
    )

    private fun intEntry(
        key: String,
        label: String,
        desc: String,
        min: Int,
        max: Int,
        getter: () -> Int,
        setter: (Int) -> Unit
    ) = Entry(
        key = key,
        label = label,
        type = "number",
        desc = desc,
        min = min,
        max = max,
        get = { getter().toString() },
        set = { raw ->
            val v = raw.trim().toIntOrNull()
                ?: throw IllegalArgumentException("「$label」需要一个整数")
            if (v < min || v > max) {
                throw IllegalArgumentException("「$label」取值 $min 到 $max，$v 超出范围")
            }
            setter(v)
            getter().toString()
        }
    )

    /** 自由文本。给可选值就变成枚举，填错时把可选值列出来。 */
    private fun textEntry(
        key: String,
        label: String,
        desc: String,
        getter: () -> String,
        setter: (String) -> Unit,
        options: List<String> = emptyList(),
        maxLen: Int = 500
    ) = Entry(
        key = key,
        label = label,
        type = if (options.isEmpty()) "text" else "select",
        desc = if (options.isEmpty()) desc else desc + "，可选：" + options.joinToString("/"),
        options = options,
        get = { getter() },
        set = { raw ->
            val v = raw.trim()
            if (v.length > maxLen) throw IllegalArgumentException("「$label」最多 $maxLen 个字符，收到 ${v.length} 个")
            if (options.isNotEmpty() && v !in options) {
                throw IllegalArgumentException("「$label」只能取：" + options.joinToString("、") + "，收到「$v」")
            }
            setter(v)
            getter()
        }
    )

    /**
     * 时间段，形如 9:00-23:00。
     *
     * 允许留空（表示不限时段），也允许跨午夜（22:00-6:00）。
     * 格式不对就直接报错，不要让一个错的值静默变成「全天」。
     */
    private fun windowEntry(
        key: String,
        label: String,
        desc: String,
        getter: () -> String,
        setter: (String) -> Unit
    ) = Entry(
        key = key,
        label = label,
        type = "text",
        desc = desc + "，格式 9:00-23:00，留空表示不限",
        get = { getter() },
        set = { raw ->
            val v = raw.trim()
            if (v.isNotEmpty()) {
                val parts = v.split("-")
                if (parts.size != 2) throw IllegalArgumentException("「$label」要写成 9:00-23:00 这样")
                fun ok(t: String): Boolean {
                    val hm = t.trim().split(":")
                    if (hm.size != 2) return false
                    val h = hm[0].toIntOrNull() ?: return false
                    val m = hm[1].toIntOrNull() ?: return false
                    return h in 0..23 && m in 0..59
                }
                if (!ok(parts[0]) || !ok(parts[1])) {
                    throw IllegalArgumentException("「$label」里的时间要写成 9:00 这种 24 小时制")
                }
            }
            setter(v)
            getter()
        }
    )

    private fun parseBool(raw: String): Boolean? = when (raw.trim().lowercase()) {
        "true", "1", "on", "开", "开启", "是" -> true
        "false", "0", "off", "关", "关闭", "否" -> false
        else -> null
    }

    private val ENTRIES: List<Entry> by lazy {
        listOf(
            boolEntry(
                "agent_enabled",
                "AI 工具总开关",
                "关掉后 AI 不能再调用任何工具，包括执行命令与插件",
                { Config.agentEnabled },
                { Config.agentEnabled = it }
            ),
            boolEntry(
                "search_enabled",
                "联网搜索",
                "关掉后 AI 不再联网搜索",
                { Config.searchEnabled },
                { Config.searchEnabled = it }
            ),
            boolEntry(
                "natural_tone",
                "自然口语",
                "关掉后回复会更像播报，去掉口语化规则",
                { Config.naturalTone },
                { Config.naturalTone = it }
            ),
            boolEntry(
                "reply_by_quote",
                "被 @ 时引用回复",
                "群里被艾特时用引用消息回复那条 @ 我的消息；关掉就是普通回复",
                { Config.replyByQuote },
                { Config.replyByQuote = it }
            ),
            boolEntry(
                "mood_enabled",
                "情绪状态",
                "关掉后不再维护与展示情绪",
                { Config.moodEnabled },
                { Config.moodEnabled = it }
            ),
            boolEntry(
                "voice_reply_enabled",
                "语音回复",
                "开的时候会用 TTS 回语音",
                { Config.voiceReplyEnabled },
                { Config.voiceReplyEnabled = it }
            ),
            boolEntry(
                "proactive_enabled",
                "主动开口",
                "允许机器人在没人说话时自己找话题",
                { Config.proactiveEnabled },
                { Config.proactiveEnabled = it }
            ),
            boolEntry(
                "auto_restart",
                "断线自动重连",
                "关掉后掉线不会自己恢复",
                { Config.autoRestart },
                { Config.autoRestart = it }
            ),
            intEntry(
                "tool_max_rounds",
                "工具最大轮数",
                "一次回复里最多连续调用几轮工具，太大容易长时间不回复",
                1,
                20,
                { Config.toolMaxRounds },
                { Config.toolMaxRounds = it }
            ),
            intEntry(
                "voice_reply_max_chars",
                "语音回复字数上限",
                "超过这个长度的回复改发文字",
                10,
                120,
                { Config.voiceReplyMaxChars },
                { Config.voiceReplyMaxChars = it }
            ),
            intEntry(
                "proactive_min_gap_min",
                "主动开口最小间隔",
                "两次主动开口至少隔多少分钟",
                1,
                1440,
                { Config.proactiveMinGapMin },
                { Config.proactiveMinGapMin = it }
            ),
            intEntry(
                "proactive_daily_limit",
                "主动开口每日上限",
                "一天最多主动开口几次",
                1,
                200,
                { Config.proactiveDailyLimit },
                { Config.proactiveDailyLimit = it }
            ),

            // ---- 以下为补齐项：界面里能改的，对话里也要能改 ----
            boolEntry(
                "auto_start",
                "开机自启",
                "开机后自动把服务拉起来",
                { Config.autoStart },
                { Config.autoStart = it }
            ),
            boolEntry(
                "keep_alive",
                "后台保活",
                "尽量不让系统杀掉服务；关掉更省电，但可能收不到消息",
                { Config.keepAlive },
                { Config.keepAlive = it }
            ),
            boolEntry(
                "mood_send_image",
                "情绪配图",
                "有情绪时顺带发一张表情图",
                { Config.moodSendImage },
                { Config.moodSendImage = it }
            ),
            boolEntry(
                "log_enabled",
                "记录日志",
                "关掉后不再写运行日志，排查问题会变难",
                { Config.logEnabled },
                { Config.logEnabled = it }
            ),
            textEntry(
                "search_trigger",
                "联网搜索触发方式",
                "model 由模型自己决定要不要搜，always 每条都先搜",
                { Config.searchTrigger },
                { Config.searchTrigger = it },
                options = listOf("model", "always")
            ),
            windowEntry(
                "proactive_window",
                "主动开口时段",
                "只在这个时间段里主动找人说话",
                { Config.proactiveWindow },
                { Config.proactiveWindow = it }
            ),
            intEntry(
                "proactive_quiet_min",
                "对方说话后静默",
                "对方刚说完话，这么多分钟内不主动开口",
                0,
                1440,
                { Config.proactiveQuietMin },
                { Config.proactiveQuietMin = it }
            ),
            intEntry(
                "proactive_min_chars",
                "主动开口最短字数",
                "想说的话短于这个长度就不发",
                1,
                200,
                { Config.proactiveMinChars },
                { Config.proactiveMinChars = it }
            ),
            textEntry(
                "proactive_targets",
                "主动开口对象",
                "允许主动搭话的会话，格式见说明",
                { Config.proactiveTargets },
                { Config.proactiveTargets = it },
                maxLen = 2000
            ),
            textEntry(
                "proactive_prompt",
                "主动开口提示词",
                "给模型的额外要求，留空用内置风格",
                { Config.proactivePrompt },
                { Config.proactivePrompt = it },
                maxLen = 2000
            )
        )
    }

    private fun find(key: String): Entry? = ENTRIES.firstOrNull { it.key == key }

    private fun schema(): JSONObject {
        val props = JSONObject()
        for (e in ENTRIES) {
            val o = JSONObject().put("description", e.label + "：" + e.desc)
            when (e.type) {
                "boolean" -> o.put("type", "boolean")
                "number" -> o.put("type", "integer").put("minimum", e.min).put("maximum", e.max)
                "select" -> o.put("type", "string")
                    .put("enum", JSONArray().also { arr -> e.options.forEach { arr.put(it) } })
                else -> o.put("type", "string")
            }
            props.put(e.key, o)
        }
        return JSONObject()
            .put("type", "object")
            .put("properties", props)
            .put("required", JSONArray())
    }

    /**
     * 设置只对主人开放。
     *
     * 这些是整机配置，改一下会影响所有群和所有人，不是某个群友能决定的事。
     * 管理员也不行：管理员管的是本群秩序，不是应用配置。
     */
    private fun ownerOnly(ctx: AuditContext): String? {
        val uid = ctx.userOpenId.orEmpty()
        if (uid.isEmpty()) return "拿不到当前用户身份，无法确认是主人，设置不改。"
        if (!AuthStore.isOwnerOnly(uid)) {
            return "设置只有主人能改。你不是主人，这次不改。" +
                "需要调整就让主人来说，或者让主人自己在应用里改。"
        }
        return null
    }

    object ListTool : Tool {
        override val name = "list_settings"
        override val description =
            "列出当前可以通过对话修改的设置项与它们的现值。用户问「现在是什么设置」「你能改什么」时用它。" +
                "只有主人能调用；不是主人会直接失败，此时如实告诉对方这事得主人来做。"
        override val parameters: JSONObject = noParams()
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            ownerOnly(ctx)?.let { return ToolResult.fail(it) }
            val sb = StringBuilder("可改的设置（key / 现值 / 说明）：\n")
            for (e in ENTRIES) {
                val range = when (e.type) {
                    "boolean" -> "true|false"
                    "number" -> "${e.min}~${e.max}"
                    "select" -> e.options.joinToString("|")
                    else -> "文本"
                }
                sb.append("- ${e.key} = ${e.get()}  [$range]  ${e.label}：${e.desc}\n")
            }
            sb.append("\n改动用 set_setting，key 必须是上面出现过的。")
            return ToolResult.ok(sb.toString().trim())
        }
    }

    object SetTool : Tool {
        override val name = "set_setting"
        override val description =
            "修改一个设置项并立即生效。用户说「把联网搜索关了」「主动开口一天最多 3 次」这类话时用它，" +
                "不要让用户自己去设置页翻。**只有主人能改**，不是主人会失败，" +
                "此时说明原因即可，不要反复试。key 只能取 list_settings 里出现过的；" +
                "值超范围会失败并返回允许范围，不要重试同样的值。"
        override val parameters: JSONObject = schema()
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            ownerOnly(ctx)?.let { return ToolResult.fail(it) }
            val key = args.optString("key").trim().ifEmpty {
                val first = args.keys().asSequence().firstOrNull { it != "key" && it != "value" }
                first ?: return ToolResult.fail("没有给出要改的设置项")
            }
            val e = find(key)
                ?: return ToolResult.fail(
                    "没有「$key」这个设置项。可改的有：" + ENTRIES.joinToString("、") { it.key }
                )
            val raw = when {
                args.has("value") -> args.opt("value")?.toString() ?: ""
                args.has(key) -> args.opt(key)?.toString() ?: ""
                else -> return ToolResult.fail("没有给出「${e.label}」的新值")
            }
            return try {
                val before = e.get()
                val after = e.set(raw)
                ToolResult.ok("${e.label}：$before → $after")
            } catch (ex: IllegalArgumentException) {
                ToolResult.fail(ex.message ?: "设置失败")
            } catch (ex: Exception) {
                ToolResult.fail("设置失败：${ex.message}")
            }
        }
    }
}