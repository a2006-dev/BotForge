package com.ajx.botforge.ai.tool

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AskGateTest {

    private var fakeNow: Long = 1000000L

    private val pkg = "demo.pkg"
    private val tool = "demo_tool"

    private val session = AskGate.sessionKey("c2c", "alice", "")

    private val otherSession = AskGate.sessionKey("group", "bob", "group-B")

    @Before
    fun setUp() {
        AskGate.reset()
        fakeNow = 1000000L
        AskGate.useClock { fakeNow }
    }


    private fun <T> asBob(block: () -> T): T = AskGate.withSession("group", "bob", "group-B", block)

    private fun <T> asAlice(block: () -> T): T = AskGate.withSession("c2c", "alice", "", block)

    private fun requestAs(p: String = pkg, t: String = tool): String =
        asAlice { AskGate.request(p, t, "d") }

    private fun requestDefault(): String = asAlice { AskGate.request(pkg, tool, "digest") }

    private fun granted(p: String = pkg, t: String = tool): Boolean =
        asAlice { AskGate.isGranted(p, t) }

    private fun denied(p: String = pkg, t: String = tool): Boolean =
        asAlice { AskGate.wasDenied(p, t) }


    @Test
    fun requestReturnsNonEmptyCode() {
        val code = requestDefault()
        assertTrue("确认码不能为空", code.isNotEmpty())
        assertEquals("确认码长度应为 6", AskGate.CODE_LENGTH, code.length)
    }

    @Test
    fun twoRequestsReturnDifferentCodes() {
        val a = requestDefault()
        val b = requestDefault()
        assertNotEquals("相邻请求不能拿到同一个码", a, b)
    }

    @Test
    fun codeOnlyUsesSafeAlphabet() {
        val code = requestDefault()
        code.forEach { c ->
            val ok = (c >= 'A' && c <= 'Z') || (c >= '2' && c <= '7')
            assertTrue("出现了字母表之外的字符: " + c, ok)
        }
    }

    @Test
    fun newRequestInvalidatesOldCodeOfSameTool() {
        val old = requestDefault()
        val fresh = requestDefault()
        assertFalse("旧码应该已失效", AskGate.confirm(old, session) == AskGate.Outcome.OK)
        assertTrue("新码应该可用", AskGate.confirm(fresh, session) == AskGate.Outcome.OK)
    }

    @Test
    fun pendingCarriesPackageToolAndRemainingTtl() {
        val code = requestDefault()
        val p = AskGate.pending(code)
        assertNotNull("刚生成的码应该能查到待确认项", p)
        if (p != null) {
            assertEquals(pkg, p.pkgId)
            assertEquals(tool, p.toolName)
            assertEquals("待确认项要记住发起它的会话", session, p.sessionKey)
            assertEquals(1, p.attempts)
            assertEquals("初始剩余时长应等于 TTL", AskGate.TTL_MS, p.remainingMs(fakeNow))
        }
    }

    @Test
    fun confirmCorrectCodeGrantsTool() {
        val code = requestDefault()
        assertFalse("确认前不应授权", granted())
        assertTrue("正确码应该被接受", AskGate.confirm(code, session) == AskGate.Outcome.OK)
        assertTrue("确认后应该放行", granted())
    }

    @Test
    fun confirmWrongCodeReturnsFalseWithoutGrant() {
        requestDefault()
        assertFalse("不存在的码必须拒绝", AskGate.confirm("ZZZZZZ", session) == AskGate.Outcome.OK)
        assertFalse("错误码不能产生授权", granted())
    }

    @Test
    fun secondConfirmOfSameCodeReturnsFalse() {
        val code = requestDefault()
        assertTrue("第一次应该成功", AskGate.confirm(code, session) == AskGate.Outcome.OK)
        assertFalse("一次性，第二次必须失败", AskGate.confirm(code, session) == AskGate.Outcome.OK)
    }

    @Test
    fun confirmToleratesCaseSpaceAndHyphen() {
        val code = requestDefault()
        val messy = "  " + code.lowercase() + "-"
        assertTrue("用户手打应该有容错", AskGate.confirm(messy, session) == AskGate.Outcome.OK)
        assertTrue(granted())
    }

    @Test
    fun denyCorrectCodeReturnsTrueWithoutGrant() {
        val code = requestDefault()
        assertTrue("正确码应该被拒绝受理", AskGate.deny(code, session) == AskGate.Outcome.OK)
        assertFalse("拒绝不能变成授权", granted())
        assertTrue("拒绝应留痕", denied())
    }

    @Test
    fun denyRevokesExistingGrant() {
        val first = requestDefault()
        assertTrue(AskGate.confirm(first, session) == AskGate.Outcome.OK)
        assertTrue("先假设已授权", granted())
        val second = requestDefault()
        assertTrue(AskGate.deny(second, session) == AskGate.Outcome.OK)
        assertFalse("明确拒绝后不能再放行", granted())
    }

    @Test
    fun confirmAfterTtlReturnsFalse() {
        val code = requestDefault()
        fakeNow += AskGate.TTL_MS + 1000L
        assertFalse("过期码必须拒绝", AskGate.confirm(code, session) == AskGate.Outcome.OK)
        assertFalse(granted())
    }

    @Test
    fun expiredToolStaysUngrantedAndPendingCleared() {
        requestDefault()
        fakeNow += AskGate.TTL_MS + 1000L
        assertFalse("未确认的工具始终不该放行", granted())
        assertEquals("过期项应被清理，不能虚高", 0, AskGate.pendingCount())
    }

    @Test
    fun confirmJustBeforeTtlStillWorks() {
        val code = requestDefault()
        fakeNow += AskGate.TTL_MS - 1L
        assertTrue("TTL 边界内不该提前失效", AskGate.confirm(code, session) == AskGate.Outcome.OK)
        assertTrue(granted())
    }

    @Test
    fun resetClearsGrantsAndPending() {
        assertTrue(AskGate.confirm(requestDefault(), session) == AskGate.Outcome.OK)
        assertTrue(granted())
        val old = requestAs(pkg, "other_tool")
        AskGate.reset()
        assertFalse("reset 后必须回到未授权", granted())
        assertEquals(0, AskGate.pendingCount())
        assertNull("reset 后旧码应查不到", AskGate.pending(old))
    }

    @Test
    fun differentToolNamesAreIsolated() {
        val a = requestAs(pkg, "tool_a")
        val b = requestAs(pkg, "tool_b")
        assertTrue(AskGate.confirm(a, session) == AskGate.Outcome.OK)
        assertTrue("tool_a 已授权", granted(pkg, "tool_a"))
        assertFalse("tool_b 不能跟着放行", granted(pkg, "tool_b"))
        assertFalse("已消费的码不能再用", AskGate.confirm(a, session) == AskGate.Outcome.OK)
        assertTrue("tool_b 自己的码仍然有效", AskGate.confirm(b, session) == AskGate.Outcome.OK)
    }

    @Test
    fun sameToolNameInDifferentPackagesAreIsolated() {
        val a = requestAs("pkg.a", tool)
        val b = requestAs("pkg.b", tool)
        assertTrue(AskGate.confirm(a, session) == AskGate.Outcome.OK)
        assertTrue(granted("pkg.a", tool))
        assertFalse("同名不同包不能串授权", granted("pkg.b", tool))
        assertTrue(AskGate.confirm(b, session) == AskGate.Outcome.OK)
        assertTrue(granted("pkg.b", tool))
    }

    @Test
    fun revokeOnlyAffectsGivenTool() {
        assertTrue(AskGate.confirm(requestAs(pkg, "tool_a"), session) == AskGate.Outcome.OK)
        AskGate.revoke(session, pkg, "tool_a")
        assertFalse("撤销后必须重新确认", granted(pkg, "tool_a"))
    }

    @Test
    fun blankCodesAreAlwaysRejected() {
        assertFalse(AskGate.confirm("", session) == AskGate.Outcome.OK)
        assertFalse(AskGate.confirm("   ", session) == AskGate.Outcome.OK)
        assertFalse(AskGate.deny("", session) == AskGate.Outcome.OK)
        assertFalse(granted())
    }


    @Test
    fun confirmFromOtherSessionIsRejectedAndCodeStaysUsable() {
        val code = requestDefault()
        assertEquals(
            "别的会话不能消费这个码",
            AskGate.Outcome.FOREIGN,
            AskGate.confirm(code, otherSession)
        )
        assertFalse("跨会话确认不能给发起方授权", granted())
        asBob { assertFalse("跨会话确认也不能给别的会话授权", AskGate.isGranted(pkg, tool)) }
        assertEquals("码没被烧掉，原会话仍然可以确认", AskGate.Outcome.OK, AskGate.confirm(code, session))
        assertTrue("原会话确认后应该放行", granted())
    }

    @Test
    fun denyFromOtherSessionIsRejected() {
        assertTrue(AskGate.confirm(requestDefault(), session) == AskGate.Outcome.OK)
        val code = requestDefault()
        assertEquals("别的会话不能拒绝", AskGate.Outcome.FOREIGN, AskGate.deny(code, otherSession))
        assertTrue("已有授权不该被别人撤掉", granted())
        assertEquals("原会话仍然可以用这个码拒绝", AskGate.Outcome.OK, AskGate.deny(code, session))
        assertFalse("本会话拒绝后必须撤销授权", granted())
    }

    @Test
    fun sameToolInTwoSessionsHasIndependentCodesAndGrants() {
        val mine = requestDefault()
        val theirs = asBob { AskGate.request(pkg, tool, "d") }
        assertNotEquals("两个会话各自的码不能相同", mine, theirs)
        assertEquals(
            "本会话的发码不能把别的会话的码作废",
            AskGate.Outcome.OK,
            AskGate.confirm(theirs, otherSession)
        )
        asBob { assertTrue("对方会话已确认，自己这里应放行", AskGate.isGranted(pkg, tool)) }
        assertFalse("别人的授权不能共享给本会话", granted())
        assertEquals("本会话自己的码仍然有效", AskGate.Outcome.OK, AskGate.confirm(mine, session))
    }

    @Test
    fun sessionKeyDistinguishesSceneAndOwner() {
        val a = AskGate.sessionKey("c2c", "alice", "")
        val b = AskGate.sessionKey("group", "alice", "group-B")
        val c = AskGate.sessionKey("group", "bob", "group-B")
        assertNotEquals("私聊与群聊不能撞键", a, b)
        assertEquals("同一个群里不同发言人的消息属于同一个群会话", b, c)
        assertEquals("缺 owner 视为没有会话", "", AskGate.sessionKey("group", "bob", ""))
    }

    @Test
    fun noSessionDeclarationNeverGrants() {
        val code = AskGate.request(pkg, tool, "d")
        assertTrue("空会话发出的码不该带会话", AskGate.pending(code)?.sessionKey == "")
        assertEquals(
            "没有会话的码不可能被任何真实会话确认",
            AskGate.Outcome.FOREIGN,
            AskGate.confirm(code, session)
        )
        assertEquals(
            "空会话自身也不能消费（不留公共桶）",
            AskGate.Outcome.FOREIGN,
            AskGate.confirm(code, "")
        )
        assertFalse("空会话下也不放行", AskGate.isGranted(pkg, tool))
        asBob { assertFalse("别处更不放行", AskGate.isGranted(pkg, tool)) }
        assertNull("空会话反查卡片一律为空", AskGate.latestCreatedSince(0L, ""))
    }

    @Test
    fun withSessionRestoresOuterScope() {
        asAlice {
            assertEquals(session, AskGate.currentSession())
            asBob {
                assertEquals(otherSession, AskGate.currentSession())
            }
            assertEquals("内层退出后外层会话应恢复", session, AskGate.currentSession())
        }
        assertEquals("全部退出后应回到无会话", "", AskGate.currentSession())
    }
}
