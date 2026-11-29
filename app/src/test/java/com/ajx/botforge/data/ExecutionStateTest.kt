package com.ajx.botforge.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ExecutionStateTest {

    private fun state(
        decision: AuditStore.Decision?,
        exitCode: Int? = null,
        error: String? = null,
        running: Boolean = false,
        sendOk: Boolean = true,
    ): AuditStore.ExecutionState =
        AuditStore.stateOf(decision, exitCode, error, running, sendOk)

    @Test
    fun `尚无决策就是模型请求调用`() {
        assertEquals(AuditStore.ExecutionState.MODEL_REQUESTED, state(null))
    }

    @Test
    fun `执行中优先于一切`() {
        assertEquals(
            AuditStore.ExecutionState.RUNNING,
            state(AuditStore.Decision.ALLOW, exitCode = 0, running = true)
        )
        assertEquals(
            AuditStore.ExecutionState.RUNNING,
            state(null, running = true)
        )
    }

    @Test
    fun `等待主人确认对应 ASK_PENDING`() {
        assertEquals(
            AuditStore.ExecutionState.AWAITING_OWNER,
            state(AuditStore.Decision.ASK_PENDING)
        )
    }

    @Test
    fun `已拒绝覆盖 ASK_DENY 与 BLOCKED`() {
        assertEquals(
            AuditStore.ExecutionState.DENIED,
            state(AuditStore.Decision.ASK_DENY)
        )
        assertEquals(
            AuditStore.ExecutionState.DENIED,
            state(AuditStore.Decision.BLOCKED)
        )
    }

    @Test
    fun `放行后执行成功就是执行成功`() {
        assertEquals(
            AuditStore.ExecutionState.SUCCEEDED,
            state(AuditStore.Decision.ALLOW, exitCode = 0)
        )
        assertEquals(
            AuditStore.ExecutionState.SUCCEEDED,
            state(AuditStore.Decision.ASK_OK, exitCode = 0)
        )
    }

    @Test
    fun `ALLOW_FAILED 一定是执行失败`() {
        assertEquals(
            AuditStore.ExecutionState.FAILED,
            state(AuditStore.Decision.ALLOW_FAILED, exitCode = 0)
        )
    }

    @Test
    fun `非零退出码或错误信息判为执行失败`() {
        assertEquals(
            AuditStore.ExecutionState.FAILED,
            state(AuditStore.Decision.ALLOW, exitCode = 3)
        )
        assertEquals(
            AuditStore.ExecutionState.FAILED,
            state(AuditStore.Decision.ALLOW, exitCode = 0, error = "命令退出码 3")
        )
        assertEquals(
            AuditStore.ExecutionState.FAILED,
            state(AuditStore.Decision.ASK_OK, exitCode = 1)
        )
    }

    @Test
    fun `成功但结果没送出去就是结果发送失败`() {
        assertEquals(
            AuditStore.ExecutionState.SEND_FAILED,
            state(AuditStore.Decision.ALLOW, exitCode = 0, sendOk = false)
        )
        assertEquals(
            AuditStore.ExecutionState.SEND_FAILED,
            state(AuditStore.Decision.ASK_OK, exitCode = 0, sendOk = false)
        )
    }

    @Test
    fun `每种 Decision 都有确定状态`() {
        val mapping = AuditStore.Decision.entries.associateWith { state(it, exitCode = 0) }
        assertEquals(
            mapOf(
                AuditStore.Decision.ALLOW to AuditStore.ExecutionState.SUCCEEDED,
                AuditStore.Decision.ALLOW_FAILED to AuditStore.ExecutionState.FAILED,
                AuditStore.Decision.ASK_OK to AuditStore.ExecutionState.SUCCEEDED,
                AuditStore.Decision.ASK_PENDING to AuditStore.ExecutionState.AWAITING_OWNER,
                AuditStore.Decision.ASK_DENY to AuditStore.ExecutionState.DENIED,
                AuditStore.Decision.BLOCKED to AuditStore.ExecutionState.DENIED
            ),
            mapping
        )
    }

    @Test
    fun `七种状态全部可达`() {
        val seen = setOf(
            state(null),
            state(AuditStore.Decision.ASK_PENDING),
            state(AuditStore.Decision.BLOCKED),
            state(null, running = true),
            state(AuditStore.Decision.ALLOW, exitCode = 0),
            state(AuditStore.Decision.ALLOW_FAILED),
            state(AuditStore.Decision.ALLOW, exitCode = 0, sendOk = false)
        )
        assertEquals(AuditStore.ExecutionState.entries.toSet(), seen)
        assertEquals(7, AuditStore.ExecutionState.entries.size)
    }
}
