package com.ajx.botforge.qq

import android.content.Context
import com.ajx.botforge.ai.AiEngine
import com.ajx.botforge.ai.ApiPool
import com.ajx.botforge.ai.ImageUtil
import com.ajx.botforge.ai.Intent
import com.ajx.botforge.ai.Memory
import com.ajx.botforge.ai.NaturalTone
import com.ajx.botforge.ai.ProtocolLeak
import com.ajx.botforge.ai.WebSearch
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.GroupRegistry
import com.ajx.botforge.data.LoadResult
import com.ajx.botforge.data.Logger
import com.ajx.botforge.data.MemberRegistry
import com.ajx.botforge.ai.Learner
import com.ajx.botforge.ai.Mood
import com.ajx.botforge.ai.tool.AgentLoop
import com.ajx.botforge.ai.tool.AskGate
import com.ajx.botforge.ai.tool.AuditContext
import com.ajx.botforge.ai.tool.BuiltinTools
import com.ajx.botforge.plugin.PluginGuard
import com.ajx.botforge.plugin.PluginHooks
import com.ajx.botforge.ui.text.Txt
import java.util.Calendar
import kotlin.random.Random

/**
 * 单独问一句图里有什么，用来验证模型是不是真的看到了图。
 *
 * 只发一张图、不挂人格与历史，得到的回答只反映看图能力本身。
 */
/**
 * 按输入模态取专用模型。没配就回落到机器人绑定的主模型。
 */
private fun modelFor(
    bot: Config.Bot,
    models: List<Config.Model>,
    modality: Config.Modality,
    fallback: Config.Model
): Config.Model {
    val id = runCatching { Config.modalityModel(bot.id, modality) }.getOrDefault("")
    if (id.isEmpty()) return fallback
    return models.firstOrNull { it.id == id } ?: fallback
}

private fun describeImage(model: Config.Model, image: String): String? =
    ApiPool.chat(
        model = model,
        system = "简要回答，不要客套。",
        history = emptyList(),
        user = "这张图里有什么？用不超过 20 个字说具体内容。",
        temperature = 0f,
        maxTokens = 64,
        images = listOf(image)
    )?.trim()

/**
 * 回答属于「我看不到图」这类推托，说明模型没拿到图片内容。
 *
 * 只认明确的看不见表述；模棱两可的话不算，避免把能看图的模型误判。
 */
private fun looksLikeEdging(answer: String): Boolean {
    val a = answer.replace(" ", "")
    val denies = listOf(
        "没有看到图片", "没看到图片", "看不到图", "无法查看图", "无法看到图",
        "没有收到图片", "没有图片", "无法识别图", "不支持图片", "不能看图",
        "看不到这张图", "无法接收图片", "请提供图片", "请上传图片", "没有附上图片"
    )
    if (denies.any { a.contains(it, ignoreCase = true) }) return true
    return a.contains("看不到") && a.contains("图")
}

object MessageHandler {
    private val sessionLocks =
        java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.locks.ReentrantLock>()

    private val MENTION = Regex("<@[^>]*>|(^|\\s)@\\S{1,24}")

    private fun lockKeyOf(ev: BotClient.Event): String =
        if (ev.scene == "group") {
            if (ev.groupOpenId.isBlank()) "" else ev.scene + ":" + ev.groupOpenId + ":" + ev.userOpenId
        } else {
            AskGate.sessionKey(ev.scene, ev.userOpenId, ev.groupOpenId)
        }

    private val groupSlots = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.Semaphore>()

    private fun groupSlotOf(groupOpenId: String): java.util.concurrent.Semaphore =
        groupSlots.computeIfAbsent(groupOpenId) {
            java.util.concurrent.Semaphore(GROUP_CONCURRENCY, true)
        }

    private const val GROUP_CONCURRENCY = 3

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

    private fun memKeyOf(bot: Config.Bot, ev: BotClient.Event): String =
        if (ev.scene == "group") {
            "${bot.id}_g_${ev.groupOpenId}"
        } else {
            "${bot.id}_c_${ev.userOpenId}"
        }

    fun handle(ctx: Context, bot: Config.Bot, ev: BotClient.Event): HandleOutcome {
        val text = ev.content.trim()
        return if (ev.scene == "group") {
            handleGroup(ctx, bot, ev, text)
        } else {
            handleC2c(ctx, bot, ev, text)
        }
    }

    private fun handleC2c(
        ctx: Context,
        bot: Config.Bot,
        ev: BotClient.Event,
        text: String
    ): HandleOutcome {
        // 框架只执行动作并记下事实，措辞交给 AI。不再有「关键词 → 固定文案」的旁路。
        val facts = ArrayList<String>(2)
        OwnerClaim.apply(bot.id, ev.groupOpenId, ev.userOpenId, text)?.let { facts.add(it) }
        if (CommandDispatcher.handleCommand(ctx, bot, ev, text)) return HandleOutcome.SKIPPED
        if (text.isEmpty() && ev.images.isEmpty()) return HandleOutcome.SKIPPED

        if (ev.messageId.isNotEmpty()) {
            runCatching {
                ProactiveScheduler.noteUserSpoke(ctx, bot.id, ev.scene, ev.userOpenId)
            }
        }

        return withSessionLock(lockKeyOf(ev)) {
            handleLocked(ctx, bot, ev, text, collected = false, facts = facts)
        }
    }

    private fun handleGroup(
        ctx: Context,
        bot: Config.Bot,
        ev: BotClient.Event,
        text: String
    ): HandleOutcome {
        runCatching { GroupRegistry.noteGroupEvent(bot.id, ev.groupOpenId, ev.userOpenId) }
        runCatching { MemberRegistry.noteMember(bot.id, ev.groupOpenId, ev.userOpenId) }

        if (GroupRegistry.membershipOf(bot.id, ev.groupOpenId) == GroupRegistry.Membership.LEFT) {
            Logger.w("Msg", Txt.GROUP_LEFT_IGNORE + " " + ev.groupOpenId)
            return HandleOutcome.SKIPPED
        }

        val g = bot.groups.firstOrNull { it.groupOpenId == ev.groupOpenId }
        if (g == null) {
            Logger.i("Msg", "未配置的群 ${ev.groupOpenId}，忽略")
            return HandleOutcome.SKIPPED
        }

        val gateKey = bot.id + ":" + ev.groupOpenId

        if (!g.enabled) {
            Logger.i(
                "GroupGate",
                "不回 ${ev.groupOpenId} reason=group-disabled（插件已收到，AI 不说话）"
            )
            GroupGate.noteOutcome(gateKey, 1, GroupGate.Reason.GROUP_DISABLED)
            return HandleOutcome.SKIPPED
        }

        // 同上：只记录事实，不抢在 AI 前面替它说话。
        val facts = ArrayList<String>(2)
        OwnerClaim.apply(bot.id, ev.groupOpenId, ev.userOpenId, text)?.let { facts.add(it) }
        SelfIntro.apply(bot.id, ev.groupOpenId, ev.userOpenId, text)?.let { facts.add(it) }

        if (CommandDispatcher.handleCommand(ctx, bot, ev, text)) return HandleOutcome.SKIPPED
        if (text.isEmpty() && ev.images.isEmpty()) return HandleOutcome.SKIPPED

        if (ev.messageId.isNotEmpty()) {
            runCatching { ProactiveScheduler.noteUserSpoke(ctx, bot.id, ev.scene, ev.userOpenId) }
        }

        val personaMem = runCatching {
            (Config.loadPersonasResult() as? LoadResult.Success)?.data
                ?.firstOrNull { it.id == bot.personaId }
                ?.memoryEnabled ?: true
        }.getOrDefault(true)
        val collected = personaMem && (text.isNotEmpty() || ev.images.isNotEmpty())
        if (collected) {
            Memory.append(ctx, memKeyOf(bot, ev), "user", text, ContextBuilder.speakerName(bot, ev))
        }

        val atMe = ev.atMe
        if (g.requireAt && !atMe) {
            Logger.i("GroupGate", "不回 ${ev.groupOpenId} reason=require-at 只收进上下文")
            GroupGate.noteOutcome(gateKey, 1, GroupGate.Reason.REQUIRE_AT)
            return HandleOutcome.SKIPPED
        }

        val cal = Calendar.getInstance()
        val decision = GroupGate.decide(
            cfg = g,
            atMe = atMe,
            mentionsOther = !atMe && MENTION.containsMatchIn(text),
            hour = cal.get(Calendar.HOUR_OF_DAY),
            minute = cal.get(Calendar.MINUTE),
            roll = Random.nextInt(1000)
        )
        if (!decision.reply) {
            Logger.i(
                "GroupGate",
                "不回 ${ev.groupOpenId} reason=${decision.reason.code}" +
                    "（${decision.reason.note}，概率 ${g.replyChanceSane}%）"
            )
            GroupGate.noteOutcome(gateKey, 1, decision.reason)
            return HandleOutcome.SKIPPED
        }

        val spacingKey = gateKey
        if (!atMe && g.batchWindowMs > 0 && GroupGate.repliedRecently(spacingKey, g.batchWindowMs)) {
            Logger.i(
                "GroupGate",
                "不回 ${ev.groupOpenId} reason=spacing（刚回过一句，${g.batchWindowMs}ms 内不再接）"
            )
            GroupGate.noteOutcome(gateKey, 1, GroupGate.Reason.SPACING)
            return HandleOutcome.SKIPPED
        }

        Logger.i(
            "GroupGate",
            "回 ${ev.groupOpenId} reason=${decision.reason.code}（${decision.reason.note}）"
        )
        GroupGate.noteOutcome(gateKey, 1, decision.reason)

        val slot = groupSlotOf(ev.groupOpenId)
        slot.acquireUninterruptibly()
        val outcome = try {
            withSessionLock(lockKeyOf(ev)) {
                handleLocked(ctx, bot, ev, text, collected = collected, facts = facts)
            }
        } finally {
            slot.release()
        }
        if (outcome.replySent) GroupGate.markReplied(spacingKey)
        return outcome
    }

    private fun handleLocked(
        ctx: Context,
        bot: Config.Bot,
        ev: BotClient.Event,
        text: String,
        collected: Boolean,
        facts: List<String> = emptyList()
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

        // 按输入模态挑模型：图片走专用视觉模型，没配就用主模型。
        val imageModel = modelFor(bot, models, Config.Modality.IMAGE, model)

        val kind = Intent.classify(text)
        val hint = Intent.hint(kind)

        val memKey = memKeyOf(bot, ev)
        val depth = persona?.memoryDepth ?: 20
        var history = if (persona?.memoryEnabled != false) {
            Memory.recent(ctx, memKey, depth).map {
                AiEngine.Msg(it.role, ContextBuilder.historyLine(it))
            }
        } else {
            emptyList()
        }
        if (collected && history.isNotEmpty()) {
            history = history.dropLast(1)
        }

        var userContent = if (text.isBlank()) "（发了图片，没配文字）" else text
        var searchBlock = ""
        val hasImage = ev.images.isNotEmpty()
        if (!hasImage && Config.searchEnabled && ContextBuilder.shouldSearch(text)) {
            try {
                val q = text
                Logger.i("Search", "检索：$q")
                val page = WebSearch.search(q)
                val block = WebSearch.toPrompt(q, page)
                if (block.isNotBlank()) {
                    userContent = "$text\n\n$block"
                    searchBlock = block
                    Logger.i("Search", "注入 ${block.length} 字")
                } else {
                    Logger.w("Search", "没有可用结果，本轮不注入搜索内容")
                }
            } catch (e: Exception) {
                Logger.w("Search", "检索失败：${e.message}")
            }
        }

        var imagePayload: List<String> = emptyList()
        var visionUnsupported = false
        if (hasImage && Config.visionCap(model.id) == "no") {
            visionUnsupported = true
            Logger.w(
                "Img",
                "「${model.name}」此前接过图片但没真正看图，本轮不再送图，改按文字处理"
            )
        }
        if (hasImage && !visionUnsupported) {
            val loaded = ImageUtil.loadAll(ev.images, limit = 3)
            if (loaded.isEmpty()) {
                Logger.w("Img", "图片全部加载失败，按纯文字处理")
                if (text.isBlank()) {
                    ReplySender.reply(bot, ev, "图没加载出来，再发一次？")
                    return HandleOutcome.SKIPPED
                }
            } else {
                imagePayload = loaded.map { it.dataUrl }
                Logger.i("Img", "准备 ${loaded.size} 张图送入模型")
            }
        }

        val speaker = if (ev.scene == "group") ContextBuilder.speakerName(bot, ev) else ""
        val modelUser = ContextBuilder.withSpeaker(speaker, userContent)

        val agentAllowed = ContextBuilder.botAllowedTools(bot, ev)
        val tools = if (agentAllowed) {
            ContextBuilder.toolsFor(bot, ev, BuiltinTools.all())
        } else {
            emptyList()
        }
        val willUseTools = agentAllowed && tools.isNotEmpty()
        val moodNow = if (Config.moodEnabled) Mood.load(bot.id, memKey) else ""
        Logger.i(
            "Mood",
            if (moodNow.isEmpty()) Txt.MOOD_LOG_NONE_FMT else String.format(Txt.MOOD_LOG_INJECT_FMT, moodNow)
        )
        val sb = StringBuilder(
            ContextBuilder.systemPrompt(
                ctx, bot, persona, ev, tools, hint, moodNow,
                fact = facts.joinToString("\n")
            )
        )
        if (imagePayload.isNotEmpty()) {
            sb.append("\n\n").append(String.format(Txt.PROMPT_IMAGE_NOTE_FMT, imagePayload.size))
        }

        val roundStart = System.currentTimeMillis()

        val useAgent = willUseTools
        var answer: String? = null
        var usedTools: List<String> = emptyList()
        var failedTools: List<String> = emptyList()
        var skipNote: String? = if (agentAllowed && tools.isEmpty()) {
            Txt.PROMPT_TOOL_OFF_GROUP
        } else {
            null
        }
        if (!willUseTools) {
            skipNote = skipNote ?: ContextBuilder.toolBlockedReason(bot, ev)
            if (skipNote != null) Logger.i("Msg", "本轮未挂工具：$skipNote")
        }

        if (useAgent) {
            val r = AskGate.withSession(ev.scene, ev.userOpenId, ev.groupOpenId) {
                AgentLoop.run(
                    model = if (imagePayload.isNotEmpty()) imageModel else model,
                    system = sb.toString(),
                    history = history,
                    user = modelUser,
                    temperature = persona?.temperature ?: 0.8f,
                    maxTokens = persona?.maxTokens ?: model.maxTokens,
                    tools = tools,
                    images = imagePayload,
                    presearch = searchBlock,
                    onToolCall = { name, args ->
                        PluginGuard.audit(ev.scene, ev.userOpenId, ev.groupOpenId, "tool:$name", true, args.toString())
                    },
                    auditCtx = AuditContext(
                        botId = bot.id,
                        scene = ev.scene,
                        userOpenId = ev.userOpenId,
                        groupOpenId = ev.groupOpenId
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
                if (imagePayload.isNotEmpty()) imageModel else model,
                sb.toString(), history, modelUser,
                persona?.temperature ?: 0.8f,
                persona?.maxTokens ?: model.maxTokens,
                imagePayload
            )
        }

        if (imagePayload.isNotEmpty()) {
            if (answer == null) {
                // 接了图却给不出正文：这类网关会把图片悄悄丢掉。去掉图片重试，并记下来。
                Logger.w("Img", "「${imageModel.name}」带图请求没有返回正文，去掉图片重试")
                Config.setVisionCap(imageModel.id, "no")
                visionUnsupported = true
                imagePayload = emptyList()
                answer = ApiPool.chat(
                    model, sb.toString(), history, modelUser,
                    persona?.temperature ?: 0.8f,
                    persona?.maxTokens ?: model.maxTokens
                )
                if (answer == null) {
                    Logger.w("Msg", "去掉图片后仍然没有返回")
                } else {
                    // 已经拿到正文，就让模型这一句作为回答。
                    // 这里再追加一句固定文案，等于同一条消息回两次，而且措辞和上下文无关。
                    Logger.i("Img", "已按纯文字作答，不再附加固定提示")
                }
            } else {
                // 有正文不代表真看了图：让模型自己说一句图里有什么。
                val described = describeImage(imageModel, imagePayload[0])
                when {
                    described.isNullOrBlank() -> Logger.i(
                        "Img",
                        "「${model.name}」看图复核没有得到回答，暂不下结论"
                    )
                    looksLikeEdging(described) -> {
                        Logger.w("Img", "「${imageModel.name}」接图但复述不出图内容，记为看不了图")
                        Config.setVisionCap(imageModel.id, "no")
                        // 只更新能力判定，不替模型说话：本轮回答已经由模型给出。
                    }
                    else -> {
                        Logger.i("Img", "「${imageModel.name}」能说清图里内容，记为可看图：${described.take(30)}")
                        Config.setVisionCap(imageModel.id, "ok")
                    }
                }
            }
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
                model, retrySystem, history, modelUser,
                persona?.temperature ?: 0.8f,
                persona?.maxTokens ?: model.maxTokens,
                imagePayload
            )
            answer = retried
        }

        if (answer == null) {
            Logger.w("Msg", "模型重试仍失败，回一条提示")
            ReplySender.reply(bot, ev, "（我这边模型没响应，稍后再发一次？）")
            return HandleOutcome.SKIPPED
        }

        if (usedTools.isNotEmpty()) {
            Logger.i("Msg", "本轮调用工具：${usedTools.joinToString()}")
        }

        var moodThisTurn = ""
        val rawAnswer = answer
        if (Config.moodEnabled && rawAnswer != null) {
            val parsed = Mood.extract(rawAnswer)
            if (parsed.text != rawAnswer) {
                if (parsed.mood.isEmpty()) Logger.w("Mood", Txt.MOOD_LOG_CLEAR)
                answer = parsed.text
            }
            var inferred = parsed.mood
            var moodSource = Txt.MOOD_LOG_SAVE_FMT
            if (inferred.isEmpty()) {
                inferred = Mood.judgeByModel(model, text, parsed.text)
                moodSource = Txt.MOOD_LOG_MODEL_FMT
            }
            if (inferred.isEmpty()) {
                inferred = Mood.infer(text, parsed.text)
                moodSource = Txt.MOOD_LOG_INFER_FMT
            }
            if (inferred.isNotEmpty()) {
                Mood.save(bot.id, memKey, inferred)
                moodThisTurn = inferred
                Logger.i("Mood", String.format(moodSource, inferred))
            }
        }

        val beforeStrip = answer
        if (beforeStrip != null && ProtocolLeak.hit(beforeStrip)) {
            val stripped = ProtocolLeak.strip(beforeStrip)
            Logger.w("Msg", "正文含工具调用报文，已剥除：${beforeStrip.length} → ${stripped.length} 字")
            answer = stripped.ifEmpty { Txt.PROTOCOL_LEAK_FALLBACK }
        }

        if (Config.naturalTone) {
            val draft = answer
            if (draft != null) {
                val cleaned = NaturalTone.clean(draft)
                if (cleaned != draft) {
                    Logger.i("Tone", "去味改写：${draft.length} → ${cleaned.length} 字")
                    answer = cleaned
                }
            }
        }

        Logger.i("Msg", "[${ev.scene}] ${ev.content.take(40)} → ${answer.take(40)}")

        if (persona?.memoryEnabled != false) {
            if (!collected) {
                Memory.append(ctx, memKey, "user", text, speaker)
            }
            Memory.append(ctx, memKey, "assistant", answer)
            if (persona != null) {
                Learner.maybeRun(ctx, persona.id, model, memKey)
            }
        }

        val replyBody = if (skipNote == null) {
            answer
        } else {
            answer + "\n\n" + skipNote.orEmpty()
        }
        val sentCount = ReplySender.replyNatural(bot, ev, replyBody)
        ReplySender.sendVoiceIfEnabled(ctx, bot, ev, answer)
        ReplySender.sendAskCardIfAny(bot, ev, roundStart, sentCount)

        ReplySender.sendMediaIfAny(bot, ev, roundStart, sentCount + 1)

        val memeOn = Config.moodEnabled && Config.moodSendImage &&
            (ev.scene != "group" || bot.groups.firstOrNull { it.groupOpenId == ev.groupOpenId }?.memeEnabled == true)
        if (memeOn && moodThisTurn.isNotEmpty()) {
            if (!Mood.shouldSend(moodThisTurn)) {
                Logger.i("Mood", String.format(Txt.MOOD_LOG_SKIP_FMT, moodThisTurn))
            } else {
                val pic = Mood.pickImage(moodThisTurn)
                Mood.logPick(moodThisTurn, pic)
                if (pic != null) {
                    runCatching {
                        MediaOutbox.bindSession(
                            ev.scene, ev.userOpenId, ev.groupOpenId, bot.id, ev.messageId
                        )
                        MediaOutbox.submit(pic.readBytes(), pic.name, MediaOutbox.Kind.IMAGE)
                    }.onFailure { Logger.w("Mood", "表情排队失败：${it.message}") }
                        .also { MediaOutbox.unbindSession() }
                    ReplySender.sendMediaIfAny(bot, ev, roundStart, sentCount + 2)
                }
            }
        }

        return if (degraded) {
            HandleOutcome.degraded(failedTools)
        } else {
            HandleOutcome.sent(failedTools)
        }
    }
}
