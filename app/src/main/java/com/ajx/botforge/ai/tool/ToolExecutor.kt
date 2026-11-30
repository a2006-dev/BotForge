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

    fun execute(
        ctx: AuditContext,
        tool: Tool,
        args: JSONObject,
        onAskPending: ((AskGate.Pending) -> Unit)? = null,
    ): ToolResult {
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
            block = { tool.run(ctx, args) },
            onAskPending = onAskPending
        )
    }

    private fun logPending(label: String, toolName: String, code: String) {
        runCatching {
            Logger.w("ToolExec", Txt.ASK_PENDING_SENT + ": " + label + " / " + toolName + " code=" + code)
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
        onAskPending: ((AskGate.Pending) -> Unit)? = null,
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
            val pendingInfo = AskGate.pending(code)
            logPending(label, toolName, code)
            if (pendingInfo != null) {
                runCatching { onAskPending?.invoke(pendingInfo) }
            }
            when (AskGate.awaitDecision(code)) {
                AskGate.Decision.GRANTED -> {
                    val out = AuditCore.guarded(toolName) { block() }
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
                AskGate.Decision.DENIED -> {
                    emit(
                        AuditCore.build(
                            ctx = ctx,
                            packageId = packageId,
                            toolName = toolName,
                            argsDigest = argsDigest,
                            decision = AuditCore.decision(permission, false, true, null),
                            exitCode = null,
                            durationMs = System.currentTimeMillis() - started,
                            error = Txt.AUDIT_ERROR_ASK_DENIED
                        )
                    )
                    return ToolResult.fail(Txt.AUDIT_ERROR_ASK_DENIED)
                }
                AskGate.Decision.TIMEOUT -> {
                    emit(
                        AuditCore.build(
                            ctx = ctx,
                            packageId = packageId,
                            toolName = toolName,
                            argsDigest = argsDigest,
                            decision = AuditCore.decision(permission, false, false, null),
                            exitCode = null,
                            durationMs = System.currentTimeMillis() - started,
                            error = Txt.AUDIT_ERROR_ASK_TIMEOUT
                        )
                    )
                    return ToolResult.fail(Txt.AUDIT_ERROR_ASK_TIMEOUT)
                }
            }
        }
        val out = AuditCore.guarded(toolName) { block() }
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

}