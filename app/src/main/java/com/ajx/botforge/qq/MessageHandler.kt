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
import com.ajx.botforge.data.LoadResult
import com.ajx.botforge.data.Logger
import com.ajx.botforge.data.MemberRegistry
import com.ajx.botforge.ai.tool.AgentLoop
import com.ajx.botforge.ai.tool.AskGate
import com.ajx.botforge.ai.tool.AuditContext
import com.ajx.botforge.ai.tool.BuiltinTools
import com.ajx.botforge.plugin.PluginGuard
import com.ajx.botforge.ui.text.Txt

object MessageHandler {

    private val sessionLocks =
        java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.locks.ReentrantLock>()

    private fun <T> withSessionLock(key: String, block: () -> T): T {
        val lock = sessionLocks.computeIfAbsent(key) { java.util.concurrent.locks.ReentrantLock() }
        lock.lock()
        try {
            return block()
        } finally {
            lock.unlock()
            if (!lock.hasQueuedThreads()) sessionLocks.remove(key, lock)
        }
    }

    data class HandleOutcome(
        val replySent: Boolean,
        val degradedFallback: Boolean,
        val failedTools: List<String> = emptyList()
    ) {
        companion object {
            val SKIPPED = HandleOutcome(false, false)

            fun sent(failed: List<String>) = HandleOutcome(true, false, failed)

            fun degraded(failed: List<String>) = HandleOutcome(true, true, failed)
        }
    }

    fun handle(ctx: Context, bot: Config.Bot, ev: BotClient.Event): HandleOutcome {

        if (CooldownGate.isDuplicate(ev.scene, ev.messageId)) return HandleOutcome.SKIPPED

        if (ev.scene == "group") {

            runCatching {
                GroupRegistry.noteGroupEvent(bot.id, ev.groupOpenId, ev.userOpenId)
            }

            runCatching {
                MemberRegistry.noteMember(
                    bot.id,
                    ev.groupOpenId,
                    ev.userOpenId
                )
            }
            if (GroupRegistry.membershipOf(bot.id, ev.groupOpenId) ==
                GroupRegistry.Membership.LEFT
            ) {
                Logger.w("Msg", Txt.GROUP_LEFT_IGNORE + " " + ev.groupOpenId)
                return HandleOutcome.SKIPPED
            }
            val g = bot.groups.firstOrNull { it.groupOpenId == ev.groupOpenId }
            if (g == null || !g.enabled) {
                Logger.i("Msg", "群未启用，忽略 ${ev.groupOpenId}")
                return HandleOutcome.SKIPPED
            }
        }

        val text = ev.content.trim()
        if (CommandDispatcher.handleCommand(ctx, bot, ev, text)) return HandleOutcome.SKIPPED
        if (text.isEmpty() && ev.images.isEmpty()) return HandleOutcome.SKIPPED

        return withSessionLock(AskGate.sessionKey(ev.scene, ev.userOpenId, ev.groupOpenId)) {
            handleLocked(ctx, bot, ev, text)
        }
    }

    private fun handleLocked(
        ctx: Context,
        bot: Config.Bot,
        ev: BotClient.Event,
        text: String
    ): HandleOutcome {
        val personasResult = Config.loadPersonasResult()
        val modelsResult = Config.loadModelsResult()
        if (personasResult is LoadResult.Failure || modelsResult is LoadResult.Failure) {
            val err = when {
                personasResult is LoadResult.Failure -> personasResult.error
                modelsResult is LoadResult.Failure -> modelsResult.error
                else -> Txt.CONFIG_ERROR_TITLE
            }
            Logger.w("Msg", "配置读取失败，跳过本次回复：$err")
            ReplySender.reply(bot, ev, Txt.CONFIG_ERROR_REPLY_FMT.format(err))
            return HandleOutcome.SKIPPED
        }
        val personas = (personasResult as LoadResult.Success).data
        val models = (modelsResult as LoadResult.Success).data
        val persona = personas.firstOrNull { it.id == bot.personaId }
            ?: personas.firstOrNull()
        val model = models.firstOrNull { it.id == bot.modelId }
            ?: models.firstOrNull()
        if (model == null) {
            Logger.w("Msg", "没有可用模型配置")
            ReplySender.reply(bot, ev, "（未配置模型，请在 BotForge 里添加）")
            return HandleOutcome.SKIPPED
        }

        val kind = Intent.classify(text)
        val hint = Intent.hint(kind)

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

        val sb = StringBuilder()
        if (persona != null) {
            sb.append(persona.prompt)
            if (persona.tone.isNotBlank()) sb.append("\n\n【语气要求】").append(persona.tone)
        } else {
            sb.append("你是一个 QQ 群聊里的普通成员，说话自然口语化，别太长。")
        }
        if (hint.isNotBlank()) sb.append("\n\n【本轮语境】").append(hint)
        sb.append("\n\n【输出要求】直接输出要发到聊天里的话，不要加引号、不要写角色名、不要旁白描写，控制在 120 字内。")

        val willUseTools = Config.agentEnabled && ContextBuilder.botAllowedTools(bot, ev)
        if (willUseTools) {
            sb.append(ContextBuilder.TOOL_GUIDE)
        }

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

        var imagePayload: List<String> = emptyList()
        if (hasImage) {
            val loaded = ImageUtil.loadAll(ev.images, limit = 3)
            if (loaded.isEmpty()) {
                Logger.w("Img", "图片全部加载失败，按纯文字处理")
                if (text.isBlank()) {
                    ReplySender.reply(bot, ev, "图没加载出来，再发一次？")
                    return HandleOutcome.SKIPPED
                }
            } else {
                imagePayload = loaded.map { it.dataUrl }
                sb.append("\n\n【看图要求】用户发了 ${loaded.size} 张图片，请结合图片内容回答，说到图里的具体东西，别只说“我看到一张图片”。")
                Logger.i("Img", "准备 ${loaded.size} 张图送入模型")
            }
        }

        val roundStart = System.currentTimeMillis()

        val useAgent = Config.agentEnabled && imagePayload.isEmpty() && ContextBuilder.botAllowedTools(bot, ev)
        var answer: String? = null
        var usedTools: List<String> = emptyList()
        var failedTools: List<String> = emptyList()
        var skipNote: String? = null

        if (useAgent) {
            val tools = BuiltinTools.all()

            val r = AskGate.withSession(ev.scene, ev.userOpenId, ev.groupOpenId) {
                AgentLoop.run(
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
                    auditCtx = AuditContext(
                        botId = bot.id,
                        scene = ev.scene,
                        userOpenId = ev.userOpenId
                    ),
                    onAskPending = { p -> ReplySender.sendAskCardNow(bot, ev, p) }
                )
            }
            answer = r?.text
            usedTools = r?.usedTools ?: emptyList()
            failedTools = r?.toolCalls
                ?.filter { !it.success }
                ?.map { it.toolName }
                ?.distinct()
                ?: emptyList()
            val toolSkip = r?.toolSkip
            if (toolSkip != null) {
                skipNote = when (toolSkip) {
                    AgentLoop.ToolSkip.PROTOCOL_UNSUPPORTED -> Txt.MSG_TOOL_SKIP_ANTHROPIC
                    AgentLoop.ToolSkip.NO_TOOLS_CONFIGURED -> Txt.MSG_TOOL_SKIP_NO_TOOLS
                }
                Logger.w("Msg", "本轮未启用工具：$toolSkip")
            }
            if (failedTools.isNotEmpty()) {
                Logger.w("Msg", "本轮存在工具调用失败：${failedTools.joinToString()}")
            }
        } else {
            answer = ApiPool.chat(
                model, sb.toString(), history, userContent,
                persona?.temperature ?: 0.8f,
                persona?.maxTokens ?: model.maxTokens,
                imagePayload
            )
        }

        var degraded = false

        if (answer == null) {
            degraded = useAgent
            if (degraded) {
                val anomaly = AgentLoop.anomalyReason()
                if (anomaly != null) {
                    Logger.w("Msg", String.format(Txt.MSG_ANOMALY_LOG_FMT, anomaly))
                }
                Logger.w("Msg", String.format(Txt.AGENT_DEGRADED_LOG_FMT, "AgentLoop 未返回有效结果"))
            } else {
                Logger.w("Msg", "模型无返回，1 秒后重试一次")
            }
            Thread.sleep(1000)
            val retrySystem = if (degraded) {
                sb.toString() + "\n\n" + Txt.AGENT_DEGRADED_NOTE
            } else {
                sb.toString()
            }
            val retried = ApiPool.chat(
                model, retrySystem, history, userContent,
                persona?.temperature ?: 0.8f,
                persona?.maxTokens ?: model.maxTokens,
                imagePayload
            )
            answer = if (degraded && retried != null) {
                retried + Txt.AGENT_DEGRADED_SUFFIX
            } else {
                retried
            }
        }

        if (answer == null) {
            Logger.w("Msg", "模型重试仍失败，回一条提示")
            ReplySender.reply(bot, ev, "（我这边模型没响应，稍后再发一次？）")
            return HandleOutcome.SKIPPED
        }

        if (usedTools.isNotEmpty()) {
            Logger.i("Msg", "本轮调用工具: ${usedTools.joinToString()}")
        }

        Logger.i("Msg", "[${ev.scene}] ${ev.content.take(40)} → ${answer.take(40)}")

        if (persona?.memoryEnabled != false) {
            Memory.append(ctx, memKey, "user", text)
            Memory.append(ctx, memKey, "assistant", answer)
        }

        val replyBody = if (skipNote == null) {
            answer
        } else {
            answer + "\n\n" + skipNote.orEmpty()
        }
        val sentCount = ReplySender.reply(bot, ev, replyBody)
        ReplySender.sendAskCardIfAny(bot, ev, roundStart, sentCount)

        ReplySender.sendMediaIfAny(bot, ev, roundStart, sentCount + 1)

        return if (degraded) {
            HandleOutcome.degraded(failedTools)
        } else {
            HandleOutcome.sent(failedTools)
        }
    }
}