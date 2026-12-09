package com.ajx.botforge.ai
import com.ajx.botforge.ai.tool.AuditContext
import com.ajx.botforge.ai.tool.Tool
import com.ajx.botforge.ai.tool.ToolResult
import com.ajx.botforge.ai.tool.toAnthropicSchema
import com.ajx.botforge.ai.tool.toOpenAiSchema
import com.ajx.botforge.data.AiFail
import com.ajx.botforge.data.Config
import com.ajx.botforge.ui.text.Txt
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
object ModelProbe {
    data class ModelInfo(val id: String, val display: String)
    data class ListResult(
        val ok: Boolean,
        val models: List<ModelInfo>,
        val message: String
    )
    data class PingResult(
        val ok: Boolean,
        val latencyMs: Long,
        val message: String
    )

    /** 单项能力探测结果。[state] 取 ok / fail / unknown。 */
    data class Capability(val name: String, val state: String, val detail: String)

    private const val CAP_OK = "ok"
    private const val CAP_FAIL = "fail"
    private const val CAP_UNKNOWN = "unknown"

    private val PROBE_TOOL = object : Tool {
        override val name = "get_probe_value"
        override val description = "读取一个测试用的数值，调用后返回固定结果。"
        override val parameters = JSONObject()
            .put("type", "object")
            .put("properties", JSONObject())
            .put("required", JSONArray())

        override fun run(ctx: AuditContext, args: JSONObject): ToolResult =
            ToolResult.ok("probe-ok")
    }

    /**
     * 32×32 纯红方块，用于试探模型能不能看图。
     * 用纯色而非 1×1：1×1 看不出颜色，模型只能靠猜，判定没有意义。
     */
    private const val PROBE_IMAGE =
        "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAIAAAD8GO2jAAAAJ0lEQVR42u3NsQkAAAjAsP7/tF7hIASyp6lTCQQCgUAgEAgEgi/BAjLD/C5w/SM9AAAAAElFTkSuQmCC"

    /** 从纯文本回答里抽正文，用于判断模型到底回没回话。 */
    private fun textOfOpenAi(body: String): String? {
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val msg = obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
            ?: return null
        return msg.optString("content").trim()
    }

    private fun textOfAnthropic(body: String): String? {
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val blocks = obj.optJSONArray("content") ?: return null
        val sb = StringBuilder()
        for (i in 0 until blocks.length()) {
            val b = blocks.optJSONObject(i) ?: continue
            if (b.optString("type") == "text") sb.append(b.optString("text"))
        }
        return sb.toString().trim()
    }

    /** 模型是否真的答出了红色。只认「红」字，避免把空回答或胡言当成支持。 */
    private fun looksRed(answer: String?): Boolean {
        if (answer.isNullOrBlank()) return false
        val low = answer.lowercase()
        return low.contains("红") || low.contains("red")
    }
    private fun baseUrlOf(base: String): String {
        var b = base.trim().trimEnd('/')
        b = b.removeSuffix("/chat/completions").removeSuffix("/messages")
        return b
    }
    private fun open(url: String, key: String, type: String, timeoutSec: Int): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "GET"
        c.connectTimeout = timeoutSec * 1000
        c.readTimeout = timeoutSec * 1000
        c.setRequestProperty("Accept", "application/json")
        if (type == "anthropic") {
            c.setRequestProperty("x-api-key", key)
            c.setRequestProperty("anthropic-version", "2023-06-01")
        } else {
            c.setRequestProperty("Authorization", "Bearer $key")
        }
        return c
    }
    private fun readAll(c: HttpURLConnection): String {
        val stream = if (c.responseCode in 200..299) c.inputStream else c.errorStream
        if (stream == null) return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }
    fun listModels(model: Config.Model): ListResult {
        val base = baseUrlOf(model.baseUrl)
        if (base.isBlank()) return ListResult(false, emptyList(), "接口地址为空")
        val url = "$base/models"
        var conn: HttpURLConnection? = null
        return try {
            val c = open(url, model.apiKey, model.type, minOf(model.timeout, 30))
            conn = c
            val body = readAll(c)
            val code = c.responseCode
            if (code !in 200..299) {
                return ListResult(false, emptyList(), "HTTP $code：${body.take(200)}")
            }
            val arr: JSONArray = try {
                val o = JSONObject(body)
                when {
                    o.has("data") -> o.getJSONArray("data")
                    o.has("models") -> o.getJSONArray("models")
                    else -> JSONArray()
                }
            } catch (e: Exception) {
                JSONArray(body)
            }
            val out = mutableListOf<ModelInfo>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").ifBlank { o.optString("name") }
                if (id.isBlank()) continue
                val disp = o.optString("display_name").ifBlank { id }
                out.add(ModelInfo(id, disp))
            }
            if (out.isEmpty()) {
                ListResult(false, emptyList(), "接口通了，但没有返回可用模型")
            } else {
                out.sortBy { it.id }
                ListResult(true, out, "获取到 ${out.size} 个模型")
            }
        } catch (e: Exception) {
            ListResult(false, emptyList(), "请求失败：${e.javaClass.simpleName} ${e.message ?: ""}".trim())
        } finally {
            try {
                conn?.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    private fun pingMaxTokens(model: Config.Model): Int {
        val t = model.thinking.trim().lowercase()
        return if (t == "disabled") 8 else 256
    }

    fun ping(model: Config.Model): PingResult {
        AiFail.clear()
        val t0 = System.currentTimeMillis()
        return try {
            val reply = AiEngine.chat(
                model = model,
                system = "只回复一个字。",
                history = emptyList(),
                user = "回一个字：好",
                temperature = 0f,
                maxTokens = pingMaxTokens(model)
            )
            val ms = System.currentTimeMillis() - t0
            if (reply.isNullOrBlank()) {
                val f = AiFail.last
                val why = if (f != null) {
                    f.reason()
                } else {
                    Txt.PROBE_EMPTY_BODY
                }
                PingResult(false, ms, why)
            } else {
                PingResult(true, ms, "正常 · ${ms}ms · 回复「${reply.trim().take(16)}」")
            }
        } catch (e: Exception) {
            PingResult(false, System.currentTimeMillis() - t0, "异常：${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun httpPost(
        url: String,
        key: String,
        apiVersion: String,
        headers: List<Pair<String, String>>,
        body: JSONObject,
        timeoutSec: Int
    ): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        return try {
            c.requestMethod = "POST"
            c.connectTimeout = timeoutSec * 1000
            c.readTimeout = timeoutSec * 1000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Accept", "application/json")
            if (apiVersion.isNotEmpty()) {
                c.setRequestProperty("x-api-key", key)
                c.setRequestProperty("anthropic-version", apiVersion)
            } else {
                c.setRequestProperty("Authorization", "Bearer $key")
            }
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
            } ?: ""
            code to text
        } finally {
            try {
                c.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    private fun reasonOf(code: Int, body: String): String {
        if (code in 200..299) return ""
        val head = body.take(160).replace("\n", " ").trim()
        return "HTTP $code：$head"
    }

    /** 发一轮带工具的请求，看模型会不会真的发起调用。 */
    private fun probeTools(
        model: Config.Model,
        headers: List<Pair<String, String>>,
        version: String
    ): Capability {
        val t = model.timeout.coerceIn(10, 60)
        val call = try {
            if (model.type == "anthropic") {
                val body = JSONObject()
                    .put("model", model.model)
                    .put("max_tokens", 256)
                    .put("messages", JSONArray().put(
                        JSONObject().put("role", "user").put("content", "用 get_probe_value 工具读一个值。")
                    ))
                    .put("tools", JSONArray().put(PROBE_TOOL.toAnthropicSchema()))
                    .put("tool_choice", JSONObject().put("type", "auto"))
                RequestShape.merge(body, RequestShape.extraBody(model.extraBody))
                val (code, text) = httpPost(
                    EndpointCompleter.messages(model.baseUrl), model.apiKey, version, headers, body, t
                )
                if (code !in 200..299) return Capability("工具调用", CAP_UNKNOWN, reasonOf(code, text))
                val obj = runCatching { JSONObject(text) }.getOrNull()
                    ?: return Capability("工具调用", CAP_UNKNOWN, "返回不是 JSON")
                val blocks = obj.optJSONArray("content")
                var used = false
                for (i in 0 until (blocks?.length() ?: 0)) {
                    if (blocks!!.optJSONObject(i)?.optString("type") == "tool_use") used = true
                }
                if (used) {
                    Capability("工具调用", CAP_OK, "已发起工具调用")
                } else {
                    val said = textOfAnthropic(text)
                    if (said.isNullOrBlank()) {
                        Capability("工具调用", CAP_UNKNOWN, "没有工具调用且正文为空")
                    } else {
                        Capability("工具调用", CAP_FAIL, "只回了文字，没调工具：${said.take(30)}")
                    }
                }
            } else {
                val body = JSONObject()
                    .put("model", model.model)
                    .put("max_tokens", 256)
                    .put("messages", JSONArray().put(
                        JSONObject().put("role", "user").put("content", "用 get_probe_value 工具读一个值。")
                    ))
                    .put("tools", JSONArray().put(PROBE_TOOL.toOpenAiSchema()))
                    .put("tool_choice", "auto")
                RequestShape.merge(body, RequestShape.extraBody(model.extraBody))
                val (code, text) = httpPost(
                    EndpointCompleter.chatCompletions(model.baseUrl), model.apiKey, "", headers, body, t
                )
                if (code !in 200..299) return Capability("工具调用", CAP_UNKNOWN, reasonOf(code, text))
                val obj = runCatching { JSONObject(text) }.getOrNull()
                    ?: return Capability("工具调用", CAP_UNKNOWN, "返回不是 JSON")
                val calls = obj.optJSONArray("choices")?.optJSONObject(0)
                    ?.optJSONObject("message")?.optJSONArray("tool_calls")
                if (calls != null && calls.length() > 0) {
                    Capability("工具调用", CAP_OK, "已发起工具调用")
                } else {
                    val said = textOfOpenAi(text)
                    if (said.isNullOrBlank()) {
                        Capability("工具调用", CAP_UNKNOWN, "没有工具调用且正文为空")
                    } else {
                        Capability("工具调用", CAP_FAIL, "只回了文字，没调工具：${said.take(30)}")
                    }
                }
            }
        } catch (e: Exception) {
            Capability("工具调用", CAP_UNKNOWN, "请求失败：${e.javaClass.simpleName} ${e.message ?: ""}".trim())
        }
        return call
    }

    /** 发一张 1×1 图片，看模型接不接受图片输入。 */
    private fun probeVision(
        model: Config.Model,
        headers: List<Pair<String, String>>,
        version: String
    ): Capability {
        val t = model.timeout.coerceIn(10, 60)
        return try {
            if (model.type == "anthropic") {
                val media = PROBE_IMAGE.substringAfter("base64,")
                val body = JSONObject()
                    .put("model", model.model)
                    .put("max_tokens", 64)
                    .put("messages", JSONArray().put(
                        JSONObject().put("role", "user").put(
                            "content",
                            JSONArray()
                                .put(JSONObject().put("type", "image").put(
                                    "source", JSONObject().put("type", "base64")
                                        .put("media_type", "image/png").put("data", media)
                                ))
                                .put(JSONObject().put("type", "text").put("text", "图里是什么颜色？一个词。"))
                        )
                    ))
                RequestShape.merge(body, RequestShape.extraBody(model.extraBody))
                val (code, text) = httpPost(
                    EndpointCompleter.messages(model.baseUrl), model.apiKey, version, headers, body, t
                )
                if (code !in 200..299) return Capability("图片识别", CAP_UNKNOWN, reasonOf(code, text))
                val ans = textOfAnthropic(text)
                if (looksRed(ans)) {
                    Capability("图片识别", CAP_OK, "能识别图中颜色")
                } else if (ans.isNullOrBlank()) {
                    Capability(
                        "图片识别", CAP_FAIL,
                        "接受了图片但没回答，通常是把图片悄悄丢了"
                    )
                } else {
                    Capability("图片识别", CAP_FAIL, "回答不符合图片内容：${ans.take(30)}")
                }
            } else {
                val content = JSONArray()
                    .put(JSONObject().put("type", "text").put("text", "图里是什么颜色？一个词。"))
                    .put(
                        JSONObject().put("type", "image_url")
                            .put("image_url", JSONObject().put("url", PROBE_IMAGE))
                    )
                val body = JSONObject()
                    .put("model", model.model)
                    .put("max_tokens", 64)
                    .put("messages", JSONArray().put(
                        JSONObject().put("role", "user").put("content", content)
                    ))
                RequestShape.merge(body, RequestShape.extraBody(model.extraBody))
                val (code, text) = httpPost(
                    EndpointCompleter.chatCompletions(model.baseUrl), model.apiKey, "", headers, body, t
                )
                if (code !in 200..299) return Capability("图片识别", CAP_UNKNOWN, reasonOf(code, text))
                val ans = textOfOpenAi(text)
                if (looksRed(ans)) {
                    Capability("图片识别", CAP_OK, "能识别图中颜色")
                } else if (ans.isNullOrBlank()) {
                    Capability(
                        "图片识别", CAP_FAIL,
                        "接受了图片但没回答，通常是把图片悄悄丢了"
                    )
                } else {
                    Capability("图片识别", CAP_FAIL, "回答不符合图片内容：${ans.take(30)}")
                }
            }
        } catch (e: Exception) {
            Capability("图片识别", CAP_UNKNOWN, "请求失败：${e.javaClass.simpleName} ${e.message ?: ""}".trim())
        }
    }

    /** 探测工具调用与图片输入；两项各自独立，一项失败不影响另一项。 */
    fun capabilities(model: Config.Model): List<Capability> {
        if (model.baseUrl.isBlank() || model.model.isBlank()) {
            return listOf(
                Capability("工具调用", CAP_UNKNOWN, "接口地址或模型标识为空"),
                Capability("图片识别", CAP_UNKNOWN, "接口地址或模型标识为空")
            )
        }
        val headers = RequestShape.headers(model.extraHeaders)
        val version = if (model.type == "anthropic") {
            RequestShape.anthropicVersion(model, "2023-06-01")
        } else {
            ""
        }
        val tools = probeTools(model, headers, version)
        val vision = probeVision(model, headers, version)
        return listOf(tools, vision)
    }

    /**
     * 自动判定一个模型能不能看图。
     *
     * 先发一张纯红图片问颜色：答对了就是能看；答不上来、或者明确说看不到，就无法看图。
     * 拿不准（接口报错、回答不相关）时返回 null，不写入结论，下次发图时会重新试。
     */
    fun autoVision(model: Config.Model): Boolean? {
        if (model.baseUrl.isBlank() || model.model.isBlank() || model.apiKey.isBlank()) return null
        val headers = RequestShape.headers(model.extraHeaders)
        val version = if (model.type == "anthropic") {
            RequestShape.anthropicVersion(model, "2023-06-01")
        } else {
            ""
        }
        val cap = probeVision(model, headers, version)
        return when (cap.state) {
            CAP_OK -> true
            CAP_FAIL -> false
            else -> null
        }
    }

    /**
     * 自动判定一个模型能不能调用工具。
     *
     * 带一个探针工具问一句：真的发起了调用就是能用；只回文字、没真调用就是不能用。
     * 接口报错时返回 null，保留未知状态。
     */
    fun autoTools(model: Config.Model): Boolean? {
        if (model.baseUrl.isBlank() || model.model.isBlank() || model.apiKey.isBlank()) return null
        val headers = RequestShape.headers(model.extraHeaders)
        val version = if (model.type == "anthropic") {
            RequestShape.anthropicVersion(model, "2023-06-01")
        } else {
            ""
        }
        val cap = probeTools(model, headers, version)
        return when (cap.state) {
            CAP_OK -> true
            CAP_FAIL -> false
            else -> null
        }
    }
}
