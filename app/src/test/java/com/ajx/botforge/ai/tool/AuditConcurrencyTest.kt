package com.ajx.botforge.ai.tool

import com.ajx.botforge.data.AuditStore
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AuditConcurrencyTest {

    private val collected: MutableList<AuditStore.AuditRecord> =
        Collections.synchronizedList(ArrayList())

    private val sequence = AtomicInteger(0)

    @Before
    fun setUp() {
        AskGate.reset()
        collected.clear()
    }

    private fun call(
        ctx: AuditContext,
        toolName: String,
        permission: ToolPermission,
        onAskPending: ((AskGate.Pending) -> Unit)? = null,
        result: () -> ToolResult,
    ): ToolResult = ToolExecutor.runAudited(
        ctx = ctx,
        toolName = toolName,
        packageId = "demo.pkg",
        label = "演示包",
        note = "",
        permission = permission,
        argsDigest = "digest-" + sequence.incrementAndGet(),
        emit = { collected.add(it) },
        block = result,
        onAskPending = onAskPending
    )

    private fun confirmPending(p: AskGate.Pending) {
        AskGate.confirm(p.code, AskGate.currentSession())
    }

    private fun denyPending(p: AskGate.Pending) {
        AskGate.deny(p.code, AskGate.currentSession())
    }

    private fun asSession(ctx: AuditContext, block: () -> Unit) {
        val group = if (ctx.scene == "group") "group-" + ctx.botId else ""
        AskGate.withSession(ctx.scene, ctx.userOpenId.orEmpty(), group) { block() }
    }

    @Test
    fun twoBotsTwoUsersInterleavedAskCallsKeepOwnAttribution() {
        val alice = AuditContext(botId = "bot-A", scene = "c2c", userOpenId = "user-alice")
        val bob = AuditContext(botId = "bot-B", scene = "group", userOpenId = "user-bob")
        val pool = Executors.newFixedThreadPool(4)
        val start = CountDownLatch(1)
        val done = CountDownLatch(8)

        repeat(4) { i ->
            pool.execute {
                asSession(alice) {
                    runCatching {
                        start.await()
                        call(
                            alice, "ask_tool_a$i", ToolPermission.ASK,
                            onAskPending = { p -> confirmPending(p) }
                        ) {
                            ToolResult.ok("alice-$i", exitCode = 0)
                        }
                    }
                    done.countDown()
                }
            }
            pool.execute {
                asSession(bob) {
                    runCatching {
                        start.await()
                        call(
                            bob, "ask_tool_b$i", ToolPermission.ASK,
                            onAskPending = { p -> confirmPending(p) }
                        ) {
                            ToolResult.ok("bob-$i", exitCode = 0)
                        }
                    }
                    done.countDown()
                }
            }
        }

        start.countDown()
        assertTrue("并发用例未在超时内完成", done.await(10, TimeUnit.SECONDS))
        pool.shutdownNow()

        assertEquals("每次调用只能写一条审计", 8, collected.size)
        collected.forEach { rec ->
            if (rec.toolOrCmd.startsWith("ask_tool_a")) {
                assertEquals("bot-A", rec.botId)
                assertEquals("c2c", rec.scene)
                assertEquals("user-alice", rec.userOpenId)
            } else {
                assertEquals("bot-B", rec.botId)
                assertEquals("group", rec.scene)
                assertEquals("user-bob", rec.userOpenId)
            }
        }
        val aliceGranted = collected.count {
            it.toolOrCmd.startsWith("ask_tool_a") &&
                it.decision == AuditStore.Decision.ASK_OK
        }
        val bobGranted = collected.count {
            it.toolOrCmd.startsWith("ask_tool_b") &&
                it.decision == AuditStore.Decision.ASK_OK
        }
        assertEquals("确认后应真实执行", 4, aliceGranted)
        assertEquals("确认后应真实执行", 4, bobGranted)
        collected.forEach { assertEquals(0, it.exitCode) }
    }

    @Test
    fun grantedAskCallUnderConcurrencyWritesOnlyAskOkForItsOwnBot() {
        val alice = AuditContext(botId = "bot-A", scene = "c2c", userOpenId = "user-alice")
        val bob = AuditContext(botId = "bot-B", scene = "group", userOpenId = "user-bob")

        asSession(alice) {
            val code = AskGate.request("demo.pkg", "granted_tool", "d")
            AskGate.confirm(code, AskGate.currentSession())
            call(alice, "granted_tool", ToolPermission.ASK) {
                ToolResult.ok("alice ok", exitCode = 0)
            }
        }
        asSession(bob) {
            call(
                bob, "granted_tool", ToolPermission.ASK,
                onAskPending = { p -> denyPending(p) }
            ) {
                ToolResult.ok("bob 不该被执行", exitCode = 0)
            }
        }

        assertEquals(2, collected.size)
        val aliceRecord = collected.first { it.botId == "bot-A" }
        val bobRecord = collected.first { it.botId == "bot-B" }
        assertEquals(AuditStore.Decision.ASK_OK, aliceRecord.decision)
        assertEquals(AuditStore.Decision.ASK_DENY, bobRecord.decision)
        assertNull(bobRecord.exitCode)
        assertEquals(0, aliceRecord.exitCode)
    }

    @Test
    fun allowFailureCarriesRealExitCodeAndError() {
        val ctx = AuditContext(botId = "bot-X", scene = "c2c", userOpenId = "user-x")
        call(ctx, "run_command", ToolPermission.ALLOW) {
            ToolResult.fail("命令退出码 3", "stdout", exitCode = 3)
        }

        assertEquals(1, collected.size)
        val rec = collected.first()
        assertEquals(AuditStore.Decision.ALLOW_FAILED, rec.decision)
        assertEquals(3, rec.exitCode)
        assertEquals("命令退出码 3", rec.error)
        assertEquals("bot-X", rec.botId)
    }

    @Test
    fun allowSuccessCarriesZeroExitCodeAndNoError() {
        val ctx = AuditContext(botId = "bot-Y", scene = "c2c", userOpenId = "user-y")
        call(ctx, "read_file", ToolPermission.ALLOW) {
            ToolResult.ok("内容", exitCode = 0)
        }

        val rec = collected.first()
        assertEquals(AuditStore.Decision.ALLOW, rec.decision)
        assertEquals(0, rec.exitCode)
        assertNull(rec.error)
    }

    @Test
    fun denyNeverRunsTheBlockAndRecordsNothingExecuted() {
        val ctx = AuditContext(botId = "bot-Z", scene = "c2c", userOpenId = "user-z")
        val ran = booleanArrayOf(false)
        call(ctx, "danger", ToolPermission.DENY) {
            ran[0] = true
            ToolResult.ok("executed")
        }

        assertTrue("DENY 档不得执行工具", !ran[0])
        val rec = collected.first()
        assertEquals(AuditStore.Decision.BLOCKED, rec.decision)
        assertNull(rec.exitCode)
    }

    @Test
    fun deniedAskCallDoesNotCarryExecutionData() {
        val ctx = AuditContext(botId = "bot-P", scene = "c2c", userOpenId = "user-p")
        val ran = booleanArrayOf(false)
        val out = asCall(
            ctx, "ask_only", ToolPermission.ASK,
            onAskPending = { p -> denyPending(p) }
        ) {
            ran[0] = true
            ToolResult.ok("不该执行", exitCode = 0)
        }

        assertTrue("拒绝后不得执行工具", !ran[0])
        assertTrue(!out.success)
        val rec = collected.first()
        assertEquals(AuditStore.Decision.ASK_DENY, rec.decision)
        assertNull(rec.exitCode)
        assertEquals("用户已拒绝，本次未执行", rec.error)
    }

    @Test
    fun confirmedAskCallExecutesBlockAndRecordsRealResult() {
        val ctx = AuditContext(botId = "bot-Q", scene = "c2c", userOpenId = "user-q")
        val out = asCall(
            ctx, "ask_ok", ToolPermission.ASK,
            onAskPending = { p -> confirmPending(p) }
        ) {
            ToolResult.ok("已执行", exitCode = 0)
        }

        assertTrue("确认后应真实执行", out.success)
        assertEquals("已执行", out.content)
        val rec = collected.first()
        assertEquals(AuditStore.Decision.ASK_OK, rec.decision)
        assertEquals(0, rec.exitCode)
        assertNull(rec.error)
    }

    @Test
    fun thrownToolIsRecordedAsAllowFailed() {
        val ctx = AuditContext(botId = "bot-T", scene = "c2c", userOpenId = "user-t")
        call(ctx, "boom", ToolPermission.ALLOW) {
            throw IllegalStateException("炸了")
        }

        val rec = collected.first()
        assertEquals(AuditStore.Decision.ALLOW_FAILED, rec.decision)
        assertEquals("IllegalStateException: 炸了", rec.error)
    }

    private fun asCall(
        ctx: AuditContext,
        toolName: String,
        permission: ToolPermission,
        onAskPending: ((AskGate.Pending) -> Unit)? = null,
        result: () -> ToolResult,
    ): ToolResult {
        var out: ToolResult = ToolResult.ok("")
        asSession(ctx) {
            out = call(ctx, toolName, permission, onAskPending, result)
        }
        return out
    }
}