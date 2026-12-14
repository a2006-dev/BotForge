package com.ajx.botforge.qq

import com.ajx.botforge.data.Logger
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

object QqApi {
    private const val TOKEN_URL = "https://bots.qq.com/app/getAppAccessToken"
    private const val BASE = "https://api.sgroup.qq.com"

    private const val CONNECT_TIMEOUT = 10_000

    class Session(val appId: String, val appSecret: String) {
        @Volatile var token: String = ""
        @Volatile var expiresAt: Long = 0

        fun describe(): String = "appId=$appId"
    }

    fun token(s: Session, force: Boolean = false): String {
        if (!force && s.token.isNotEmpty() && System.currentTimeMillis() < s.expiresAt - 60_000) {
            return s.token
        }
        val body = JSONObject().apply {
            put("appId", s.appId)
            put("clientSecret", s.appSecret)
        }.toString()

        val resp = httpJson(TOKEN_URL, "POST", null, body, readTimeout = 15_000, retry = 1)
            ?: throw IllegalStateException("获取 token 失败：空响应")
        val j = JSONObject(resp)
        if (!j.has("access_token")) {
            throw IllegalStateException("获取 token 失败：${resp.take(200)}")
        }
        s.token = j.getString("access_token")
        val exp = j.optInt("expires_in", 7200)
        s.expiresAt = System.currentTimeMillis() + exp * 1000L
        Logger.i("Api", "AccessToken 已刷新（${s.describe()}），有效期 ${exp}s")
        return s.token
    }

    fun gateway(s: Session): String {
        val resp = httpGet("$BASE/gateway", s, readTimeout = 10_000, retry = 1)
        val url = resp?.let { runCatching { JSONObject(it).optString("url") }.getOrDefault("") } ?: ""
        return url.ifEmpty { "wss://api.sgroup.qq.com/websocket" }
    }

    fun sendGroup(
        s: Session,
        groupOpenId: String,
        content: String,
        msgId: String? = null,
        seq: Int = 1,
        quoteId: String? = null
    ): Boolean {
        val body = JSONObject().apply {
            put("content", content)
            put("msg_type", 0)
            if (msgId != null) {
                put("msg_id", msgId)
                put("msg_seq", seq)
            }
            // 引用回复：把被引用的那条消息挂到 message_reference 上。
            // ignore_message_reference_error 让原消息被撤回/过期时退化成普通回复，而不是整条发不出去。
            if (quoteId != null) {
                put("message_reference", JSONObject().apply {
                    put("message_id", quoteId)
                    put("ignore_message_reference_error", true)
                })
            }
        }.toString()

        val resp = httpJson(
            "$BASE/v2/groups/$groupOpenId/messages", "POST", s, body,
            readTimeout = 20_000, retry = 0
        ) ?: return false
        val ok = resp.contains("\"id\"")
        if (!ok) Logger.w("Api", "群消息发送失败：${resp.take(240)}")
        return ok
    }

    fun sendC2C(
        s: Session,
        userOpenId: String,
        content: String,
        msgId: String? = null,
        seq: Int = 1
    ): Boolean {
        val body = JSONObject().apply {
            put("content", content)
            put("msg_type", 0)
            if (msgId != null) {
                put("msg_id", msgId)
                put("msg_seq", seq)
            }
        }.toString()
        val resp = httpJson(
            "$BASE/v2/users/$userOpenId/messages", "POST", s, body,
            readTimeout = 20_000, retry = 0
        ) ?: return false
        val ok = resp.contains("\"id\"")
        if (!ok) Logger.w("Api", "私聊发送失败：${resp.take(240)}")
        return ok
    }

    private val botSessions = java.util.concurrent.ConcurrentHashMap<String, Session>()

    private fun sessionOf(bot: com.ajx.botforge.data.Config.Bot): Session =
        botSessions.getOrPut(bot.id) { Session(bot.appId, bot.appSecret) }

    fun sendGroup(bot: com.ajx.botforge.data.Config.Bot, groupOpenId: String, content: String): Boolean =
        sendGroup(sessionOf(bot), groupOpenId, content)

    fun sendGroup(
        bot: com.ajx.botforge.data.Config.Bot,
        groupOpenId: String,
        content: String,
        msgId: String?,
        seq: Int,
        quoteId: String? = null
    ): Boolean = sendGroup(sessionOf(bot), groupOpenId, content, msgId, seq, quoteId)

    fun sendC2C(bot: com.ajx.botforge.data.Config.Bot, userOpenId: String, content: String): Boolean =
        sendC2C(sessionOf(bot), userOpenId, content)

    fun sendC2C(
        bot: com.ajx.botforge.data.Config.Bot,
        userOpenId: String,
        content: String,
        msgId: String?,
        seq: Int
    ): Boolean = sendC2C(sessionOf(bot), userOpenId, content, msgId, seq)

    private fun httpGet(
        url: String,
        s: Session,
        readTimeout: Int,
        retry: Int
    ): String? = request(url, "GET", s, null, readTimeout, retry)

    private fun httpJson(
        url: String,
        method: String,
        s: Session?,
        body: String?,
        readTimeout: Int,
        retry: Int
    ): String? = request(url, method, s, body, readTimeout, retry)

    private class Raw(val code: Int, val text: String)

    private fun request(
        url: String,
        method: String,
        s: Session?,
        body: String?,
        readTimeout: Int,
        retry: Int
    ): String? = requestRaw(url, method, s, body, readTimeout, retry)?.text

    private fun requestRaw(
        url: String,
        method: String,
        s: Session?,
        body: String?,
        readTimeout: Int,
        retry: Int
    ): Raw? {
        var attempt = 0
        var tokenRefreshed = false

        while (true) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = method

                    connectTimeout = CONNECT_TIMEOUT
                    this.readTimeout = readTimeout
                    setRequestProperty("Content-Type", "application/json")
                    if (s != null) {
                        setRequestProperty("Authorization", "QQBot " + token(s))
                        setRequestProperty("X-Union-Appid", s.appId)
                    }
                    if (body != null) doOutput = true
                }
                if (body != null) {
                    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""

                if (code == 401 && s != null && !tokenRefreshed && retry > 0) {
                    tokenRefreshed = true
                    Logger.w("Api", "401 token 失效，强制刷新后重试")
                    runCatching { token(s, force = true) }
                    attempt++
                    continue
                }

                if (code !in 200..299) {
                    Logger.w(
                        "Api",
                        "$method ${url.substringAfter("sgroup.qq.com")} -> $code ${text.take(200)}"
                    )

                    if (code >= 500 && attempt < retry) {
                        attempt++
                        sleepBackoff(attempt)
                        continue
                    }
                }
                return Raw(code, text)
            } catch (e: Exception) {
                val kind = when (e) {
                    is java.net.SocketTimeoutException -> "读超时"
                    is java.net.ConnectException -> "建连失败"
                    is java.net.UnknownHostException -> "DNS 失败"
                    is javax.net.ssl.SSLException -> "TLS 失败"
                    is java.io.IOException -> "IO 异常"
                    else -> e.javaClass.simpleName
                }
                Logger.e("Api", "请求异常[$kind] ${url.takeLast(50)}: ${e.message}")

                if (attempt < retry) {
                    attempt++
                    sleepBackoff(attempt)
                    continue
                }
                return null
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
    }

    private fun sleepBackoff(attempt: Int) {
        runCatching { Thread.sleep(500L * attempt) }
    }

    private const val MSG_TYPE_MEDIA = 7

    private const val MSG_TYPE_MARKDOWN = 2

    private const val UPLOAD_TIMEOUT = 60_000

    private fun filesUrl(scene: String, targetOpenId: String): String? = when (scene.lowercase()) {
        "group", "groups" -> "$BASE/v2/groups/$targetOpenId/files"
        "c2c", "user", "users", "friend" -> "$BASE/v2/users/$targetOpenId/files"
        else -> null
    }

    private fun messagesUrl(scene: String, targetOpenId: String): String? = when (scene.lowercase()) {
        "group", "groups" -> "$BASE/v2/groups/$targetOpenId/messages"
        "c2c", "user", "users", "friend" -> "$BASE/v2/users/$targetOpenId/messages"
        else -> null
    }

    fun uploadMedia(
        s: Session,
        scene: String,
        targetOpenId: String,
        fileType: FileType,
        fileName: String,
        bytes: ByteArray
    ): String? {
        val url = filesUrl(scene, targetOpenId)
        if (url == null) {
            Logger.w("Api", "uploadMedia: 未知场景 $scene")
            return null
        }

        val reason = MediaUpload.checkSize(fileType, bytes.size.toLong())
        if (reason != null) {
            Logger.w("Api", "uploadMedia 被本地预检拒绝：$reason")
            return null
        }

        val name = MediaUpload.sanitizeFileName(fileName)
        val body = JSONObject().apply {
            put("file_type", fileType.code)
            put("file_name", name)

            put("file_data", java.util.Base64.getEncoder().encodeToString(bytes))
        }.toString()

        val resp = httpJson(url, "POST", s, body, readTimeout = UPLOAD_TIMEOUT, retry = 1)
            ?: return null
        val j = runCatching { JSONObject(resp) }.getOrNull()
        if (j == null) {
            Logger.w("Api", "uploadMedia 响应不是 JSON: ${resp.take(200)}")
            return null
        }

        val uploadUrl = j.optString("upload_url")
        if (uploadUrl.isNotEmpty()) {
            val ok = putBinary(uploadUrl, MediaUpload.inferMime(name), bytes, UPLOAD_TIMEOUT, 1)
            if (!ok) {
                Logger.w("Api", "uploadMedia: PUT upload_url 失败")
                return null
            }
        }

        val fileInfo = j.optString("file_info")
        if (fileInfo.isNotEmpty()) return fileInfo
        val fileUuid = j.optString("file_uuid")
        if (fileUuid.isNotEmpty()) {
            Logger.w("Api", "uploadMedia 只拿到 file_uuid，发消息大概率失败")
            return fileUuid
        }
        Logger.w("Api", "uploadMedia 响应缺少 file_info / file_uuid: ${resp.take(200)}")
        return null
    }

    fun sendImage(
        bot: com.ajx.botforge.data.Config.Bot,
        scene: String,
        targetOpenId: String,
        fileName: String,
        bytes: ByteArray,
        msgId: String? = null,
        msgSeq: Int = 1
    ): Boolean = sendMedia(sessionOf(bot), scene, targetOpenId, FileType.IMAGE, fileName, bytes, msgId, msgSeq)

    fun sendFile(
        bot: com.ajx.botforge.data.Config.Bot,
        scene: String,
        targetOpenId: String,
        fileName: String,
        bytes: ByteArray,
        msgId: String? = null,
        msgSeq: Int = 1
    ): Boolean = sendMedia(sessionOf(bot), scene, targetOpenId, FileType.FILE, fileName, bytes, msgId, msgSeq)

    fun sendVoice(
        bot: com.ajx.botforge.data.Config.Bot,
        scene: String,
        targetOpenId: String,
        fileName: String,
        bytes: ByteArray,
        msgId: String? = null,
        msgSeq: Int = 1
    ): Boolean = sendMedia(sessionOf(bot), scene, targetOpenId, FileType.VOICE, fileName, bytes, msgId, msgSeq)

    private fun sendMedia(
        s: Session,
        scene: String,
        targetOpenId: String,
        fileType: FileType,
        fileName: String,
        bytes: ByteArray,
        msgId: String?,
        msgSeq: Int
    ): Boolean {
        val fileInfo = uploadMedia(s, scene, targetOpenId, fileType, fileName, bytes) ?: return false
        return sendMediaMessage(s, scene, targetOpenId, fileInfo, msgId, msgSeq)
    }

    private fun sendMediaMessage(
        s: Session,
        scene: String,
        targetOpenId: String,
        fileInfo: String,
        msgId: String?,
        msgSeq: Int
    ): Boolean {
        val url = messagesUrl(scene, targetOpenId)
        if (url == null) {
            Logger.w("Api", "富媒体消息：未知场景 $scene")
            return false
        }
        val body = JSONObject().apply {
            put("msg_type", MSG_TYPE_MEDIA)
            put("media", JSONObject().put("file_info", fileInfo))
            if (msgId != null) {
                put("msg_id", msgId)
                put("msg_seq", msgSeq)
            }
        }.toString()

        val resp = httpJson(url, "POST", s, body, readTimeout = 20_000, retry = 0) ?: return false
        val ok = resp.contains("\"id\"")
        if (!ok) Logger.w("Api", "富媒体消息发送失败：${resp.take(240)}")
        return ok
    }

    private fun putBinary(
        url: String,
        contentType: String,
        bytes: ByteArray,
        readTimeout: Int,
        retry: Int
    ): Boolean {
        var attempt = 0
        while (true) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "PUT"
                    connectTimeout = CONNECT_TIMEOUT
                    this.readTimeout = readTimeout
                    doOutput = true
                    setRequestProperty("Content-Type", contentType)

                    setFixedLengthStreamingMode(bytes.size)
                }
                conn.outputStream.use { it.write(bytes) }

                val code = conn.responseCode
                if (code in 200..299) return true
                val text = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                Logger.w("Api", "PUT upload_url -> $code ${text.take(200)}")
                if (code >= 500 && attempt < retry) {
                    attempt++
                    sleepBackoff(attempt)
                    continue
                }
                return false
            } catch (e: Exception) {
                Logger.e("Api", "PUT upload_url 异常：${e.message}")
                if (attempt < retry) {
                    attempt++
                    sleepBackoff(attempt)
                    continue
                }
                return false
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
    }

    fun askKeyboard(code: String): JSONObject {
        val confirm = JSONObject().apply {
            put("id", "ask_ok")
            put("render_data", JSONObject().apply {
                put("label", "✅ 确认执行")
                put("visited_label", "已确认")
                put("style", 1)
            })
            put("action", JSONObject().apply {
                put("type", 2)
                put("permission", JSONObject().put("type", 2))
                put("data", "/确认 $code")
                put("enter", true)
                put("unsupport_tips", "当前客户端不支持按钮，请直接回复 /确认 $code")
            })
        }
        val deny = JSONObject().apply {
            put("id", "ask_no")
            put("render_data", JSONObject().apply {
                put("label", "🚫 拒绝")
                put("visited_label", "已拒绝")
                put("style", 3)
            })
            put("action", JSONObject().apply {
                put("type", 2)
                put("permission", JSONObject().put("type", 2))
                put("data", "/拒绝 $code")
                put("enter", true)
                put("unsupport_tips", "当前客户端不支持按钮，请直接回复 /拒绝 $code")
            })
        }
        val row = JSONObject().put("buttons", JSONArray().put(confirm).put(deny))
        return JSONObject().put(
            "content",
            JSONObject().put("rows", JSONArray().put(row))
        )
    }

    fun sendAskCard(
        bot: com.ajx.botforge.data.Config.Bot,
        scene: String,
        targetOpenId: String,
        markdown: String,
        plain: String,
        code: String,
        msgId: String?,
        seq: Int
    ): Boolean {
        val s = sessionOf(bot)
        val kb = askKeyboard(code)
        if (sendRaw(s, scene, targetOpenId, MSG_TYPE_MARKDOWN, markdown, kb, msgId, seq)) return true
        Logger.w("Api", "markdown 卡片发送失败，退回纯文本 + 按钮")
        if (sendRaw(s, scene, targetOpenId, 0, plain, kb, msgId, seq + 1)) return true
        Logger.w("Api", "按钮卡片发送失败，退回纯文本")
        return sendRaw(s, scene, targetOpenId, 0, plain, null, msgId, seq + 2)
    }

    fun sendCard(
        bot: com.ajx.botforge.data.Config.Bot,
        scene: String,
        targetOpenId: String,
        msgType: Int,
        content: String,
        keyboard: JSONObject?,
        msgId: String?,
        seq: Int
    ): Boolean = sendRaw(sessionOf(bot), scene, targetOpenId, msgType, content, keyboard, msgId, seq)

    private fun sendRaw(
        s: Session,
        scene: String,
        targetOpenId: String,
        msgType: Int,
        content: String,
        keyboard: JSONObject?,
        msgId: String?,
        seq: Int
    ): Boolean {
        val url = messagesUrl(scene, targetOpenId)
        if (url == null) {
            Logger.w("Api", "卡片消息：未知场景 $scene")
            return false
        }
        val body = JSONObject().apply {
            if (msgType == MSG_TYPE_MARKDOWN) {
                put("msg_type", MSG_TYPE_MARKDOWN)
                put("markdown", JSONObject().put("content", content))
            } else {
                put("content", content)
                put("msg_type", 0)
            }
            if (keyboard != null) put("keyboard", keyboard)
            if (msgId != null) {
                put("msg_id", msgId)
                put("msg_seq", seq)
            }
        }.toString()
        val resp = httpJson(url, "POST", s, body, readTimeout = 20_000, retry = 0) ?: return false
        val ok = resp.contains("\"id\"")
        if (!ok) Logger.w("Api", "卡片消息发送失败：${resp.take(240)}")
        return ok
    }

    class CallResult(val ok: Boolean, val code: Int, val body: String) {
        fun describe(): String = if (ok) body else "HTTP $code ${body.take(180)}"
    }

    private const val MAX_MUTE_SECONDS = 2_592_000L

    private val RFC3339 =
        java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("Asia/Shanghai")
        }

    private fun rfc3339(ms: Long): String = RFC3339.format(java.util.Date(ms))

    private fun cleanIds(raw: List<String>): List<String> =
        raw.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().toList()

    private fun memberIds(raw: String): List<String> =
        cleanIds(raw.split(',', '，', ' ', '\n'))

    private fun apiCall(
        bot: com.ajx.botforge.data.Config.Bot,
        method: String,
        path: String,
        body: String? = null
    ): CallResult {
        val r = requestRaw("$BASE$path", method, sessionOf(bot), body, 20_000, 1)
            ?: return CallResult(false, 0, "网络不可用")
        val ok = r.code in 200..299
        if (!ok) Logger.w("Api", "$method $path -> ${r.code} ${r.text.take(160)}")
        return CallResult(ok, r.code, r.text)
    }

    /**
     * 拉取群成员列表。
     *
     * 官方这个接口会返回 username（用户昵称），是唯一能拿到「openid → 昵称」的途径。
     * 但它目前是内邀能力，非白名单机器人会收到 11253，此时返回失败原因而不是空列表，
     * 让调用方能明确告诉用户「拿不到昵称」而不是假装没有成员。
     */
    fun listGroupMembers(
        bot: com.ajx.botforge.data.Config.Bot,
        groupOpenId: String,
        cursor: String = ""
    ): MemberListResult {
        val path = "/v2/groups/$groupOpenId/members"
        val query = if (cursor.isEmpty()) "" else "?cursor=" + java.net.URLEncoder.encode(cursor, "UTF-8")
        val r = apiCall(bot, "GET", path + query, "")
        if (!r.ok) {
            val reason = if (r.code == 11253) {
                "QQ 未对这个机器人开放「获取群成员列表」接口（11253），拿不到昵称。"
            } else {
                r.describe()
            }
            return MemberListResult(false, emptyList(), "", reason)
        }
        val obj = runCatching { org.json.JSONObject(r.body) }.getOrNull()
            ?: return MemberListResult(false, emptyList(), "", "成员列表返回的不是合法 JSON")
        val arr = obj.optJSONArray("members") ?: org.json.JSONArray()
        val out = ArrayList<Pair<String, String>>(arr.length())
        for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            val oid = m.optString("member_openid").trim()
            if (oid.isEmpty()) continue
            out.add(oid to m.optString("username").trim())
        }
        return MemberListResult(true, out, obj.optString("next_cursor"), "")
    }

    data class MemberListResult(
        val ok: Boolean,
        val members: List<Pair<String, String>>,
        val nextCursor: String,
        val error: String
    )

    fun kickGroupMembers(
        bot: com.ajx.botforge.data.Config.Bot,
        groupOpenId: String,
        rawMembers: String
    ): CallResult {
        val ids = memberIds(rawMembers)
        if (ids.isEmpty()) return CallResult(false, 0, "成员 OpenID 为空")
        if (ids.size > 20) return CallResult(false, 0, "单次最多移出 20 人")
        val body = JSONObject().put("member_openids", JSONArray(ids)).toString()
        return apiCall(bot, "POST", "/v2/groups/$groupOpenId/batch_remove_members", body)
    }

    fun muteGroupMembers(
        bot: com.ajx.botforge.data.Config.Bot,
        groupOpenId: String,
        rawMembers: String,
        seconds: Long
    ): CallResult {
        val ids = memberIds(rawMembers)
        if (ids.isEmpty()) return CallResult(false, 0, "成员 OpenID 为空")
        if (ids.size > 10) return CallResult(false, 0, "单次最多禁言 10 人")
        val expire = rfc3339(System.currentTimeMillis() + seconds.coerceIn(1L, MAX_MUTE_SECONDS) * 1000L)
        val members = JSONArray()
        ids.forEach {
            members.put(
                JSONObject()
                    .put("op", "add")
                    .put("member_openid", it)
                    .put("mute_expire_at", expire)
            )
        }
        val body = JSONObject().put("members", members).toString()
        return apiCall(bot, "POST", "/v2/groups/$groupOpenId/restrict_chat_setting", body)
    }

    fun unmuteGroupMembers(
        bot: com.ajx.botforge.data.Config.Bot,
        groupOpenId: String,
        rawMembers: String
    ): CallResult {
        val ids = memberIds(rawMembers)
        if (ids.isEmpty()) return CallResult(false, 0, "成员 OpenID 为空")
        if (ids.size > 10) return CallResult(false, 0, "单次最多解除 10 人")
        val members = JSONArray()
        ids.forEach {
            members.put(JSONObject().put("op", "del").put("member_openid", it))
        }
        val body = JSONObject().put("members", members).toString()
        return apiCall(bot, "POST", "/v2/groups/$groupOpenId/restrict_chat_setting", body)
    }

    fun listJoinRequests(
        bot: com.ajx.botforge.data.Config.Bot,
        groupOpenId: String,
        cursor: String,
        limit: Int
    ): CallResult {
        val safeLimit = limit.coerceIn(1, 100)
        val query = StringBuilder("limit=").append(safeLimit)
        if (cursor.isNotEmpty()) query.append("&cursor=").append(java.net.URLEncoder.encode(cursor, "UTF-8"))
        return apiCall(bot, "GET", "/v2/groups/$groupOpenId/join_request_list?$query")
    }

    fun reviewJoinRequest(
        bot: com.ajx.botforge.data.Config.Bot,
        groupOpenId: String,
        memberOpenId: String,
        joinRequestId: String,
        approve: Boolean,
        rejectReason: String
    ): CallResult {
        if (memberOpenId.isEmpty()) return CallResult(false, 0, "申请人 OpenID 为空")
        if (joinRequestId.isEmpty()) return CallResult(false, 0, "审批单号为空")
        val body = JSONObject()
            .put("op", if (approve) "approve" else "decline")
            .put("join_request_id", joinRequestId)
        if (!approve && rejectReason.isNotEmpty()) body.put("reject_reason", rejectReason.take(64))
        return apiCall(
            bot,
            "POST",
            "/v2/groups/$groupOpenId/approval_join_request/$memberOpenId",
            body.toString()
        )
    }

    fun ackInteraction(
        s: Session,
        interactionId: String,
        code: Int = 0
    ): Boolean {
        if (interactionId.isEmpty()) return false
        val body = JSONObject().put("code", code).toString()
        val r = requestRaw("$BASE/interactions/$interactionId", "PUT", s, body, 10_000, 1)
            ?: return false
        if (r.code !in 200..299) {
            Logger.w("Api", "按钮交互 ACK 失败 ${r.code} ${r.text.take(160)}")
            return false
        }
        return true
    }

    fun recallGroupMessage(
        bot: com.ajx.botforge.data.Config.Bot,
        groupOpenId: String,
        messageId: String
    ): CallResult {
        if (messageId.isEmpty()) return CallResult(false, 0, "消息 id 为空")
        return apiCall(bot, "DELETE", "/v2/groups/$groupOpenId/messages/$messageId")
    }
}
