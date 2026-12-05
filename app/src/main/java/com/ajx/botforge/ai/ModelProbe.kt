package com.ajx.botforge.ai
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
    /**
     * 探针的 max_tokens 必须足够容纳推理。DeepSeek 默认就开思考（thinking 不传等于开启），
     * 实测同一个模型：max_tokens=8 时 200 + 空正文（finish_reason=length，reasoning 吃满），
     * max_tokens=400 时正常出字。所以只有在明确关闭思考时才敢用极小的 8。
     */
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
}
