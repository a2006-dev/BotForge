package com.ajx.botforge.ai.tool
import com.ajx.botforge.data.AuditStore
import com.ajx.botforge.data.Logger
import com.ajx.botforge.ui.text.Txt
import org.json.JSONObject
object ToolExecutor {
    fun guard(pkg: ToolPackage, def: ToolDef): Tool = GuardedTool(pkg, def)
    private class GuardedTool(
        private val pkg: ToolPackage,
        private val def: ToolDef,
    ) : Tool {
        override val name: String get() = def.tool.name
        override val description: String get() = def.tool.description
        override val parameters: JSONObject get() = def.tool.parameters
        override val packageId: String get() = pkg.id
        override val auditsItself: Boolean get() = true
        override fun run(args: JSONObject): ToolResult {
            val digest = AuditStore.digestArgs(args.toString())
            return if (AskGate.isGranted(pkg.id, def.tool.name)) {
                runGranted(args, digest)
            } else {
                raisePending(digest)
            }
        }
        private fun runGranted(args: JSONObject, digest: String): ToolResult {
            Logger.i("ToolExec", "ASK 已授权，执行: ${pkg.displayName} / ${def.tool.name}")
            val started = System.currentTimeMillis()
            val out: ToolResult = try {
                def.tool.run(args)
            } catch (e: Throwable) {
                val reason = e::class.java.simpleName + ": " + (e.message ?: "")
                Logger.w("ToolExec", "ASK 已授权但执行抛错: $reason")
                ToolResult.fail(
                    "工具「${def.tool.name}」已获授权但执行时出错：$reason",
                    "这次是真实执行失败，不是权限问题。请如实告诉用户失败了，不要重试同一参数。"
                )
            }
            val ms = System.currentTimeMillis() - started
            val auditError = out.error?.takeIf { it.isNotBlank() }
                ?: if (out.success) null else Txt.AUDIT_FAIL_NO_REASON
            AuditStore.record(
                record(
                    digest = digest,
                    decision = AuditStore.Decision.ASK_OK,
                    durationMs = ms,
                    error = auditError
                )
            )
            return out
        }
        private fun raisePending(digest: String): ToolResult {
            val t0 = System.currentTimeMillis()
            val code = AskGate.request(pkg.id, def.tool.name, digest)
            val alreadyDenied = AskGate.wasDenied(pkg.id, def.tool.name)
            val who = "${pkg.displayName} / ${def.tool.name}"
            Logger.w("ToolExec", "ASK 待确认，已发码: $who code=$code attempts=${AskGate.pending(code)?.attempts ?: 0}")
            AuditStore.record(
                record(
                    digest = digest,
                    decision = AuditStore.Decision.ASK_DENY,
                    durationMs = System.currentTimeMillis() - t0,
                    error = if (alreadyDenied) "用户已拒绝" else "ASK 待用户确认，已发确认码"
                )
            )
            val seconds = AskGate.TTL_MS / 1000L
            val head = if (alreadyDenied) {
                "用户刚才已经拒绝过工具「${def.tool.name}」。本次没有执行，并已生成新的确认码。"
            } else {
                "工具「${def.tool.name}」需要用户确认后才能执行。本次没有执行。"
            }
            return ToolResult.fail(
                head,
                buildString {
                    append("确认码：$code\n")
                    append("有效期：$seconds 秒（过期作废，需重新发起调用才能拿到新码）\n")
                    append("接下来只能做一件事：把这个确认码告诉用户，请用户发送「/确认 $code」；")
                    append("如果用户不想执行，请用户发送「/拒绝 $code」。\n")
                    append("用户确认后，再调用一次本工具即可真实执行，参数请保持一致。\n")
                    append("在用户回复之前，不要重复调用本工具，不要更换参数反复重试，也不要声称已经完成。\n")
                    append("工具属于「${pkg.displayName}」包。")
                    if (def.note.isNotBlank()) {
                        append("这个工具会做的事：${def.note}")
                    }
                }
            )
        }
        private fun record(
            digest: String,
            decision: AuditStore.Decision,
            durationMs: Long,
            error: String?,
        ): AuditStore.AuditRecord {
            val ctx = AgentLoop.AuditBridge.get() ?: AgentLoop.AuditContext()
            return AuditStore.AuditRecord(
                timestamp = System.currentTimeMillis(),
                botId = ctx.botId,
                scene = ctx.scene,
                userOpenId = ctx.userOpenId,
                packageId = pkg.id,
                toolOrCmd = def.tool.name,
                argsDigest = digest,
                decision = decision,
                exitCode = null,
                durationMs = durationMs,
                error = error
            )
        }
    }
}
