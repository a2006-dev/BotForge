package com.ajx.botforge.ai.tool

import com.ajx.botforge.ai.EndpointCompleter
import com.ajx.botforge.data.AiFail
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.data.Usage
import com.ajx.botforge.ui.text.Txt
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

object AgentLoop {
    enum class ToolSkip {
        PROTOCOL_UNSUPPORTED,
        NO_TOOLS_CONFIGURED
    }

    private val anomalySlot = ThreadLocal<String?>()

    fun anomalyReason(): String? = anomalySlot.get()

    data class ToolCallResult(
        val toolName: String,
        val success: Boolean,
        val error: String? = null,
        val exitCode: Int? = null,
        val durationMs: Long = 0L
    )

    data class RunResult(
        val text: String,
        val usedTools: List<String>,
        val toolSkip: ToolSkip? = null,
        val toolCalls: List<ToolCallResult> = emptyList()
    )

    private val CLAIM_PATTERNS = listOf(
        Regex("""我已经?(?:执行|运行|调用|跑|操作)(?:了|过)"""),
        Regex("""已(?:经)?(?:成功)?(?:执行|运行|完成|调用)(?:完毕|了|成功)"""),
        Regex("""(?:执行|运行|命令|操作)(?:的)?(?:结果|输出)(?:如下|是|为)"""),
        Regex("""(?:输出|返回)(?:内容|结果)?(?:如下|是|为)[:：]"""),
        Regex("""我(?:帮你|已经帮你|已经)(?:打开|关闭|安装|卸载|发送|设置|删除|创建)了"""),
    )

    private val OUTPUT_TRACES = listOf(
        Regex("""uid=\d+"""),
        Regex("""package:[\w.]+"""),
        Regex("""^total \d+""", RegexOption.MULTILINE),
        Regex("""drwx[rwx-]{7}"""),
    )

    private val FACT_PATTERNS = listOf(
        Regex("""(?:目录|文件夹)(?:里|中|下)?(?:有|是|只有|存放|包含)"""),
        Regex("""(?:看到|查到|发现有|检测到|读到了|列出了)"""),
        Regex("""(?:文件|进程|端口|版本|电量|内存|存储)(?:名|号|大小|占用)?(?:是|为|有)\s*[:：]?\s*[^\s，。]{1,40}"""),
        Regex("""(?:共|总共有|一共)\s*\d+\s*(?:个|条|项|张)"""),
        Regex("""(?:pid|PID|uid|UID)\s*[:：=]?\s*\d+"""),
        Regex("""\d+(?:\.\d+)?\s*(?:MB|GB|KB|MB/s|%)"""),
        Regex("""(?:可以|能|支持)(?:查看|看|读取|列出|打开|访问|扫描|执行)"""),
        Regex("""(?:一个都没有|一个也没|一个都没|全都没有|都没有)"""),
        Regex("""(?:没有|没找到|找不到|未发现|未找到)[^，。\n]{0,20}(?:文件|目录|文件夹|进程|应用)"""),
    )

    internal fun claimsExecution(text: String): Boolean {
        if (text.isBlank()) return false
        val hitClaim = CLAIM_PATTERNS.any { it.containsMatchIn(text) }
        if (!hitClaim) return false
        val hypothetical = Regex("""如果|假设|假如|若是|将会|会输出|应该会""").containsMatchIn(text)
        val hasTrace = OUTPUT_TRACES.any { it.containsMatchIn(text) }
        return hasTrace || !hypothetical
    }

    internal fun claimsFacts(text: String): Boolean {
        if (text.isBlank()) return false
        if (!FACT_PATTERNS.any { it.containsMatchIn(text) }) return false
        val hypothetical = Regex("""如果|假设|假如|若是|将会|会输出|应该会|可能|大概|不确定|我猜|没法确认|还没|尚未|没有查|没查""").containsMatchIn(text)
        return !hypothetical
    }

    private const val HONEST_FALLBACK =
        "（这一轮我并没有实际执行任何工具，所以没有真实结果。需要我动手的话，请再说一次。）"

    private fun noActionSystem(tools: String): String = """

---
（上一条没真的动手）
你说了自己做了事，但这一轮没有任何工具调用，所以没有真实结果。
要么就在这一轮直接调工具真去做，可用的有：$tools。
要么就照实说还没动手。
按你平时的口气说，别写成汇报或清单，也别提「系统记录」「约束」这类词。
"""

    private const val MAX_SAME_BAD_ARGS = 3

    private const val REVIEW_LIMIT = 3

    internal const val PRE_REVIEW_SYSTEM = """

---
（这一轮用户要的是真实情况）
先调工具拿到真实结果，再照结果回话。还没查就别断言文件、目录、进程、系统状态这类事。
没查就说没查，问一句要不要去查。
（这是说给你听的，不要复述给用户，也别因此换成汇报腔。）
"""

    private const val POST_REVIEW_SYSTEM = """

---
（刚才那段回话有问题：%s。这一轮你一次工具都没调）
别再用嘴说「我去看看」。要查就直接调工具去查，这一轮就要动手，可用的有：%s。
实在查不了，就照实说没查到。不管哪种，都按你平时的口气说，别切成客服腔。
"""

    private fun failureReason(call: ToolCallResult): String =
        call.error?.takeIf { it.isNotBlank() } ?: Txt.AUDIT_FAIL_NO_REASON

    private fun failureItem(call: ToolCallResult): String {
        val code = call.exitCode
        return if (code == null) {
            String.format(Txt.AGENT_FAIL_ITEM_FMT, call.toolName, failureReason(call))
        } else {
            String.format(Txt.AGENT_FAIL_ITEM_EXIT_FMT, call.toolName, code, failureReason(call))
        }
    }

    private fun failureBody(failed: List<ToolCallResult>): String {
        val sb = StringBuilder()
        failed.forEach { sb.append(failureItem(it)).append("\n") }
        sb.append(Txt.AGENT_FAIL_RULES)
        return sb.toString()
    }

    private fun failureNotice(failed: List<ToolCallResult>): String =
        "\n\n---\n" + failureBody(failed)

    private fun mentionsFailure(text: String): Boolean =
        Regex("""失败|没成功|没跑通|不太行|没查到|报错|没弄成|没连上|没成""").containsMatchIn(text)

    private const val FAILURE_RETELL = """

---
（这段回话里没交代：%s 没跑通）
用你平常说话的口气，把「哪个没弄成、大概为什么」顺口带一句进去。
别列清单，别写「执行结果如下」这种报告腔，也别把失败说成成了。
整段回话改好再输出，只输出改好的那条消息本身。
"""

    private fun retellFailure(
        model: Config.Model,
        msgs: JSONArray,
        text: String,
        failed: List<ToolCallResult>,
        temperature: Float,
        maxTokens: Int
    ): String {
        if (failed.isEmpty() || mentionsFailure(text)) return text
        val names = failed.map { it.toolName }.distinct()
        if (names.any { text.contains(it) }) return text
        val again = JSONArray()
        for (i in 0 until msgs.length()) {
            again.put(msgs.opt(i))
        }
        again.put(JSONObject().put("role", "assistant").put("content", text))
        again.put(
            JSONObject().put("role", "system")
                .put("content", String.format(FAILURE_RETELL, names.joinToString("、")))
        )
        val fixed = callOnce(model, again, null, temperature, maxTokens)
            ?.optString("content")?.trim().orEmpty()
        val clean = com.ajx.botforge.ai.ProtocolLeak.strip(fixed)
        return if (clean.isEmpty()) text else clean
    }

    /** OpenAI 多模态内容：文字 + 每张图片一个 image_url 块。 */
    private fun imageContent(user: String, images: List<String>): JSONArray {
        val arr = JSONArray()
        arr.put(
            JSONObject()
                .put("type", "text")
                .put("text", user.ifBlank { "看看这几张图，说说你的想法。" })
        )
        images.forEach { url ->
            arr.put(
                JSONObject()
                    .put("type", "image_url")
                    .put("image_url", JSONObject().put("url", url))
            )
        }
        return arr
    }

    private fun normalizeBase(base: String): String = EndpointCompleter.chatCompletions(base)

    private fun applyThinking(body: JSONObject, model: Config.Model) {
        val t = model.thinking.trim().lowercase()
        if (t != "enabled" && t != "disabled") return
        body.put("thinking", JSONObject().put("type", t))
    }

    fun run(
        model: Config.Model,
        system: String,
        history: List<com.ajx.botforge.ai.AiEngine.Msg>,
        user: String,
        temperature: Float,
        maxTokens: Int,
        tools: List<Tool>,
        images: List<String> = emptyList(),
        presearch: String? = null,
        onToolCall: ((String, JSONObject) -> Unit)? = null,
        auditCtx: AuditContext = AuditContext(),
        onAskPending: ((AskGate.Pending) -> Unit)? = null
    ): RunResult? = runInner(
        model, system, history, user, temperature, maxTokens, tools,
        images, presearch, onToolCall, auditCtx, onAskPending
    )

    private fun runInner(
        model: Config.Model,
        system: String,
        history: List<com.ajx.botforge.ai.AiEngine.Msg>,
        user: String,
        temperature: Float,
        maxTokens: Int,
        tools: List<Tool>,
        images: List<String>,
        presearch: String?,
        onToolCall: ((String, JSONObject) -> Unit)?,
        auditCtx: AuditContext,
        onAskPending: ((AskGate.Pending) -> Unit)?
    ): RunResult? {
        anomalySlot.set(null)
        if (model.type == "anthropic" || tools.isEmpty()) {
            val skip = if (model.type == "anthropic") {
                ToolSkip.PROTOCOL_UNSUPPORTED
            } else {
                ToolSkip.NO_TOOLS_CONFIGURED
            }
            val t = com.ajx.botforge.ai.ApiPool.chat(
                model, system, history, user, temperature, maxTokens
            )
            return t?.let { RunResult(it, emptyList(), skip) }
        }

        val preHint = AnswerReview.preCheck(model, system, user, force = false)
        if (preHint != null) Logger.i("Agent", "预审：本轮需要真实执行")

        val evidence = mutableListOf<AnswerReview.Evidence>()
        // 进消息前预抓的搜索结果也是真实数据，必须算证据，否则复审会当成编造。
        if (!presearch.isNullOrBlank()) {
            evidence.add(
                AnswerReview.Evidence(
                    toolName = "web_search",
                    success = true,
                    detail = presearch.take(AnswerReview.DETAIL_LIMIT)
                )
            )
        }
        var reviewCount = 0

        val toolMap = tools.associateBy { it.name }
        val toolSchemas = JSONArray()
        tools.forEach { toolSchemas.put(it.toOpenAiSchema()) }

        val msgs = JSONArray()
        val systemFull = if (preHint == null) system else {
            if (system.isBlank()) preHint else system + "\n\n" + preHint
        }
        if (systemFull.isNotBlank()) {
            msgs.put(JSONObject().put("role", "system").put("content", systemFull))
        }
        history.forEach {
            msgs.put(JSONObject().put("role", it.role).put("content", it.content))
        }
        msgs.put(
            JSONObject().put("role", "user").put(
                "content",
                if (images.isEmpty()) user else imageContent(user, images)
            )
        )

        val used = mutableListOf<String>()
        val toolCalls = mutableListOf<ToolCallResult>()
        val badArgSeen = HashMap<String, Int>()
        val maxRounds = Config.toolMaxRounds
        var guardUsed = false
        var failedNotified = 0

        repeat(maxRounds) { round ->
            val msg = callOnce(model, msgs, toolSchemas, temperature, maxTokens) ?: return null
            val calls = msg.optJSONArray("tool_calls")
            if (calls == null || calls.length() == 0) {
                val text = msg.optString("content").trim()
                val failedCalls = toolCalls.filter { !it.success }
                if (failedCalls.size > failedNotified) {
                    failedNotified = failedCalls.size
                    Logger.w("Agent", "本轮存在工具调用失败，追加逐项说明约束")
                    msgs.put(JSONObject().put("role", "assistant").put("content", text))
                    msgs.put(
                        JSONObject().put("role", "system")
                            .put("content", failureNotice(failedCalls))
                    )
                    return@repeat
                }
                // 声称执行了操作：必须有真实工具调用。
                // 断言环境事实：搜索也算真实数据，所以看有没有任何证据。
                val fakeExec = toolCalls.isEmpty() && claimsExecution(text)
                val fakeFact = evidence.isEmpty() && claimsFacts(text)
                if (fakeExec || fakeFact) {
                    if (fakeExec) {
                        Logger.w("Agent", "第 ${round + 1} 轮检测到编造：未调用工具却声称已执行")
                    } else {
                        Logger.w("Agent", "第 ${round + 1} 轮检测到编造：未调用工具却断言环境事实")
                    }
                    if (!guardUsed) {
                        guardUsed = true
                        msgs.put(JSONObject().put("role", "assistant").put("content", text))
                        msgs.put(JSONObject().put("role", "system").put("content", noActionSystem(toolMap.keys.joinToString("、"))))
                        return@repeat
                    }
                    Logger.w("Agent", "重问后仍然编造，替换为如实说明")
                    return RunResult(text = HONEST_FALLBACK, usedTools = used, toolCalls = toolCalls)
                }
                if (toolCalls.isEmpty() && reviewCount < REVIEW_LIMIT) {
                    reviewCount++
                    val verdict = AnswerReview.postCheck(model, user, text, evidence)
                    if (verdict != null && !verdict.ok) {
                        Logger.w("Agent", "复审否决：" + verdict.reason)
                        if (!guardUsed) {
                            guardUsed = true
                            msgs.put(JSONObject().put("role", "assistant").put("content", text))
                            msgs.put(
                                JSONObject().put("role", "system")
                                    .put(
                                        "content",
                                        String.format(
                                            POST_REVIEW_SYSTEM,
                                            verdict.reason,
                                            toolMap.keys.joinToString("、")
                                        )
                                    )
                            )
                            return@repeat
                        }
                        Logger.w("Agent", "重问后复审仍然不通过，替换为如实说明")
                        return RunResult(text = HONEST_FALLBACK, usedTools = used, toolCalls = toolCalls)
                    }
                }
                Logger.i("Agent", "第 ${round + 1} 轮收敛，工具调用 ${used.size} 次，失败 ${failedCalls.size} 次")
                val stripped = com.ajx.botforge.ai.ProtocolLeak.strip(text)
                if (stripped.isEmpty() && text.isNotEmpty()) {
                    Logger.w("Agent", "收敛轮正文只有工具调用报文，按无结果处理")
                    return null
                }
                val body = stripped.ifEmpty { "（模型没有返回内容）" }
                val finalText = if (failedCalls.isEmpty()) {
                    body
                } else {
                    retellFailure(model, msgs, body, failedCalls, temperature, maxTokens)
                }
                return RunResult(text = finalText, usedTools = used, toolCalls = toolCalls)
            }

            // 先留一份原样的作为校验依据，再追加修补后的副本给上游
            msgs.put(sanitizeCalls(msg))
            for (i in 0 until calls.length()) {
                val c = calls.optJSONObject(i)
                val id = c?.optString("id").orEmpty().ifEmpty { "call_" + i }
                val fn = c?.optJSONObject("function")
                val name = fn?.optString("name").orEmpty().trim()
                val rawArgs = fn?.optString("arguments").orEmpty()
                val argProblem = when {
                    fn == null -> Txt.AGENT_TOOLCALL_NO_FUNCTION
                    name.isEmpty() -> Txt.AGENT_TOOLCALL_NO_NAME
                    ArgsValidator.parseArgs(rawArgs) == null ->
                        Txt.AGENT_TOOLCALL_BAD_ARGS + "（" + ArgsValidator.badJsonDetail(rawArgs) + "）"
                    else -> null
                }
                val tool = toolMap[name]
                val declaredGate = tool?.let { ArgsValidator.inspect(it.parameters, rawArgs) }
                val badArg = argProblem != null ||
                    (declaredGate != null && declaredGate !is ArgsValidator.Gate.Pass)
                val startedAt = System.currentTimeMillis()
                val result: ToolResult = if (argProblem != null) {
                    Logger.w("Agent", "工具调用项结构异常：" + argProblem + "（" + name + "）")
                    ToolResult.fail(argProblem)
                } else if (tool == null) {
                    val rejected = ToolExecutor.reject(
                        auditCtx, name, ArgsValidator.parseArgs(rawArgs) ?: JSONObject()
                    )
                    rejected ?: ToolResult.fail(
                        "没有名为 $name 的工具，可用工具：${toolMap.keys.joinToString("、")}"
                    )
                } else {
                    val gate = declaredGate ?: ArgsValidator.Gate.BadJson("NotJSON")
                    if (gate is ArgsValidator.Gate.Pass) {
                        used.add(name)
                        onToolCall?.invoke(name, gate.args)
                        Logger.i("Agent", "调用工具 $name(${ToolExecutor.summaryOf(rawArgs)})")
                        ToolExecutor.execute(auditCtx, tool, gate.args, onAskPending)
                    } else {
                        ToolExecutor.rejectArgs(auditCtx, tool, rawArgs, gate)
                    }
                }
                toolCalls.add(
                    ToolCallResult(
                        toolName = name.ifEmpty { Txt.AGENT_TOOLCALL_UNNAMED },
                        success = result.success,
                        error = result.error,
                        exitCode = result.exitCode,
                        durationMs = System.currentTimeMillis() - startedAt
                    )
                )
                if (!result.success) {
                    Logger.w("Agent", "工具 $name 失败：${result.error}")
                }
                evidence.add(
                    AnswerReview.Evidence(
                        toolName = name.ifEmpty { Txt.AGENT_TOOLCALL_UNNAMED },
                        success = result.success,
                        detail = result.forModel().take(AnswerReview.DETAIL_LIMIT)
                    )
                )
                msgs.put(
                    JSONObject()
                        .put("role", "tool")
                        .put("tool_call_id", id)
                        .put("content", result.forModel().take(4000))
                )
                if (!result.success && badArg) {
                    val key = name + "#" + rawArgs.hashCode()
                    val times = (badArgSeen[key] ?: 0) + 1
                    badArgSeen[key] = times
                    if (times >= MAX_SAME_BAD_ARGS) {
                        Logger.w("Agent", "同一份参数连续被拒 $times 次，停止重试")
                        return RunResult(
                            text = String.format(Txt.AGENT_ARGS_ABORT_FMT, name),
                            usedTools = used,
                            toolCalls = toolCalls
                        )
                    }
                    msgs.put(
                        JSONObject().put("role", "system")
                            .put("content", String.format(
                                Txt.AGENT_ARGS_FIX_SYSTEM_FMT,
                                name,
                                times,
                                tool?.let { ToolSignature.of(it.parameters) } ?: "未知",
                                rawArgs.take(300)
                            ))
                    )
                }
            }
        }

        Logger.w("Agent", "达到轮数上限 $maxRounds，强制收尾")
        val lastFailed = toolCalls.filter { !it.success }
        val tail = buildString {
            append("\n\n---\n")
            append("工具调用轮数已达上限（$maxRounds 轮），事情可能还没做完。\n")
            append("用你平常的口气说：做成了什么、还差什么，别写成工作报告。\n")
            append("别声称「已完成 / 全部做好 / 任务结束」，除非确实已经全部完成。")
            if (lastFailed.isNotEmpty()) {
                append("\n")
                append("有工具失败了，别把失败说成成了；顺口说一句是哪个、什么原因就行，不用列清单。\n")
                append(failureBody(lastFailed))
            }
        }
        msgs.put(
            org.json.JSONObject()
                .put("role", "system")
                .put("content", tail)
        )
        val finalMsg = callOnce(model, msgs, toolSchemas, temperature, maxTokens) ?: return null
        var text = com.ajx.botforge.ai.ProtocolLeak.strip(finalMsg.optString("content").trim())
        val tailFake = (toolCalls.isEmpty() && claimsExecution(text)) ||
            (evidence.isEmpty() && claimsFacts(text))
        if (lastFailed.isEmpty() && tailFake) {
            Logger.w("Agent", "收尾轮编造，替换为如实说明")
            text = HONEST_FALLBACK
        } else if (reviewCount < REVIEW_LIMIT) {
            reviewCount++
            val verdict = AnswerReview.postCheck(model, user, text, evidence)
            if (verdict != null && !verdict.ok) {
                Logger.w("Agent", "复审否决：" + verdict.reason)
                Logger.w("Agent", "收尾轮复审不通过，替换为如实说明")
                text = HONEST_FALLBACK
            }
        }
        val body = text.ifEmpty { "（处理步骤过多，已中止，任务可能未完成）" }
        val finalText = retellFailure(model, msgs, body, lastFailed, temperature, maxTokens)
        return RunResult(text = finalText, usedTools = used, toolCalls = toolCalls)
    }

    private fun anomaly(fmt: String, detail: String): JSONObject? {
        val reason = String.format(fmt, detail)
        anomalySlot.set(reason)
        Logger.w("Agent", reason)
        return null
    }

    /**
     * 生成一份回传给上游的副本，修好时才替换 arguments，修不好保留原串。
     * 必须是副本：入参 msg 里的 tool_calls 同时是本轮校验用的那一份，
     * 直接改写它会让校验去验证修补产物而不是模型真正发来的参数。
     */
    private fun sanitizeCalls(msg: JSONObject): JSONObject {
        val copy = runCatching { JSONObject(msg.toString()) }.getOrNull() ?: return msg
        val calls = copy.optJSONArray("tool_calls") ?: return copy
        for (i in 0 until calls.length()) {
            val c = calls.optJSONObject(i) ?: continue
            val fn = c.optJSONObject("function") ?: continue
            val raw = fn.optString("arguments")
            val fixed = ArgsRepair.forUpstream(raw)
            if (fixed != null && fixed != raw) {
                fn.put("arguments", fixed)
                Logger.w("Agent", "参数不是合法 JSON，已修补后回传（第 ${i + 1} 个调用）")
            } else if (fixed == null) {
                // 上游要求 arguments 必须是合法 JSON，直接塞原串会让整轮请求 400。
                // 这里换成合法占位，让模型下一轮看到失败原因；校验用的是 msg 里的原串，不会被骗。
                fn.put("arguments", ArgsRepair.unparsedPlaceholder(raw))
                val keys = ArgsRepair.textualKeys(raw)
                Logger.w(
                    "Agent",
                    "参数修不好，改用占位回传（第 ${i + 1} 个调用），" +
                        "看得见的字段：${if (keys.isEmpty()) "未识别" else keys.joinToString()}；" +
                        "原文 ${raw.length} 字：${raw.take(160)}"
                )
            }
        }
        return copy
    }

    internal fun callOnce(
        model: Config.Model,
        msgs: JSONArray,
        tools: JSONArray?,
        temperature: Float,
        maxTokens: Int
    ): JSONObject? {
        val url = normalizeBase(model.baseUrl)
        val body = JSONObject()
            .put("model", model.model)
            .put("messages", msgs)
            .put("max_tokens", maxTokens)
            .put("stream", false)
        com.ajx.botforge.ai.RequestShape.applyOpenAi(body, model, temperature)
        applyThinking(body, model)
        com.ajx.botforge.ai.RequestShape.merge(
            body,
            com.ajx.botforge.ai.RequestShape.extraBody(model.extraBody)
        )
        if (tools != null && tools.length() > 0) {
            body.put("tools", tools)
            body.put("tool_choice", "auto")
        }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = model.timeout * 1000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer ${model.apiKey}")
                setRequestProperty("Accept", "application/json")
                com.ajx.botforge.ai.RequestShape.headers(model.extraHeaders).forEach { (k, v) ->
                    setRequestProperty(k, v)
                }
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
            if (code !in 200..299) {
                Logger.w("Agent", "HTTP $code（model=${body.optString("model")}）: ${text.take(300)}")
                AiFail.record(code, url, model.model, text)
                Usage.recordFail(model.id)
                return null
            }
            val obj = JSONObject(text)
            Usage.fromOpenAi(obj.optJSONObject("usage"))?.let { Usage.recordOk(model.id, model.name, it) }
            val choices = obj.optJSONArray("choices")
            if (choices == null) {
                return anomaly(Txt.AGENT_ANOMALY_NO_CHOICES_FMT, text.take(200))
            }
            if (choices.length() == 0) {
                return anomaly(Txt.AGENT_ANOMALY_EMPTY_CHOICES_FMT, text.take(200))
            }
            val message = choices.optJSONObject(0)?.optJSONObject("message")
            if (message == null) {
                return anomaly(Txt.AGENT_ANOMALY_NO_MESSAGE_FMT, text.take(200))
            }
            if (message.has("tool_calls") && message.optJSONArray("tool_calls") == null) {
                return anomaly(Txt.AGENT_ANOMALY_TOOLCALLS_FMT, message.opt("tool_calls")?.toString() ?: "null")
            }
            message
        } catch (e: Exception) {
            Logger.w("Agent", "请求失败：${e.javaClass.simpleName} ${e.message}")
            null
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }
}
