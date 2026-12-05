package com.ajx.botforge.data

import org.json.JSONObject

object AiFail {

    data class Fail(
        val at: Long,
        val code: Int,
        val url: String,
        val model: String,
        val body: String
    ) {
        fun shortBody(limit: Int = 400): String {
            val one = body.replace("\r", " ").replace("\n", " ").trim()
            return if (one.length > limit) one.take(limit) + "…" else one
        }

        fun reason(): String {
            val one = shortBody()
            if (one.isBlank()) return "HTTP $code（响应体为空）"
            val msg = runCatching { JSONObject(one).optJSONObject("error")?.optString("message") }.getOrNull()
            return if (!msg.isNullOrBlank()) "HTTP $code：$msg" else "HTTP $code：$one"
        }
    }

    @Volatile
    var last: Fail? = null
        private set

    @Volatile
    var lastAnyModel: Fail? = null
        private set

    fun record(code: Int, url: String, model: String, body: String) {
        val f = Fail(System.currentTimeMillis(), code, url, model, body)
        last = f
        lastAnyModel = f
    }

    fun clear() {
        last = null
    }
}
