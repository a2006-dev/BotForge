package com.ajx.botforge.ai

import java.net.URL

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

        if (path.endsWith("/anthropic", ignoreCase = true)) return "$noSlash/v1/messages"
        if (path.endsWith("/v1", ignoreCase = true)) return "$noSlash/messages"
        return raw
    }
}
