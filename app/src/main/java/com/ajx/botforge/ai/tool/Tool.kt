package com.ajx.botforge.ai.tool

import org.json.JSONArray
import org.json.JSONObject

interface Tool {
    val name: String
    val description: String
    val parameters: JSONObject
    val packageId: String? get() = null
    fun run(ctx: AuditContext, args: JSONObject): ToolResult
}

data class ToolResult(
    val success: Boolean,
    val content: String,
    val error: String? = null,
    val exitCode: Int? = null,
) {
    fun forModel(): String = if (success) {
        content
    } else {
        val e = error?.takeIf { it.isNotBlank() } ?: "未提供原因"
        "【执行失败】$e\n${content.takeIf { it.isNotBlank() } ?: ""}".trim()
    }

    companion object {
        fun ok(content: String, exitCode: Int? = null) = ToolResult(true, content, null, exitCode)

        fun fail(error: String, content: String = "", exitCode: Int? = null) =
            ToolResult(false, content, error, exitCode)
    }
}

fun Tool.toOpenAiSchema(): JSONObject = JSONObject()
    .put("type", "function")
    .put(
        "function",
        JSONObject()
            .put("name", name)
            .put("description", description)
            .put("parameters", parameters)
    )

fun Tool.toAnthropicSchema(): JSONObject = JSONObject()
    .put("name", name)
    .put("description", description)
    .put("input_schema", parameters)

fun noParams(): JSONObject = JSONObject()
    .put("type", "object")
    .put("properties", JSONObject())
    .put("required", JSONArray())
