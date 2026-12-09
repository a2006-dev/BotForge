package com.ajx.botforge.ai.tool

import com.ajx.botforge.data.AuditStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuditDecisionTest {
    private fun decide(
        permission: ToolPermission,
        granted: Boolean = false,
        alreadyDenied: Boolean = false,
        success: Boolean? = null,
    ): AuditStore.Decision = AuditCore.decision(permission, granted, alreadyDenied, success)

    @Test
    fun allowAndSucceededIsAllow() {
        assertEquals(AuditStore.Decision.ALLOW, decide(ToolPermission.ALLOW, success = true))
    }

    @Test
    fun allowAndFailedIsAllowFailed() {
        assertEquals(AuditStore.Decision.ALLOW_FAILED, decide(ToolPermission.ALLOW, success = false))
    }

    @Test
    fun askNotConfirmedIsPending() {
        assertEquals(AuditStore.Decision.ASK_PENDING, decide(ToolPermission.ASK, granted = false))
    }

    @Test
    fun askConfirmedIsAskOk() {
        assertEquals(AuditStore.Decision.ASK_OK, decide(ToolPermission.ASK, granted = true))
    }

    @Test
    fun askRefusedIsAskDeny() {
        assertEquals(
            AuditStore.Decision.ASK_DENY,
            decide(ToolPermission.ASK, granted = false, alreadyDenied = true)
        )
    }

    @Test
    fun denyIsBlocked() {
        assertEquals(AuditStore.Decision.BLOCKED, decide(ToolPermission.DENY))
    }

    @Test
    fun denyIgnoresExecutionResult() {
        assertEquals(AuditStore.Decision.BLOCKED, decide(ToolPermission.DENY, granted = true, success = true))
        assertEquals(AuditStore.Decision.BLOCKED, decide(ToolPermission.DENY, granted = false, success = false))
    }

    @Test
    fun allowWithoutResultIsAllowFailed() {
        assertEquals(AuditStore.Decision.ALLOW_FAILED, decide(ToolPermission.ALLOW))
    }

    @Test
    fun defaultAuditContextMatchesLegacyFallbackValues() {
        val fallback = AuditContext()
        assertEquals("", fallback.botId)
        assertEquals("internal", fallback.scene)
        assertNull(fallback.userOpenId)
    }

    @Test
    fun auditContextKeepsAttributionFields() {
        val ctx = AuditContext(botId = "bot-1001", scene = "group", userOpenId = "openid-abc")
        assertEquals("bot-1001", ctx.botId)
        assertEquals("group", ctx.scene)
        assertEquals("openid-abc", ctx.userOpenId)
    }

    @Test
    fun auditContextIsValueComparable() {
        val a = AuditContext(botId = "b", scene = "c2c", userOpenId = "u")
        val b = AuditContext(botId = "b", scene = "c2c", userOpenId = "u")
        assertEquals(a, b)
    }
}
