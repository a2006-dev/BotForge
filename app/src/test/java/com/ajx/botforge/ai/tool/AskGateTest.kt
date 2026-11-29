package com.ajx.botforge.ai.tool

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * AskGate 的纯逻辑回归测试。
 *
 * ## 为什么这段逻辑必须被测
 *
 * AskGate 是 ASK 档工具唯一的放行判据。它一旦安静地错，后果分两种：
 *
 *  1. 该拦没拦：未确认的工具直接执行，用户以为有确认其实没有。
 *  2. 该放没放：用户已经确认过，工具仍被拒，模型反复重试，配额白烧。
 *
 * 两者都不抛异常，只会让线上行为看起来怪，所以必须用断言把边界钉住。
 *
 * ## 为什么每个用例都要宣告会话
 *
 * 确认码绑「发起它的会话」（P0-9）。没有宣告会话时 AskGate 按空会话记账，
 * 既不接受任何确认，也不放行任何工具——这是刻意的失败关闭。
 * 所以用例统一用 [asAlice] / [requestAs] 把自己放进某个会话里，
 * 需要跨会话的场景再显式用 [otherSession] 切换。
 *
 * ## 为什么用假时钟
 *
 * TTL 是本类唯一依赖时间的分支。如果直接读系统时钟，测过期就得真 sleep 61 秒，
 * 这种测试没人愿意跑，等于没测。所以这里用可拨动的假时钟，毫秒级覆盖过期路径。
 *
 * ## 约束
 *
 * 本文件不引入 org.json：JVM 单测里 android 的 org.json 是 not mocked，
 * 碰一下就是运行时异常。AskGate 本身也不依赖 org.json，正好可以完全离线测。
 */
class AskGateTest {

    /** 假时钟当前读数。每个用例自己拨。 */
    private var fakeNow: Long = 1000000L

    private val pkg = "demo.pkg"
    private val tool = "demo_tool"

    /** 用例默认会话：c2c 私聊，发起人是 alice。 */
    private val session = AskGate.sessionKey("c2c", "alice", "")

    /** 另一个会话：群 group-B 里的 bob。用来验证跨会话不串。 */
    private val otherSession = AskGate.sessionKey("group", "bob", "group-B")

    @Before
    fun setUp() {
        AskGate.reset()
        fakeNow = 1000000L
        AskGate.useClock { fakeNow }
    }

    // ------------------------------------------------------------ 辅助

    /** 在「bob 的 group-B」会话里执行一段逻辑。 */
    private fun <T> asBob(block: () -> T): T = AskGate.withSession("group", "bob", "group-B", block)

    /** 在「alice 的 c2c」会话里执行一段逻辑。 */
    private fun <T> asAlice(block: () -> T): T = AskGate.withSession("c2c", "alice", "", block)

    /** 在默认会话里发起一次请求。 */
    private fun requestAs(p: String = pkg, t: String = tool): String =
        asAlice { AskGate.request(p, t, "d") }

    private fun requestDefault(): String = asAlice { AskGate.request(pkg, tool, "digest") }

    /** 默认会话里该工具是否已授权。 */
    private fun granted(p: String = pkg, t: String = tool): Boolean =
        asAlice { AskGate.isGranted(p, t) }

    /** 默认会话里该工具是否被拒绝过。 */
    private fun denied(p: String = pkg, t: String = tool): Boolean =
        asAlice { AskGate.wasDenied(p, t) }

    // ------------------------------------------------------------ 基本行为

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

    // ------------------------------------------------------------ 会话维度（P0-9）

    /**
     * 跨会话确认必须无效：A 会话发码，B 会话拿同一个码来确认，
     * 既不能放行 B，也不能消耗 A 的码。
     */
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

    /** 跨会话拒绝无效：不能靠猜码替别人把授权撤掉。 */
    @Test
    fun denyFromOtherSessionIsRejected() {
        assertTrue(AskGate.confirm(requestDefault(), session) == AskGate.Outcome.OK)
        val code = requestDefault()
        assertEquals("别的会话不能拒绝", AskGate.Outcome.FOREIGN, AskGate.deny(code, otherSession))
        assertTrue("已有授权不该被别人撤掉", granted())
        assertEquals("原会话仍然可以用这个码拒绝", AskGate.Outcome.OK, AskGate.deny(code, session))
        assertFalse("本会话拒绝后必须撤销授权", granted())
    }

    /** 同一（包, 工具）在两个会话里各自发码：互不作废，授权也互不共享。 */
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

    /** c2c 与 group 的会话键必须能区分开，且同一群内不同发言人共用一个键。 */
    @Test
    fun sessionKeyDistinguishesSceneAndOwner() {
        val a = AskGate.sessionKey("c2c", "alice", "")
        val b = AskGate.sessionKey("group", "alice", "group-B")
        val c = AskGate.sessionKey("group", "bob", "group-B")
        assertNotEquals("私聊与群聊不能撞键", a, b)
        assertEquals("同一个群里不同发言人的消息属于同一个群会话", b, c)
        assertEquals("缺 owner 视为没有会话", "", AskGate.sessionKey("group", "bob", ""))
    }

    /** 没有宣告会话时（试聊页 / 单测这种不在 QQ 消息链里的调用）一律不放行。 */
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

    /** withSession 支持嵌套：内层退出后外层会话必须还在。 */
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