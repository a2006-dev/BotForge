package com.ajx.botforge.tools
data class ToolManifest(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val entry: String = "run.sh",
    val author: String = "",
    val homepage: String = "",
    val license: String = "",
    val api: Int = 1,
    val params: List<ToolParam> = emptyList(),
    val timeoutSec: Int = 60,
    val risky: Boolean = false
)
data class ToolParam(
    val name: String,
    val label: String,
    val type: String = "text",
    val default: String = "",
    val required: Boolean = false,
    val hint: String = "",
    val options: List<String> = emptyList()
)
data class ToolResult(
    val ok: Boolean,
    val output: String,
    val exitCode: Int = 0,
    val durationMs: Long = 0,
    val error: String? = null
)
