package com.ajx.botforge.ai.tool

import com.ajx.botforge.data.AuthStore
import com.ajx.botforge.data.Config
import org.json.JSONArray
import org.json.JSONObject

/**
 * 让模型改「自己现在用的这套人设」。
 *
 * 这是 harness 的关键一环：人设是外壳，但外壳怎么说话得能调。
 * 用户说「以后别叫我主人」「语气别那么甜」「记忆短一点」时，
 * 模型应该自己改，而不是让用户去界面里找。
 *
 * 只动当前机器人绑定的那一份人设，不碰别人的；也改不了模型和凭据。
 */
object PersonaTool {
    private fun ownerOnly(ctx: AuditContext): String? {
        val uid = ctx.userOpenId.orEmpty()
        if (uid.isEmpty()) return "拿不到当前用户身份，无法确认是主人，人设不改。"
        if (!AuthStore.isOwnerOnly(uid)) {
            return "人设只有主人能改。你不是，这次不改；要调整就让主人来说。"
        }
        return null
    }

    private fun personaOf(botId: String): Pair<Config.Bot, Int>? {
        val bots = Config.loadBots()
        val bi = bots.indexOfFirst { it.id == botId }
        if (bi < 0) return null
        return bots[bi] to bi
    }

    object GetTool : Tool {
        override val name = "get_persona"
        override val description =
            "查看当前机器人正在用的人设：名字、称呼、语气、记忆开关与深度、温度。限主人。"
        override val parameters: JSONObject = noParams()
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            ownerOnly(ctx)?.let { return ToolResult.fail(it) }
            val (bot, _) = personaOf(ctx.botId)
                ?: return ToolResult.fail("找不到当前机器人配置")
            val p = Config.loadPersonas().firstOrNull { it.id == bot.personaId }
                ?: return ToolResult.fail("这个机器人还没绑定人设，先在 App 里建一个")
            val sb = StringBuilder("当前人设：\n")
            sb.append("- name = ${p.name}  名字\n")
            sb.append("- address = ${p.address}  怎么称呼对方\n")
            sb.append("- tone = ${p.tone.ifEmpty { "（未设）" }}  语气\n")
            sb.append("- memory_enabled = ${p.memoryEnabled}  是否记忆上下文\n")
            sb.append("- memory_depth = ${p.memoryDepth}  记住最近多少条\n")
            sb.append("- temperature = ${p.temperature}  发挥程度 0~2\n")
            sb.append("- max_tokens = ${p.maxTokens}  单条回复长度上限\n")
            sb.append("- prompt（人设正文，${p.prompt.length} 字）：${p.prompt.take(200)}")
            if (p.prompt.length > 200) sb.append("…")
            sb.append("\n\n改动用 set_persona。")
            return ToolResult.ok(sb.toString().trim())
        }
    }

    object SetTool : Tool {
        override val name = "set_persona"
        override val description =
            "修改当前机器人的人设并立即生效，例如「以后叫我老板」「语气再冷淡点」「记忆只留最近 10 条」。" +
                "限主人。key 只能取 get_persona 里出现过的；超范围会失败并说明范围。"
        override val parameters: JSONObject = JSONObject()
            .put("type", "object")
            .put(
                "properties",
                JSONObject().put(
                    "changes",
                    JSONObject()
                        .put("type", "object")
                        .put(
                            "properties",
                            JSONObject()
                                .put("name", JSONObject().put("type", "string").put("description", "名字"))
                                .put("address", JSONObject().put("type", "string").put("description", "怎么称呼对方"))
                                .put("tone", JSONObject().put("type", "string").put("description", "语气"))
                                .put("prompt", JSONObject().put("type", "string").put("description", "人设正文"))
                                .put("memory_enabled", JSONObject().put("type", "boolean").put("description", "是否记忆"))
                                .put("memory_depth", JSONObject().put("type", "integer")
                                    .put("minimum", 1).put("maximum", 200).put("description", "记住最近多少条"))
                                .put("temperature", JSONObject().put("type", "number")
                                    .put("minimum", 0).put("maximum", 2).put("description", "发挥程度 0~2"))
                                .put("max_tokens", JSONObject().put("type", "integer")
                                    .put("minimum", 50).put("maximum", 8000).put("description", "单条回复长度上限"))
                        )
                        .put("description", "要改的项，只写需要改的")
                )
            )
            .put("required", JSONArray().put("changes"))
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            ownerOnly(ctx)?.let { return ToolResult.fail(it) }
            val changes = args.optJSONObject("changes")
                ?: return ToolResult.fail("没有给出要改的内容")
            val (bot, bi) = personaOf(ctx.botId)
                ?: return ToolResult.fail("找不到当前机器人配置")

            val personas = Config.loadPersonas()
            val pi = personas.indexOfFirst { it.id == bot.personaId }
            if (pi < 0) return ToolResult.fail("这个机器人还没绑定人设，先在 App 里建一个")

            var p = personas[pi]
            val done = ArrayList<String>(4)
            val it = changes.keys()
            while (it.hasNext()) {
                val key = it.next()
                val raw = changes.opt(key)?.toString() ?: ""
                when (key) {
                    "name" -> {
                        val v = raw.trim()
                        if (v.isEmpty()) return ToolResult.fail("名字不能为空")
                        if (v.length > 32) return ToolResult.fail("名字最多 32 个字符")
                        p = p.copy(name = v); done.add("名字")
                    }
                    "address" -> {
                        val v = raw.trim()
                        if (v.length > 32) return ToolResult.fail("称呼最多 32 个字符")
                        p = p.copy(address = v.ifEmpty { "你" }); done.add("称呼")
                    }
                    "tone" -> {
                        if (raw.length > 500) return ToolResult.fail("语气描述最多 500 字")
                        p = p.copy(tone = raw.trim()); done.add("语气")
                    }
                    "prompt" -> {
                        if (raw.length > 8000) return ToolResult.fail("人设正文最多 8000 字")
                        p = p.copy(prompt = raw.trim()); done.add("人设正文")
                    }
                    "memory_enabled" -> {
                        val v = when (raw.trim().lowercase()) {
                            "true", "1", "on", "开", "开启", "是" -> true
                            "false", "0", "off", "关", "关闭", "否" -> false
                            else -> return ToolResult.fail("「是否记忆」只接受 true 或 false")
                        }
                        p = p.copy(memoryEnabled = v); done.add("记忆开关")
                    }
                    "memory_depth" -> {
                        val v = raw.trim().toIntOrNull()
                            ?: return ToolResult.fail("「记忆条数」需要一个整数")
                        if (v !in 1..200) return ToolResult.fail("「记忆条数」取值 1~200，$v 超出范围")
                        p = p.copy(memoryDepth = v); done.add("记忆条数")
                    }
                    "temperature" -> {
                        val v = raw.trim().toFloatOrNull()
                            ?: return ToolResult.fail("「温度」需要一个数字")
                        if (v < 0f || v > 2f) return ToolResult.fail("「温度」取值 0~2，$v 超出范围")
                        p = p.copy(temperature = v); done.add("温度")
                    }
                    "max_tokens" -> {
                        val v = raw.trim().toIntOrNull()
                            ?: return ToolResult.fail("「长度上限」需要一个整数")
                        if (v !in 50..8000) return ToolResult.fail("「长度上限」取值 50~8000，$v 超出范围")
                        p = p.copy(maxTokens = v); done.add("长度上限")
                    }
                    else -> return ToolResult.fail(
                        "没有「$key」这个人设项。可改的有：name、address、tone、prompt、" +
                            "memory_enabled、memory_depth、temperature、max_tokens"
                    )
                }
            }

            val list = personas.toMutableList()
            list[pi] = p
            Config.savePersonas(list)
            // 人设名字可能变了，机器人上冗余存的名字也同步，避免界面显示旧名。
            if (p.name != bot.name && done.contains("名字")) {
                val bots = Config.loadBots()
                bots[bi] = bot.copy(name = p.name)
                Config.saveBots(bots)
            }
            return ToolResult.ok("人设已更新：" + done.joinToString("、"))
        }
    }
}
