package com.ajx.botforge.ai

import java.net.URL

/**
 * API 端点补全，对齐 Operit2 的 EndpointCompleter：
 * - 路径为空（https://api.example.com）→ 补 /v1/chat/completions
 * - 路径以 /v1 结尾 → 只补 /chat/completions
 * - 其它路径原样使用，不再二次拼接
 * - 末尾 # 表示禁用补全，原样使用
 */
object EndpointCompleter {

    fun chatCompletions(endpoint: String): String {
        val raw = endpoint.trim()
        if (raw.endsWith("#")) return raw.removeSuffix("#")
        val noSlash = raw.removeSuffix("/")
        val path = runCatching { URL(raw).path.removeSuffix("/") }.getOrNull() ?: return raw
        if (path.isEmpty()) return "$noSlash/v1/chat/completions"
        if (path.endsWith("/v1", ignoreCase = true)) return "$noSlash/chat/completions"
        return raw
    }

    fun messages(endpoint: String): String {
        val raw = endpoint.trim()
        if (raw.endsWith("#")) return raw.removeSuffix("#")
        val noSlash = raw.removeSuffix("/")
        val path = runCatching { URL(raw).path.removeSuffix("/") }.getOrNull() ?: return raw
        if (path.isEmpty()) return "$noSlash/v1/messages"
        // DeepSeek 的 anthropic 兼容入口是 https://api.deepseek.com/anthropic/v1/messages
        if (path.endsWith("/anthropic", ignoreCase = true)) return "$noSlash/v1/messages"
        if (path.endsWith("/v1", ignoreCase = true)) return "$noSlash/messages"
        return raw
    }
}
