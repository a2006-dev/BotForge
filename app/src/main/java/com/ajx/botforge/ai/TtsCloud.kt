package com.ajx.botforge.ai

import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.data.SecretStore
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

/**
 * BreezeBlue 云端语音。每个账号各自持有 API Key 与网页 Cookie，
 * 合成走 Key，签到与余额走 Cookie。
 */
object TtsCloud {

    private const val BASE = "https://api.breeze.blue"

    /**
     * 签到与余额是网页端会话接口，且会话 Cookie 写在 breezeblue.ai 域下。
     * 必须请求同域才会带上 Cookie，发到 api.breeze.blue 拿不到会话。
     */
    private const val SESSION_BASE = "https://breezeblue.ai"

    private const val WEB_UA =
        "Mozilla/5.0 (Linux; Android 13; SM-G991B) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/122.0.0.0 Mobile Safari/537.36"

    private fun applySessionHeaders(conn: HttpURLConnection, cookie: String) {
        conn.setRequestProperty("Cookie", cookie)
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", WEB_UA)
        conn.setRequestProperty("Origin", SESSION_BASE)
        conn.setRequestProperty("Referer", SESSION_BASE + "/app/home")
    }
    private const val CONNECT_MS = 15000
    private const val READ_MS = 90000

    fun synth(account: Config.TtsAccount, text: String, outError: (String) -> Unit): ByteArray? {
        val t = text.trim()
        if (t.isEmpty()) {
            outError("待合成文本为空")
            return null
        }
        val key = SecretStore.get(SecretStore.ttsAccountKey(account.id)).trim()
        if (key.isEmpty()) {
            outError("账号「" + account.name + "」未填写 API Key")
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
            tailPadded(bytes)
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

    fun claimDaily(account: Config.TtsAccount, outError: (String) -> Unit): String? {
        val cookie = SecretStore.get(SecretStore.ttsAccountCookie(account.id)).trim()
        if (cookie.isEmpty()) {
            outError("账号「" + account.name + "」未获取 Cookie")
            return null
        }
        return postJson(
            SESSION_BASE + "/api/credits/daily-claim",
            mapOf("Cookie" to cookie),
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

    fun creditSummary(account: Config.TtsAccount, outError: (String) -> Unit): String? {
        val cookie = SecretStore.get(SecretStore.ttsAccountCookie(account.id)).trim()
        if (cookie.isEmpty()) {
            outError("账号「" + account.name + "」未获取 Cookie")
            return null
        }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(SESSION_BASE + "/api/credits/summary").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_MS
                readTimeout = 20000
            }
            applySessionHeaders(conn, cookie)
            val code = conn.responseCode
            val body = readText(if (code == 200) conn.inputStream else conn.errorStream)
            Logger.i("Voice", "余额查询 ${account.name} -> $code")
            if (code != 200) {
                outError("查询失败 $code：" + body.take(140))
                return null
            }
            val o = runCatching { JSONObject(body) }.getOrNull()
            val bal = pickNumber(o, "balance")
            if (bal == "?") return body.take(160)
            val claimed = o?.optBoolean("claimed_today", false) ?: false
            "余额 " + bal + "，今日" + if (claimed) "已领" else "未领"
        } catch (e: Throwable) {
            outError("查询异常：" + e.javaClass.simpleName + ": " + e.message)
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun pickNumber(o: JSONObject?, name: String): String {
        if (o == null) return "?"
        val v = o.opt(name)
        if (v == null || v == JSONObject.NULL) return "?"
        val d = runCatching { (v as? Number)?.toDouble() ?: v.toString().toDouble() }.getOrNull()
        if (d == null) return v.toString()
        return if (d == d.toLong().toDouble()) d.toLong().toString() else String.format("%.1f", d)
    }

    data class Usage(val chars: Int, val cost: Double, val whenText: String, val keyName: String)

    fun usageList(account: Config.TtsAccount, outError: (String) -> Unit): Pair<String, List<Usage>>? {
        val key = SecretStore.get(SecretStore.ttsAccountKey(account.id)).trim()
        if (key.isEmpty()) {
            outError("账号「" + account.name + "」未填写 API Key")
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
            val head = account.name + "：共 " + sum?.optInt("request_count", 0) + " 次，消耗 " +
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
            if (url.startsWith(SESSION_BASE)) {
                conn.setRequestProperty("User-Agent", WEB_UA)
                conn.setRequestProperty("Origin", SESSION_BASE)
                conn.setRequestProperty("Referer", SESSION_BASE + "/app/home")
            }
            conn.outputStream.use { it.write("{}".toByteArray()) }
            val code = conn.responseCode
            val body = readText(if (code == 200) conn.inputStream else conn.errorStream)
            Logger.i("Voice", "会话请求 $url -> $code")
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

    /**
     * 云端返回的 wav 在最后一帧仍是满音量就被切断，听着像末尾半句被吃掉。
     * 统一给尾部补 30ms 淡出与 300ms 静音，同时重算 RIFF 与 data 长度。
     */
    private fun tailPadded(wav: ByteArray): ByteArray {
        if (wav.size < 64) return wav
        if (String(wav, 0, 4, Charsets.US_ASCII) != "RIFF") return wav
        var p = 12
        var channels = 1
        var sampleRate = 24000
        var bits = 16
        var dataOff = -1
        var dataLen = 0
        while (p + 8 <= wav.size) {
            val id = String(wav, p, 4, Charsets.US_ASCII)
            val size = le32(wav, p + 4)
            if (id == "fmt " && p + 24 <= wav.size) {
                channels = le16(wav, p + 10).coerceAtLeast(1)
                sampleRate = le32(wav, p + 12).coerceAtLeast(8000)
                bits = le16(wav, p + 22)
            } else if (id == "data") {
                dataOff = p + 8
                dataLen = minOf(size, wav.size - dataOff)
                break
            }
            if (size < 0) return wav
            p += 8 + size + (size and 1)
        }
        if (dataOff < 0 || bits != 16 || channels > 2) return wav
        val frameBytes = channels * 2
        val frames = dataLen / frameBytes
        if (frames <= 0) return wav
        val fadeFrames = minOf((sampleRate * 0.03f).toInt(), frames).coerceAtLeast(1)
        val padFrames = (sampleRate * 0.30f).toInt()
        val total = frames + padFrames
        val out = ByteArray(dataOff + total * frameBytes)
        System.arraycopy(wav, 0, out, 0, dataOff)
        var o = dataOff
        for (i in 0 until frames) {
            val src = dataOff + i * frameBytes
            val gain = if (i >= frames - fadeFrames) {
                (frames - i).toFloat() / fadeFrames
            } else 1f
            for (c in 0 until channels) {
                val raw = le16(wav, src + c * 2)
                // le16 读出来是无符号的，PCM16 必须转回有符号，否则负半波会变满幅正向
                val v = if (raw >= 32768) raw - 65536 else raw
                var s = (v * gain).toInt()
                if (s > 32767) s = 32767
                if (s < -32768) s = -32768
                out[o] = (s and 0xff).toByte()
                out[o + 1] = ((s shr 8) and 0xff).toByte()
                o += 2
            }
        }
        writeLe32(out, 4, out.size - 8)
        writeLe32(out, dataOff - 4, total * frameBytes)
        return out
    }

    private fun le16(b: ByteArray, off: Int): Int =
        if (off + 1 >= b.size) 0 else (b[off].toInt() and 0xff) or ((b[off + 1].toInt() and 0xff) shl 8)

    private fun le32(b: ByteArray, off: Int): Int =
        if (off + 3 >= b.size) 0
        else (b[off].toInt() and 0xff) or
            ((b[off + 1].toInt() and 0xff) shl 8) or
            ((b[off + 2].toInt() and 0xff) shl 16) or
            ((b[off + 3].toInt() and 0xff) shl 24)

    private fun writeLe32(b: ByteArray, off: Int, v: Int) {
        if (off + 3 >= b.size) return
        b[off] = (v and 0xff).toByte()
        b[off + 1] = ((v shr 8) and 0xff).toByte()
        b[off + 2] = ((v shr 16) and 0xff).toByte()
        b[off + 3] = ((v shr 24) and 0xff).toByte()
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
