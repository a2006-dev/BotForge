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
        block = result
    )

    private fun asSession(ctx: AuditContext, block: () -> Unit) {
        AskGate.withSession(ctx.scene, ctx.userOpenId.orEmpty(), "") { block() }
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
                        call(alice, "ask_tool_a$i", ToolPermission.ASK) {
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
                        call(bob, "ask_tool_b$i", ToolPermission.ASK) {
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
        val alicePending = collected.count {
            it.toolOrCmd.startsWith("ask_tool_a") &&
                it.decision == AuditStore.Decision.ASK_PENDING
        }
        val bobPending = collected.count {
            it.toolOrCmd.startsWith("ask_tool_b") &&
                it.decision == AuditStore.Decision.ASK_PENDING
        }
        assertEquals(4, alicePending)
        assertEquals(4, bobPending)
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
            call(bob, "granted_tool", ToolPermission.ASK) {
                ToolResult.ok("bob 不该被执行", exitCode = 0)
            }
        }

        assertEquals(2, collected.size)
        val aliceRecord = collected.first { it.botId == "bot-A" }
        val bobRecord = collected.first { it.botId == "bot-B" }
        assertEquals(AuditStore.Decision.ASK_OK, aliceRecord.decision)
        assertEquals(AuditStore.Decision.ASK_PENDING, bobRecord.decision)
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
    fun pendingCallDoesNotCarryExecutionData() {
        val ctx = AuditContext(botId = "bot-P", scene = "c2c", userOpenId = "user-p")
        val out = asCall(ctx, "ask_only", ToolPermission.ASK) {
            ToolResult.ok("不该执行", exitCode = 0)
        }

        assertTrue(!out.success)
        val rec = collected.first()
        assertEquals(AuditStore.Decision.ASK_PENDING, rec.decision)
        assertNull(rec.exitCode)
        assertEquals("需用户确认，本次未执行", rec.error)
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
        result: () -> ToolResult,
    ): ToolResult {
        var out: ToolResult = ToolResult.ok("")
        asSession(ctx) {
            out = call(ctx, toolName, permission, result)
        }
        return out
    }
}