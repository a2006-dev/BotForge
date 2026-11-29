package com.ajx.botforge.ai.tool

import com.ajx.botforge.data.AuditStore
import com.ajx.botforge.data.Logger
import com.ajx.botforge.ui.text.Txt

object ToolGate {

    private const val SUMMARY_MAX = 200
    private const val MASK = "***"
    private val SECRET_FIELD = Regex(
        "(?i)(\"[^\"]*(?:key|token|secret|password|passwd)[^\"]*\"\\s*:\\s*\")([^\"]*)(\")"
    )

    fun summary(rawArgs: String): String {
        val masked = SECRET_FIELD.replace(rawArgs) { m ->
            m.groupValues[1] + MASK + m.groupValues[3]
        }
        val s = AuditStore.digestArgs(masked)
        return if (s.length <= SUMMARY_MAX) s else s.take(SUMMARY_MAX) + "…"
    }

    fun block(ctx: AuditContext, tool: Tool, rawArgs: String, gate: ArgsValidator.Gate): ToolResult {
        val summary = summary(rawArgs)
        val started = System.currentTimeMillis()
        val reason = if (gate is ArgsValidator.Gate.BadJson) {
            Txt.ARGS_JSON_INVALID
        } else {
            Txt.ARGS_SCHEMA_INVALID
        }
        val detail = when (gate) {
            is ArgsValidator.Gate.BadJson -> {
                Logger.w(
                    "ToolGate",
                    "工具 ${tool.name} 参数不是合法 JSON，本次未执行；原文摘要：$summary"
                )
                String.format(Txt.ARGS_BAD_JSON_FMT, gate.error) + reason + Txt.ARGS_JSON_RETRY_HINT
            }
            is ArgsValidator.Gate.Mismatch -> {
                val v = gate.violation
                Logger.w(
                    "ToolGate",
                    "工具 ${tool.name} 参数校验失败：${v.field} 要求 ${v.expected} " +
                        "实际 ${v.actual}；原文摘要：$summary"
                )
                Txt.ARGS_FIELD_FMT(v.field, v.expected, v.actual) + reason + Txt.ARGS_SCHEMA_RETRY_HINT
            }
            is ArgsValidator.Gate.Pass -> reason + Txt.ARGS_SCHEMA_RETRY_HINT
        }
        AuditStore.record(
            AuditStore.AuditRecord(
                timestamp = started,
                botId = ctx.botId,
                scene = ctx.scene,
                userOpenId = ctx.userOpenId,
                packageId = tool.packageId,
                toolOrCmd = tool.name,
                argsDigest = AuditStore.digestArgs(rawArgs),
                decision = AuditStore.Decision.BLOCKED,
                exitCode = null,
                durationMs = System.currentTimeMillis() - started,
                error = reason + " " + summary
            )
        )
        return ToolResult.fail(reason, detail)
    }
}