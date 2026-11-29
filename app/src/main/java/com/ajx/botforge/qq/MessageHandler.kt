package com.ajx.botforge.qq

import android.content.Context
import com.ajx.botforge.ai.AiEngine
import com.ajx.botforge.ai.ApiPool
import com.ajx.botforge.ai.ImageUtil
import com.ajx.botforge.ai.Intent
import com.ajx.botforge.ai.Memory
import com.ajx.botforge.ai.WebSearch
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.GroupRegistry
import com.ajx.botforge.data.Logger
import com.ajx.botforge.ai.tool.AgentLoop
import com.ajx.botforge.ai.tool.BuiltinTools
import com.ajx.botforge.plugin.PluginGuard

/**
 * 消息处理：去重 → 群策略校验 → 上下文召回 → 意图识别 → 可选联网 → 调模型 → 回复
 *
 * 这里只留这条流水线本身：按什么顺序判断、什么时候放弃、什么时候真的回一条。
 * 每一步「怎么判断」都搬到了别的文件，因为它们的改动理由各不相同，
 * 混在一个 object 里，读的人必须把 800 行全部过一遍才知道某个分支属于哪一层。
 *
 * - CooldownGate 去重与冷却，「这条消息该不该处理」。
 * - GroupRegistry 群是被动发现的，登记必须早于策略判断，这条顺序本身就是规则。
 * - CommandDispatcher 指令是另一套入口，认领即结束，不再惊动模型。
 * - ContextBuilder 工具闸门、工具说明、搜索判定，都是「这次要交给模型什么」。
 * - ReplySender 分片、补卡片、发富媒体、占冷却窗口，都在「已经决定要回」之后，
 *   且「发不出去就不占冷却」这条约束必须和发送写在同一处。
 *
 * 拆开后 handle 就是一条能一眼读完的主线；每条「为什么这样做」的注释
 * 留在它解释的那段代码旁边，跟着代码一起改，而不是留在这里当历史。
 */
object MessageHandler {

    fun handle(ctx: Context, bot: Config.Bot, ev: BotClient.Event) {
        // 去重：同一 scene + messageId 只处理一次。状态与锁都在 CooldownGate 内。
        if (CooldownGate.isDuplicate(ev.scene, ev.messageId)) return

        // 群策略
        var cooldown = 5
        if (ev.scene == "group") {
            // 先登记这个群，再判策略。
            // 顺序很重要：官方没有「列出全部群」的接口，群是被动发现的。
            // 如果先判策略再登记，那些还没被用户配置过的群永远进不了
            // 「已发现群」列表 —— 用户就永远无从开启它们，形成死锁。
            // 所以这里先记一笔（纯观察，不产生任何回复），再按配置决定是否响应。
            runCatching {
                GroupRegistry.noteGroupEvent(bot.id, ev.groupOpenId, ev.userOpenId)
            }
            val g = bot.groups.firstOrNull { it.groupOpenId == ev.groupOpenId }
            if (g == null || !g.enabled) {
                Logger.i("Msg", "群未启用，忽略 ${ev.groupOpenId}")
                return
            }
            cooldown = g.cooldownSec
        }

        // 冷却（同一会话内）。这里只做检查、不占用冷却窗口：
        // 旧实现在此直接把 now 写入 lastReply，导致模型失败、图片加载失败、
        // 图片消息被过滤等"没有真正回复"的情况也消耗了冷却窗口，
        // 用户紧接着再发一句反而被静默丢弃。真正的占位在 markCooldown()。
        if (CooldownGate.inCooldown(bot.id, ev, cooldown)) return

        // 指令
        val text = ev.content.trim()
        if (text.startsWith("/")) {
            if (CommandDispatcher.handleCommand(ctx, bot, ev, text)) return
        }
        if (text.isEmpty() && ev.images.isEmpty()) return

        // 找模型与人设
        val personas = Config.loadPersonas()
        val models = Config.loadModels()
        val persona = personas.firstOrNull { it.id == bot.personaId }
            ?: personas.firstOrNull()
        val model = models.firstOrNull { it.id == bot.modelId }
            ?: models.firstOrNull()
        if (model == null) {
            Logger.w("Msg", "没有可用模型配置")
            ReplySender.reply(bot, ev, "（未配置模型，请在 BotForge 里添加）")
            return
        }

        // 意图
        val kind = Intent.classify(text)
        val hint = Intent.hint(kind)

        // 记忆
        val memKey = if (ev.scene == "group") {
            "${bot.id}_g_${ev.groupOpenId}"
        } else {
            "${bot.id}_c_${ev.userOpenId}"
        }
        val depth = persona?.memoryDepth ?: 20
        val history = if (persona?.memoryEnabled != false) {
            Memory.recent(ctx, memKey, depth).map { AiEngine.Msg(it.role, it.content) }
        } else {
            emptyList()
        }

        // system
        val sb = StringBuilder()
        if (persona != null) {
            sb.append(persona.prompt)
            if (persona.tone.isNotBlank()) sb.append("\n\n【语气要求】").append(persona.tone)
        } else {
            sb.append("你是一个 QQ 群聊里的普通成员，说话自然口语化，别太长。")
        }
        if (hint.isNotBlank()) sb.append("\n\n【本轮语境】").append(hint)
        sb.append("\n\n【输出要求】直接输出要发到聊天里的话，不要加引号、不要写角色名、不要旁白描写，控制在 120 字内。")
        // 工具使用说明。只在本次真的带工具时注入，避免平时聊天空耗 token。
        // 这段按 Operit 的写法来：先讲清「你有能力做什么」，再给调用纪律，
        // 模型才知道什么时候该调、调完怎么回话。
        // 条件与后面 useAgent 一致：只有真的会带上工具时才讲工具。
        val willUseTools = Config.agentEnabled && ContextBuilder.botAllowedTools(bot, ev)
        if (willUseTools) {
            sb.append(ContextBuilder.TOOL_GUIDE)
        }

        // 联网
        var userContent = if (text.isBlank()) "（发了图片，没配文字）" else text
        val hasImage = ev.images.isNotEmpty()
        if (!hasImage && Config.searchEnabled && ContextBuilder.shouldSearch(text)) {
            try {
                val q = text
                Logger.i("Search", "检索: $q")
                val items = WebSearch.search(q, 4)
                val block = WebSearch.toPrompt(q, items)
                if (block.isNotBlank()) {
                    userContent = "$text\n\n$block"
                    Logger.i("Search", "命中 ${items.size} 条")
                }
            } catch (e: Exception) {
                Logger.w("Search", "检索失败: ${e.message}")
            }
        }

        // 图片：下载 + 压缩 + 转 data URL
        var imagePayload: List<String> = emptyList()
        if (hasImage) {
            val loaded = ImageUtil.loadAll(ev.images, limit = 3)
            if (loaded.isEmpty()) {
                Logger.w("Img", "图片全部加载失败，按纯文字处理")
                if (text.isBlank()) {
                    ReplySender.reply(bot, ev, "图没加载出来，再发一次？")
                    return
                }
            } else {
                imagePayload = loaded.map { it.dataUrl }
                sb.append("\n\n【看图要求】用户发了 ${loaded.size} 张图片，请结合图片内容回答，说到图里的具体东西，别只说“我看到一张图片”。")
                Logger.i("Img", "准备 ${loaded.size} 张图送入模型")
            }
        }

        // 本轮开始时间。ASK 档工具被拦时会登记确认码，回复完要用它反查
        // 「这一轮有没有产生新码」，所以必须在 AgentLoop 之前取。
        val roundStart = System.currentTimeMillis()

        // 调用：有工具权限且无图时走 AgentLoop，否则走原路径
        // （有图时模型更容易乱调工具，且多模态+工具混用部分反代支持不稳，故保守处理）
        val useAgent = Config.agentEnabled && imagePayload.isEmpty() && ContextBuilder.botAllowedTools(bot, ev)
        var answer: String? = null
        var usedTools: List<String> = emptyList()

        if (useAgent) {
            val tools = BuiltinTools.all()
            val r = AgentLoop.run(
                model = model,
                system = sb.toString(),
                history = history,
                user = userContent,
                temperature = persona?.temperature ?: 0.8f,
                maxTokens = persona?.maxTokens ?: model.maxTokens,
                tools = tools,
                onToolCall = { name, args ->
                    PluginGuard.audit(ev.scene, ev.userOpenId, ev.groupOpenId, "tool:$name", true, args.toString())
                },
                auditCtx = AgentLoop.AuditContext(
                    botId = bot.id,
                    scene = ev.scene,
                    userOpenId = ev.userOpenId
                )
            )
            answer = r?.text
            usedTools = r?.usedTools ?: emptyList()
        } else {
            answer = ApiPool.chat(
                model, sb.toString(), history, userContent,
                persona?.temperature ?: 0.8f,
                persona?.maxTokens ?: model.maxTokens,
                imagePayload
            )
        }

        if (answer == null) {
            Logger.w("Msg", "模型无返回，1 秒后重试一次")
            Thread.sleep(1000)
            answer = ApiPool.chat(
                model, sb.toString(), history, userContent,
                persona?.temperature ?: 0.8f,
                persona?.maxTokens ?: model.maxTokens,
                imagePayload
            )
        }

        if (answer == null) {
            Logger.w("Msg", "模型重试仍失败，回一条提示")
            ReplySender.reply(bot, ev, "（我这边模型没响应，稍后再发一次？）")
            return
        }

        if (usedTools.isNotEmpty()) {
            Logger.i("Msg", "本轮调用工具: ${usedTools.joinToString()}")
        }

        Logger.i("Msg", "[${ev.scene}] ${ev.content.take(40)} → ${answer.take(40)}")

        if (persona?.memoryEnabled != false) {
            Memory.append(ctx, memKey, "user", text)
            Memory.append(ctx, memKey, "assistant", answer)
        }

        val sentCount = ReplySender.reply(bot, ev, answer)
        ReplySender.sendAskCardIfAny(bot, ev, roundStart, sentCount)
        // 媒体排在确认卡片之后。seq 参数只是把顺序关系写在调用点上：
        // QqApi 的富媒体发送目前固定 msg_seq=1（既有实现，本次不改），
        // 因此同一 msg_id 下「文字 + 图片」是否会因 seq 重复被平台丢弃，**待真机验证**。
        ReplySender.sendMediaIfAny(bot, ev, roundStart, sentCount + 1)
    }
}
