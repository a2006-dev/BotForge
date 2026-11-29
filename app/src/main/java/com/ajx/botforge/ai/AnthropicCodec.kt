package com.ajx.botforge.ai
object AnthropicCodec {
    const val STOP_TOOL_USE = "tool_use"
    const val DEFAULT_IMAGE_USER_TEXT = "看看这几张图，说说你的想法。"
    const val DEFAULT_MEDIA_TYPE = "image/jpeg"
    private const val BASE64_MARK = "base64,"
    data class ToolSpec(
        val name: String,
        val description: String,
        val inputSchema: Map<String, Any?>
    )
    data class Base64Image(val mediaType: String, val data: String)
    data class HistoryTurn(val role: String, val content: String)
    data class ToolUseBlock(
        val id: String,
        val name: String,
        val input: Map<String, Any?>,
        val inputIsObject: Boolean = true
    )
    data class ToolResultBlock(
        val toolUseId: String,
        val content: String,
        val isError: Boolean = false
    )
    data class Reply(
        val id: String,
        val model: String,
        val stopReason: String,
        val texts: List<String>,
        val toolUses: List<ToolUseBlock>,
        val unknownTypes: List<String>
    ) {
        val text: String get() = texts.joinToString("")
        val isToolUse: Boolean get() = stopReason == STOP_TOOL_USE
        val isEmpty: Boolean get() = text.isBlank() && toolUses.isEmpty()
    }

    fun toolSchema(spec: ToolSpec): Map<String, Any?> = linkedMapOf(
        "name" to spec.name,
        "description" to spec.description,
        "input_schema" to spec.inputSchema
    )
    fun toolChoiceAuto(): Map<String, Any?> = linkedMapOf("type" to "auto")
    fun imageBlock(img: Base64Image): Map<String, Any?> = linkedMapOf(
        "type" to "image",
        "source" to linkedMapOf(
            "type" to "base64",
            "media_type" to img.mediaType,
            "data" to img.data
        )
    )
    fun imageFromDataUrl(dataUrl: String): Base64Image? {
        val idx = dataUrl.indexOf(BASE64_MARK)
        if (idx < 0) return null
        val data = dataUrl.substring(idx + BASE64_MARK.length).trim()
        if (data.isEmpty()) return null
        val head = dataUrl.substring(0, idx)
        val mediaType = head.removePrefix("data:").substringBefore(';').trim()
        return Base64Image(mediaType.ifBlank { DEFAULT_MEDIA_TYPE }, data)
    }
    fun buildRequestBody(
        model: String,
        system: String,
        history: List<HistoryTurn>,
        user: String,
        temperature: Double,
        maxTokens: Int,
        images: List<Base64Image> = emptyList(),
        tools: List<ToolSpec> = emptyList(),
        toolChoice: String? = "auto"
    ): Map<String, Any?> {
        val msgs = ArrayList<Any?>()
        history.forEach { turn ->
            msgs.add(
                linkedMapOf<String, Any?>(
                    "role" to if (turn.role == "assistant") "assistant" else "user",
                    "content" to turn.content
                )
            )
        }
        val text = if (user.isBlank() && images.isNotEmpty()) DEFAULT_IMAGE_USER_TEXT else user
        val blocks = ArrayList<Any?>()
        blocks.add(linkedMapOf<String, Any?>("type" to "text", "text" to text))
        images.forEach { blocks.add(imageBlock(it)) }
        msgs.add(linkedMapOf<String, Any?>("role" to "user", "content" to blocks))
        val body = linkedMapOf<String, Any?>(
            "model" to model,
            "max_tokens" to maxTokens,
            "temperature" to temperature,
            "messages" to msgs
        )
        if (system.isNotBlank()) body["system"] = system
        if (tools.isNotEmpty()) {
            body["tools"] = tools.map { toolSchema(it) }
            toolChoice?.takeIf { it.isNotBlank() }?.let { body["tool_choice"] = linkedMapOf("type" to it) }
        }
        return body
    }
    fun assistantTurn(uses: List<ToolUseBlock>, text: String = ""): Map<String, Any?> {
        val blocks = ArrayList<Any?>()
        if (text.isNotBlank()) blocks.add(linkedMapOf<String, Any?>("type" to "text", "text" to text))
        uses.forEach { use ->
            blocks.add(
                linkedMapOf<String, Any?>(
                    "type" to "tool_use",
                    "id" to use.id,
                    "name" to use.name,
                    "input" to use.input
                )
            )
        }
        return linkedMapOf("role" to "assistant", "content" to blocks)
    }
    fun toolResultTurn(results: List<ToolResultBlock>): Map<String, Any?> {
        val blocks = ArrayList<Any?>()
        results.forEach { r ->
            val block = linkedMapOf<String, Any?>(
                "type" to "tool_result",
                "tool_use_id" to r.toolUseId,
                "content" to r.content
            )
            if (r.isError) block["is_error"] = true
            blocks.add(block)
        }
        return linkedMapOf("role" to "user", "content" to blocks)
    }

    fun parseResponse(json: Map<String, Any?>?): Reply? {
        if (json == null) return null
        val texts = ArrayList<String>()
        val uses = ArrayList<ToolUseBlock>()
        val unknown = ArrayList<String>()
        when (val content = json["content"]) {
            null -> Unit
            is String -> if (content.isNotEmpty()) texts.add(content)
            is List<*> -> content.forEach { item ->
                val block = item as? Map<*, *> ?: return@forEach
                when (val type = block["type"] as? String) {
                    "text" -> (block["text"] as? String)?.let { texts.add(it) }
                    "tool_use" -> {
                        val raw = block["input"]
                        val obj = raw as? Map<*, *>
                        val input = LinkedHashMap<String, Any?>()
                        obj?.forEach { (k, v) -> input[k.toString()] = v }
                        uses.add(
                            ToolUseBlock(
                                id = block["id"] as? String ?: "",
                                name = block["name"] as? String ?: "",
                                input = input,
                                inputIsObject = obj != null
                            )
                        )
                    }
                    else -> if (type != null) unknown.add(type)
                }
            }
            else -> Unit
        }
        return Reply(
            id = json["id"] as? String ?: "",
            model = json["model"] as? String ?: "",
            stopReason = json["stop_reason"] as? String ?: "",
            texts = texts,
            toolUses = uses,
            unknownTypes = unknown
        )
    }
}
