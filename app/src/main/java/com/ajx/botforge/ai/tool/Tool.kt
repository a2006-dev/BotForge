package com.ajx.botforge.ai.tool
import org.json.JSONArray
import org.json.JSONObject
interface Tool {
    val name: String
    val description: String
    val parameters: JSONObject
    val packageId: String? get() = null
    val auditsItself: Boolean get() = false
    fun run(args: JSONObject): ToolResult = ToolResult.ok(legacyRun(args))
    fun legacyRun(args: JSONObject): String =
        throw UnsupportedOperationException("$name 未实现 run()")
}
data class ToolResult(
    val success: Boolean,
    val content: String,
    val error: String? = null,
) {
    fun forModel(): String = if (success) {
        content
    } else {
        val e = error?.takeIf { it.isNotBlank() } ?: "未提供原因"
        "【执行失败】$e\n${content.takeIf { it.isNotBlank() } ?: ""}".trim()
    }
    companion object {
        fun ok(content: String) = ToolResult(true, content)
        fun fail(error: String, content: String = "") = ToolResult(false, content, error)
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
