package com.ajx.botforge.ai.tool

import com.ajx.botforge.data.AuditStore
import com.ajx.botforge.data.Logger
import com.ajx.botforge.ui.text.Txt
import org.json.JSONObject

internal object AuditCore {

    fun decision(
        permission: ToolPermission,
        granted: Boolean,
        denied: Boolean,
        success: Boolean?,
    ): AuditStore.Decision = when {
        permission == ToolPermission.DENY -> AuditStore.Decision.BLOCKED
        permission != ToolPermission.ASK -> if (success == true) {
            AuditStore.Decision.ALLOW
        } else {
            AuditStore.Decision.ALLOW_FAILED
        }
        !granted && denied -> AuditStore.Decision.ASK_DENY
        !granted -> AuditStore.Decision.ASK_PENDING
        else -> AuditStore.Decision.ASK_OK
    }

    fun build(
        ctx: AuditContext,
        packageId: String?,
        toolName: String,
        argsDigest: String,
        decision: AuditStore.Decision,
        exitCode: Int?,
        durationMs: Long,
        error: String?,
    ): AuditStore.AuditRecord = AuditStore.AuditRecord(
        timestamp = System.currentTimeMillis(),
        botId = ctx.botId,
        scene = ctx.scene,
        userOpenId = ctx.userOpenId,
        packageId = packageId,
        toolOrCmd = toolName,
        argsDigest = argsDigest,
        decision = decision,
        exitCode = exitCode,
        durationMs = durationMs,
        error = error
    )

    fun failureReason(out: ToolResult): String? =
        out.error?.takeIf { it.isNotBlank() }
            ?: if (out.success) null else Txt.AUDIT_FAIL_NO_REASON

    fun guarded(toolName: String, block: () -> ToolResult): ToolResult =
        try {
            block()
        } catch (e: Throwable) {
            val reason = e.javaClass.simpleName + ": " +
                (e.message ?: Txt.AUDIT_NO_EXCEPTION_DETAIL)
            runCatching { Logger.w("ToolExec", "工具 $toolName 抛异常: $reason") }
            ToolResult.fail(reason)
        }
}

object ToolExecutor {

    fun summaryOf(rawArgs: String): String = ToolGate.summary(rawArgs)

    fun rejectArgs(
        ctx: AuditContext,
        tool: Tool,
        rawArgs: String,
        gate: ArgsValidator.Gate,
    ): ToolResult = ToolGate.block(ctx, tool, rawArgs, gate)

    fun execute(ctx: AuditContext, tool: Tool, args: JSONObject): ToolResult {
        val hit = PackageRegistry.findTool(tool.name)
        return runAudited(
            ctx = ctx,
            toolName = tool.name,
            packageId = hit?.first?.id ?: tool.packageId,
            label = hit?.first?.displayName ?: tool.name,
            note = hit?.second?.note.orEmpty(),
            permission = if (hit == null) {
                ToolPermission.ALLOW
            } else {
                PackageRegistry.permissionOf(hit.first, hit.second)
            },
            argsDigest = AuditStore.digestArgs(args.toString()),
            emit = ::record,
            block = { AuditCore.guarded(tool.name) { tool.run(ctx, args) } }
        )
    }

    private fun logPending(label: String, toolName: String, code: String) {
        runCatching {
            Logger.w("ToolExec", "ASK 待确认，已发码: $label / $toolName code=$code")
        }
    }

    fun reject(ctx: AuditContext, toolName: String, args: JSONObject): ToolResult? {
        val hit = PackageRegistry.findTool(toolName) ?: return null
        val enabled = PackageRegistry.isEnabled(hit.first)
        val denied = PackageRegistry.permissionOf(hit.first, hit.second) == ToolPermission.DENY
        if (enabled && !denied) return null
        val reason = if (denied) {
            Txt.AUDIT_ERROR_DENIED
        } else {
            String.format(Txt.AUDIT_ERROR_PACKAGE_OFF_FMT, hit.first.displayName)
        }
        val started = System.currentTimeMillis()
        record(
            AuditCore.build(
                ctx = ctx,
                packageId = hit.first.id,
                toolName = hit.second.tool.name,
                argsDigest = AuditStore.digestArgs(args.toString()),
                decision = AuditStore.Decision.BLOCKED,
                exitCode = null,
                durationMs = System.currentTimeMillis() - started,
                error = reason
            )
        )
        return ToolResult.fail(reason)
    }

    private fun record(rec: AuditStore.AuditRecord) {
        AuditStore.record(rec)
    }

    internal fun runAudited(
        ctx: AuditContext,
        toolName: String,
        packageId: String?,
        label: String,
        note: String,
        permission: ToolPermission,
        argsDigest: String,
        emit: (AuditStore.AuditRecord) -> Unit,
        block: () -> ToolResult,
    ): ToolResult {
        val started = System.currentTimeMillis()
        if (permission == ToolPermission.DENY) {
            emit(
                AuditCore.build(
                    ctx = ctx,
                    packageId = packageId,
                    toolName = toolName,
                    argsDigest = argsDigest,
                    decision = AuditCore.decision(permission, false, false, null),
                    exitCode = null,
                    durationMs = System.currentTimeMillis() - started,
                    error = Txt.AUDIT_ERROR_DENIED
                )
            )
            return ToolResult.fail(Txt.AUDIT_ERROR_DENIED)
        }
        if (permission == ToolPermission.ASK && packageId != null &&
            !AskGate.isGranted(packageId, toolName)
        ) {
            val code = AskGate.request(packageId, toolName, argsDigest)
            val denied = AskGate.wasDenied(packageId, toolName)
            logPending(label, toolName, code)
            emit(
                AuditCore.build(
                    ctx = ctx,
                    packageId = packageId,
                    toolName = toolName,
                    argsDigest = argsDigest,
                    decision = AuditCore.decision(permission, false, denied, null),
                    exitCode = null,
                    durationMs = System.currentTimeMillis() - started,
                    error = if (denied) {
                        Txt.AUDIT_ERROR_ASK_DENIED
                    } else {
                        Txt.AUDIT_ERROR_ASK_PENDING
                    }
                )
            )
            return pending(label, toolName, note, code, denied)
        }
        val out = block()
        emit(
            AuditCore.build(
                ctx = ctx,
                packageId = packageId,
                toolName = toolName,
                argsDigest = argsDigest,
                decision = AuditCore.decision(permission, true, false, out.success),
                exitCode = out.exitCode,
                durationMs = System.currentTimeMillis() - started,
                error = AuditCore.failureReason(out)
            )
        )
        return out
    }

    private fun pending(
        label: String,
        toolName: String,
        note: String,
        code: String,
        denied: Boolean,
    ): ToolResult {
        val head = if (denied) {
            "用户刚才已经拒绝过工具「$toolName」。本次没有执行，并已生成新的确认码。"
        } else {
            "工具「$toolName」需要用户确认后才能执行。本次没有执行。"
        }
        val seconds = AskGate.TTL_MS / 1000L
        return ToolResult.fail(
            head,
            buildString {
                append("确认码：$code\n")
                append("有效期：$seconds 秒（过期作废，需重新发起调用才能拿到新码）\n")
                append("接下来只能做一件事：把这个确认码告诉用户，请用户发送「/确认 $code」；")
                append("如果用户不想执行，请用户发送「/拒绝 $code」。\n")
                append("用户确认后，再调用一次本工具即可真实执行，参数请保持一致。\n")
                append("在用户回复之前，不要重复调用本工具，不要更换参数反复重试，也不要声称已经完成。\n")
                append("工具属于「$label」包。")
                if (note.isNotBlank()) {
                    append("这个工具会做的事：$note")
                }
            }
        )
    }
}