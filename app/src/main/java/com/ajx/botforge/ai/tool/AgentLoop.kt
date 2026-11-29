package com.ajx.botforge.ai.tool
import com.ajx.botforge.data.AuditStore
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.ui.text.Txt
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
object AgentLoop {
    data class RunResult(
        val text: String,
        val usedTools: List<String>
    )
    data class AuditContext(
        val botId: String = "",
        val scene: String = "internal",
        val userOpenId: String? = null
    )
    object AuditBridge {
        @Volatile
        private var current: AuditContext? = null
        fun set(ctx: AuditContext?) {
            current = ctx
        }
        fun get(): AuditContext? = current
        fun clear() {
            current = null
        }
    }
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
    internal fun claimsExecution(text: String): Boolean {
        if (text.isBlank()) return false
        val hitClaim = CLAIM_PATTERNS.any { it.containsMatchIn(text) }
        if (!hitClaim) return false
        val hypothetical = Regex("""如果|假设|假如|若是|将会|会输出|应该会""").containsMatchIn(text)
        val hasTrace = OUTPUT_TRACES.any { it.containsMatchIn(text) }
        return hasTrace || !hypothetical
    }
    private const val HONEST_FALLBACK =
        "（这一轮我并没有实际执行任何工具，所以没有真实结果。需要我动手的话，请再说一次。）"
    private const val NO_ACTION_SYSTEM = """

---
【系统约束 · 必须遵守】
你在上一轮回复中声称已经执行了操作，但系统记录显示：
你这一轮一次工具都没有调用，因此不存在任何真实执行结果。

现在请重新回答用户：要么真正调用合适的工具去做，要么如实说明你没有执行。
禁止在没有调用工具的情况下声称「已执行 / 已成功 / 输出是…」。
"""
    private fun normalizeBase(base: String): String {
        var b = base.trim().trimEnd('/')
        if (b.endsWith("/chat/completions")) return b
        if (!b.endsWith("/v1")) b = "$b/v1"
        return "$b/chat/completions"
    }
    fun run(
        model: Config.Model,
        system: String,
        history: List<com.ajx.botforge.ai.AiEngine.Msg>,
        user: String,
        temperature: Float,
        maxTokens: Int,
        tools: List<Tool>,
        onToolCall: ((String, JSONObject) -> Unit)? = null,
        auditCtx: AuditContext = AuditContext()
    ): RunResult? {
        AuditBridge.set(auditCtx)
        try {
            return runInner(
                model, system, history, user, temperature, maxTokens, tools, onToolCall, auditCtx
            )
        } finally {
            AuditBridge.clear()
        }
    }
    private fun runInner(
        model: Config.Model,
        system: String,
        history: List<com.ajx.botforge.ai.AiEngine.Msg>,
        user: String,
        temperature: Float,
        maxTokens: Int,
        tools: List<Tool>,
        onToolCall: ((String, JSONObject) -> Unit)?,
        auditCtx: AuditContext
    ): RunResult? {
        if (model.type == "anthropic" || tools.isEmpty()) {
            val t = com.ajx.botforge.ai.ApiPool.chat(
                model, system, history, user, temperature, maxTokens
            )
            return t?.let { RunResult(it, emptyList()) }
        }
        val toolMap = tools.associateBy { it.name }
        val toolSchemas = JSONArray()
        tools.forEach { toolSchemas.put(it.toOpenAiSchema()) }
        val msgs = JSONArray()
        if (system.isNotBlank()) {
            msgs.put(JSONObject().put("role", "system").put("content", system))
        }
        history.forEach {
            msgs.put(JSONObject().put("role", it.role).put("content", it.content))
        }
        msgs.put(JSONObject().put("role", "user").put("content", user))
        val used = mutableListOf<String>()
        val maxRounds = Config.toolMaxRounds
        var guardUsed = false          
        var lastFailed = false         
        repeat(maxRounds) { round ->
            val msg = callOnce(model, msgs, toolSchemas, temperature, maxTokens) ?: return null
            val calls = msg.optJSONArray("tool_calls")
            if (calls == null || calls.length() == 0) {
                val text = msg.optString("content").trim()
                if (used.isEmpty() && claimsExecution(text)) {
                    Logger.w("Agent", "第 ${round + 1} 轮检测到编造：未调用工具却声称已执行")
                    if (!guardUsed) {
                        guardUsed = true
                        msgs.put(JSONObject().put("role", "assistant").put("content", text))
                        msgs.put(JSONObject().put("role", "system").put("content", NO_ACTION_SYSTEM))
                        return@repeat
                    }
                    Logger.w("Agent", "重问后仍然编造，替换为如实说明")
                    return RunResult(HONEST_FALLBACK, used)
                }
                Logger.i("Agent", "第 ${round + 1} 轮收敛，工具调用 ${used.size} 次")
                return RunResult(text.ifEmpty { "（模型没有返回内容）" }, used)
            }
            msgs.put(msg)
            for (i in 0 until calls.length()) {
                val c = calls.getJSONObject(i)
                val id = c.optString("id")
                val fn = c.optJSONObject("function")
                val name = fn?.optString("name") ?: ""
                val rawArgs = fn?.optString("arguments") ?: "{}"
                val argsObj = try {
                    JSONObject(rawArgs)
                } catch (e: Exception) {
                    JSONObject()
                }
                val tool = toolMap[name]
                val result: ToolResult = if (tool == null) {
                    ToolResult.fail("没有名为 $name 的工具，可用工具：${toolMap.keys.joinToString("、")}")
                } else {
                    used.add(name)
                    onToolCall?.invoke(name, argsObj)
                    Logger.i("Agent", "调用工具 $name(${rawArgs.take(120)})")
                    val t0 = System.currentTimeMillis()
                    val out: ToolResult = try {
                        tool.run(argsObj)
                    } catch (e: Throwable) {
                        Logger.w("Agent", "工具 $name 抛异常: ${e.message}")
                        ToolResult.fail("${e.javaClass.simpleName}: ${e.message ?: "无详情"}")
                    }
                    val auditError = out.error?.takeIf { it.isNotBlank() }
                        ?: if (out.success) null else Txt.AUDIT_FAIL_NO_REASON
                    if (!tool.auditsItself) {
                        AuditStore.record(
                            AuditStore.AuditRecord(
                                timestamp = t0,
                                botId = auditCtx.botId,
                                scene = auditCtx.scene,
                                userOpenId = auditCtx.userOpenId,
                                packageId = tool.packageId,
                                toolOrCmd = name,
                                argsDigest = AuditStore.digestArgs(rawArgs),
                                decision = AuditStore.Decision.ALLOW,
                                exitCode = null,
                                durationMs = System.currentTimeMillis() - t0,
                                error = auditError
                            )
                        )
                    }
                    out
                }
                lastFailed = !result.success
                if (!result.success) {
                    Logger.w("Agent", "工具 $name 失败: ${result.error}")
                }
                msgs.put(
                    JSONObject()
                        .put("role", "tool")
                        .put("tool_call_id", id)
                        .put("content", result.forModel().take(4000))
                )
            }
        }
        Logger.w("Agent", "达到轮数上限 $maxRounds，强制收尾")
        val tail = buildString {
            append("\n\n---\n【系统约束 · 必须遵守】\n")
            append("工具调用轮数已达上限（$maxRounds 轮），任务可能还没有完成。\n")
            append("请如实汇报现在的真实进度：已经成功做了什么、还差什么没做。\n")
            append("禁止声称「已完成 / 全部做好 / 任务结束」，除非确实已经全部完成。")
            if (lastFailed) {
                append("\n注意：最近一次工具调用是失败的，请把失败原因如实告诉用户。")
            }
        }
        msgs.put(
            org.json.JSONObject()
                .put("role", "system")
                .put("content", tail)
        )
        val finalMsg = callOnce(model, msgs, toolSchemas, temperature, maxTokens) ?: return null
        var text = finalMsg.optString("content").trim()
        if (used.isEmpty() && claimsExecution(text)) {
            Logger.w("Agent", "收尾轮编造，替换为如实说明")
            text = HONEST_FALLBACK
        }
        return RunResult(text.ifEmpty { "（处理步骤过多，已中止，任务可能未完成）" }, used)
    }
    private fun callOnce(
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
            .put("temperature", temperature.toDouble())
            .put("max_tokens", maxTokens)
            .put("stream", false)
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
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
            if (code !in 200..299) {
                Logger.w("Agent", "HTTP $code: ${text.take(300)}")
                return null
            }
            val obj = JSONObject(text)
            val choices = obj.optJSONArray("choices") ?: return null
            if (choices.length() == 0) return null
            choices.getJSONObject(0).optJSONObject("message")
        } catch (e: Exception) {
            Logger.w("Agent", "请求失败: ${e.javaClass.simpleName} ${e.message}")
            null
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }
}
