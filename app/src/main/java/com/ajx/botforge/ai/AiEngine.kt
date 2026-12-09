package com.ajx.botforge.ai
import com.ajx.botforge.ai.tool.Tool
import com.ajx.botforge.ai.tool.toAnthropicSchema
import com.ajx.botforge.data.AiFail
import com.ajx.botforge.data.Usage
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
object AiEngine {
    data class Msg(val role: String, val content: String)
    data class AiReply(
        val text: String?,
        val stopReason: String,
        val toolUses: List<AnthropicCodec.ToolUseBlock>,
        val rawAssistantTurn: Map<String, Any?>?
    ) {
        val isToolUse: Boolean get() = stopReason == AnthropicCodec.STOP_TOOL_USE
        fun textOrEmpty(): String = text ?: ""
    }

    private fun normalizeBase(base: String): String = EndpointCompleter.chatCompletions(base)

    private fun applyThinking(body: JSONObject, model: Config.Model) {
        val t = model.thinking.trim().lowercase()
        if (t != "enabled" && t != "disabled") return
        body.put("thinking", JSONObject().put("type", t))
    }
    private fun noTools(tools: List<Tool>): Boolean = tools.isEmpty()
    fun chat(
        model: Config.Model,
        system: String,
        history: List<Msg>,
        user: String,
        temperature: Float,
        maxTokens: Int,
        images: List<String> = emptyList()
    ): String? {
        return if (model.type == "anthropic") {
            chatAnthropic(model, system, history, user, temperature, maxTokens, images)
        } else {
            chatOpenAi(model, system, history, user, temperature, maxTokens, images)
        }
    }
    fun chatWithTools(
        model: Config.Model,
        system: String,
        history: List<Msg>,
        user: String,
        temperature: Float,
        maxTokens: Int,
        images: List<String> = emptyList(),
        tools: List<Tool> = emptyList(),
        toolChoice: String? = "auto"
    ): AiReply? {
        if (noTools(tools)) {
            return chat(model, system, history, user, temperature, maxTokens, images)?.let {
                AiReply(it, "end_turn", emptyList(), null)
            }
        }
        return if (model.type == "anthropic") {
            anthropicComplete(model, system, history, user, temperature, maxTokens, images, tools, toolChoice)
        } else {
            chat(model, system, history, user, temperature, maxTokens, images)?.let {
                AiReply(it, "end_turn", emptyList(), null)
            }
        }
    }

    private fun toJson(value: Any?): Any = when (value) {
        null -> JSONObject.NULL
        is Map<*, *> -> {
            val obj = JSONObject()
            value.forEach { (k, v) ->
                val jv = toJson(v)
                if (jv !== JSONObject.NULL) obj.put(k.toString(), jv)
            }
            obj
        }
        is List<*> -> {
            val arr = JSONArray()
            value.forEach { arr.put(toJson(it)) }
            arr
        }
        else -> value
    }
    private fun toKotlin(value: Any?): Any? = when {
        value == null -> null
        value === JSONObject.NULL -> null
        value is JSONObject -> {
            val out = LinkedHashMap<String, Any?>()
            val it = value.keys()
            while (it.hasNext()) {
                val k = it.next()
                out[k] = toKotlin(value.opt(k))
            }
            out
        }
        value is JSONArray -> {
            val out = ArrayList<Any?>()
            for (i in 0 until value.length()) out.add(toKotlin(value.opt(i)))
            out
        }
        else -> value
    }
    @Suppress("UNCHECKED_CAST")
    private fun asStringMap(value: Any?): Map<String, Any?> =
        (toKotlin(value) as? Map<String, Any?>) ?: emptyMap()
    private fun specOf(tool: Tool): AnthropicCodec.ToolSpec {
        val schema = tool.toAnthropicSchema()
        return AnthropicCodec.ToolSpec(
            name = schema.optString("name"),
            description = schema.optString("description"),
            inputSchema = asStringMap(schema.opt("input_schema"))
        )
    }
    private fun userContent(user: String, images: List<String>): Any {
        if (images.isEmpty()) return user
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
    private fun chatOpenAi(
        model: Config.Model,
        system: String,
        history: List<Msg>,
        user: String,
        temperature: Float,
        maxTokens: Int,
        images: List<String> = emptyList()
    ): String? {
        val url = normalizeBase(model.baseUrl)
        val msgs = JSONArray()
        if (system.isNotBlank()) {
            msgs.put(JSONObject().put("role", "system").put("content", system))
        }
        history.forEach { msgs.put(JSONObject().put("role", it.role).put("content", it.content)) }
        msgs.put(JSONObject().put("role", "user").put("content", userContent(user, images)))
        val body = JSONObject()
            .put("model", model.model)
            .put("messages", msgs)
            .put("max_tokens", maxTokens)
            .put("stream", false)
        RequestShape.applyOpenAi(body, model, temperature)
        applyThinking(body, model)
        RequestShape.merge(body, RequestShape.extraBody(model.extraBody))
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = model.timeout * 1000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer ${model.apiKey}")
                setRequestProperty("Accept", "application/json")
                RequestShape.headers(model.extraHeaders).forEach { (k, v) ->
                    setRequestProperty(k, v)
                }
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
            if (code !in 200..299) {
                Logger.w("AI", "HTTP $code（model=${body.optString("model")}）: ${text.take(300)}")
                AiFail.record(code, url, model.model, text)
                Usage.recordFail(model.id)
                return null
            }
            val obj = JSONObject(text)
                Usage.fromOpenAi(obj.optJSONObject("usage"))?.let { Usage.recordOk(model.id, model.name, it) }
            val choices = obj.optJSONArray("choices") ?: return null
            if (choices.length() == 0) return null
            val m = choices.getJSONObject(0).optJSONObject("message") ?: return null
            return m.optString("content").trim().ifBlank { null }
        } catch (e: Exception) {
            Logger.w("AI", "调用失败：${e.javaClass.simpleName} ${e.message}")
            return null
        } finally {
            try {
                conn?.disconnect()
            } catch (_: Exception) {
            }
        }
    }
    private fun chatAnthropic(
        model: Config.Model,
        system: String,
        history: List<Msg>,
        user: String,
        temperature: Float,
        maxTokens: Int,
        images: List<String> = emptyList(),
        tools: List<Tool> = emptyList()
    ): String? {
        val reply = anthropicComplete(model, system, history, user, temperature, maxTokens, images, tools, "auto")
        return reply?.text?.takeIf { it.isNotBlank() }
    }
    private fun anthropicComplete(
        model: Config.Model,
        system: String,
        history: List<Msg>,
        user: String,
        temperature: Float,
        maxTokens: Int,
        images: List<String>,
        tools: List<Tool>,
        toolChoice: String?
    ): AiReply? {
        val url = EndpointCompleter.messages(model.baseUrl)
        val turns = history.map { AnthropicCodec.HistoryTurn(it.role, it.content) }
        val imageList = images.mapNotNull { AnthropicCodec.imageFromDataUrl(it) }
        val specs = tools.map { specOf(it) }
        val bodyMap = AnthropicCodec.buildRequestBody(
            model = model.model,
            system = system,
            history = turns,
            user = user,
            temperature = temperature.toDouble(),
            maxTokens = maxTokens,
            images = imageList,
            tools = specs,
            toolChoice = toolChoice
        )
        val mutableBody = bodyMap.toMutableMap()
        RequestShape.applyAnthropic(mutableBody, model, temperature.toDouble())
        val body = toJson(mutableBody) as JSONObject
        RequestShape.merge(body, RequestShape.extraBody(model.extraBody))
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = model.timeout * 1000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-api-key", model.apiKey)
                setRequestProperty(
                    "anthropic-version",
                    RequestShape.anthropicVersion(model, "2023-06-01")
                )
                RequestShape.headers(model.extraHeaders).forEach { (k, v) ->
                    setRequestProperty(k, v)
                }
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
            if (code !in 200..299) {
                Logger.w("AI", "anthropic HTTP $code: ${text.take(300)}")
                AiFail.record(code, url, model.model, text)
                Usage.recordFail(model.id)
                return null
            }
            val rawObj = JSONObject(text)
            Usage.fromAnthropic(rawObj.optJSONObject("usage"))?.let { Usage.recordOk(model.id, model.name, it) }
            val reply = AnthropicCodec.parseResponse(asStringMap(rawObj)) ?: return null
            if (reply.unknownTypes.isNotEmpty()) {
                Logger.i("AI", "anthropic 返回了未处理的块类型：${reply.unknownTypes.joinToString(",")}")
            }
            val plain = reply.text.trim().ifBlank { null }
            val assistantTurn = if (reply.toolUses.isEmpty()) {
                null
            } else {
                AnthropicCodec.assistantTurn(reply.toolUses, reply.text)
            }
            return AiReply(plain, reply.stopReason, reply.toolUses, assistantTurn)
        } catch (e: Exception) {
            Logger.w("AI", "anthropic 失败：${e.message}")
            return null
        } finally {
            try {
                conn?.disconnect()
            } catch (_: Exception) {
            }
        }
    }
    fun ping(model: Config.Model): String {
        val r = chat(model, "你是测试助手，只回一个字。", emptyList(), "回一个字：好", 0f, 64)
        return r ?: "失败（详见日志）"
    }
}
