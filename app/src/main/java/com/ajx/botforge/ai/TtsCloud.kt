package com.ajx.botforge.ai

import android.content.Context
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.data.SecretStore
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

object TtsCloud {

    private const val BASE = "https://api.breeze.blue"
    private const val CONNECT_MS = 15000
    private const val READ_MS = 90000

    @Synchronized
    fun synth(ctx: Context, text: String, outError: (String) -> Unit): ByteArray? {
        val t = text.trim()
        if (t.isEmpty()) {
            outError("待合成文本为空")
            return null
        }
        val key = SecretStore.get(SecretStore.TTS_KEY).trim()
        if (key.isEmpty()) {
            outError("未填写 BreezeBlue API Key")
            return null
        }
        val voice = Config.ttsVoiceId.trim()
        if (voice.isEmpty()) {
            outError("未填写 Voice ID")
            return null
        }
        val url = BASE + "/v1/text-to-speech/" + voice + "?output_format=wav_24000"
        val body = JSONObject()
            .put("text", t)
            .put("model_id", Config.ttsModelId)
            .apply {
                val ins = Config.ttsInstructions.trim()
                if (ins.isNotEmpty()) put("instructions", ins)
            }
            .toString()

        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_MS
                readTimeout = READ_MS
                doOutput = true
                setRequestProperty("xi-api-key", key)
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "audio/wav")
            }
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code != 200) {
                val err = readText(conn.errorStream)
                outError("云端合成失败 $code：" + err.take(200))
                Logger.w("Voice", "BreezeBlue $code: " + err.take(300))
                return null
            }
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.size < 100) {
                outError("云端返回内容为空")
                return null
            }
            bytes
        } catch (e: Throwable) {
            outError("云端合成异常：" + e.javaClass.simpleName + ": " + e.message)
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    fun probe(key: String, outError: (String) -> Unit): String? {
        if (key.trim().isEmpty()) {
            outError("未填写 API Key")
            return null
        }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(BASE + "/v1/api-keys/current").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_MS
                readTimeout = 20000
                setRequestProperty("xi-api-key", key.trim())
            }
            val code = conn.responseCode
            val body = readText(if (code == 200) conn.inputStream else conn.errorStream)
            if (code != 200) {
                outError("Key 无效 $code：" + body.take(160))
                return null
            }
            val o = runCatching { JSONObject(body).optJSONObject("api_key") }.getOrNull()
            val name = o?.optString("name").orEmpty()
            val status = o?.optString("status").orEmpty()
            "$name / $status"
        } catch (e: Throwable) {
            outError("校验异常：" + e.javaClass.simpleName + ": " + e.message)
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    fun claimDaily(cookie: String, outError: (String) -> Unit): String? {
        if (cookie.trim().isEmpty()) {
            outError("未填写 Cookie")
            return null
        }
        return postJson(
            BASE + "/api/credits/daily-claim",
            mapOf("Cookie" to cookie.trim()),
            outError
        ) { body ->
            val o = runCatching { JSONObject(body) }.getOrNull()
            when {
                o == null -> "返回无法解析"
                o.optBoolean("claimed") -> "已领取 " + o.optString("credits_issued", "?") + " 积分"
                o.optBoolean("already_claimed") -> "今日已领过"
                else -> body.take(160)
            }
        }
    }

    fun creditSummary(cookie: String, outError: (String) -> Unit): String? {
        if (cookie.trim().isEmpty()) {
            outError("未填写 Cookie")
            return null
        }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(BASE + "/api/credits/summary").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_MS
                readTimeout = 20000
                setRequestProperty("Cookie", cookie.trim())
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val body = readText(if (code == 200) conn.inputStream else conn.errorStream)
            if (code != 200) {
                outError("查询失败 $code：" + body.take(140))
                return null
            }
            val o = runCatching { JSONObject(body) }.getOrNull()
            val bal = o?.optString("balance").orEmpty()
            val claimed = o?.optString("claimed_today").orEmpty()
            "余额 " + bal.ifEmpty { "?" } + "，今日" + if (claimed == "true") "已领" else "未领"
        } catch (e: Throwable) {
            outError("查询异常：" + e.javaClass.simpleName + ": " + e.message)
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    data class Usage(val chars: Int, val cost: Double, val whenText: String, val keyName: String)

    fun usageList(outError: (String) -> Unit): Pair<String, List<Usage>>? {
        val key = SecretStore.get(SecretStore.TTS_KEY).trim()
        if (key.isEmpty()) {
            outError("未填写 API Key")
            return null
        }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(BASE + "/v1/usage?page_size=10").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_MS
                readTimeout = 25000
                setRequestProperty("xi-api-key", key)
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val body = readText(if (code == 200) conn.inputStream else conn.errorStream)
            if (code != 200) {
                outError("查询失败 $code：" + body.take(140))
                return null
            }
            val root = JSONObject(body)
            val sum = root.optJSONObject("summary")
            val head = "共 " + sum?.optInt("request_count", 0) + " 次，消耗 " +
                sum?.optDouble("total_cost", 0.0) + " 积分"
            val items = root.optJSONArray("items")
            val list = ArrayList<Usage>()
            if (items != null) {
                for (i in 0 until items.length()) {
                    val o = items.optJSONObject(i) ?: continue
                    val t = o.optString("created_at")
                    val short = if (t.length >= 16) t.substring(5, 16).replace("T", " ") else t
                    list.add(
                        Usage(
                            chars = o.optInt("text_characters"),
                            cost = o.optDouble("cost", 0.0),
                            whenText = short,
                            keyName = o.optString("api_key_name")
                        )
                    )
                }
            }
            head to list
        } catch (e: Throwable) {
            outError("查询异常：" + e.javaClass.simpleName + ": " + e.message)
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun postJson(
        url: String,
        headers: Map<String, String>,
        outError: (String) -> Unit,
        pick: (String) -> String
    ): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_MS
                readTimeout = 30000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            conn.outputStream.use { it.write("{}".toByteArray()) }
            val code = conn.responseCode
            val body = readText(if (code == 200) conn.inputStream else conn.errorStream)
            if (code != 200) {
                outError("请求失败 $code：" + body.take(140))
                return null
            }
            pick(body)
        } catch (e: Throwable) {
            outError("请求异常：" + e.javaClass.simpleName + ": " + e.message)
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun readText(s: InputStream?): String {
        if (s == null) return ""
        return try {
            val out = ByteArrayOutputStream()
            s.use { input ->
                val buf = ByteArray(4096)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    if (out.size() > 65536) break
                }
            }
            out.toString(Charsets.UTF_8.name())
        } catch (e: Throwable) {
            ""
        }
    }
}
