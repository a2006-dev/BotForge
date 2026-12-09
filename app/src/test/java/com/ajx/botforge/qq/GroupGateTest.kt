package com.ajx.botforge.qq

import com.ajx.botforge.data.Config
import com.ajx.botforge.data.QuietRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupGateTest {

    private fun cfg(
        enabled: Boolean = true,
        requireAt: Boolean = false,
        replyChance: Int = 100,
        quietRange: String = ""
    ) = Config.GroupCfg(
        groupOpenId = "g1",
        note = "",
        enabled = enabled,
        requireAt = requireAt,
        replyChance = replyChance,
        quietRange = quietRange
    )

    private fun decide(
        cfg: Config.GroupCfg?,
        atMe: Boolean = false,
        mentionsOther: Boolean = false,
        hour: Int = 12,
        minute: Int = 0,
        roll: Int = 0
    ) = GroupGate.decide(cfg, atMe, mentionsOther, hour, minute, roll)

    @Test
    fun `被 at 时压过静音与零概率`() {
        val g = cfg(replyChance = 0, quietRange = "00:00-23:59")
        val d = decide(g, atMe = true, hour = 12)
        assertTrue(d.reply)
        assertEquals(GroupGate.Reason.AT_ME, d.reason)
    }

    @Test
    fun `静音时段内不接话`() {
        val g = cfg(quietRange = "22:00-07:00")
        val d = decide(g, hour = 23, minute = 30)
        assertFalse(d.reply)
        assertEquals(GroupGate.Reason.QUIET_HOURS, d.reason)
    }

    @Test
    fun `静音时段外照常接话`() {
        val g = cfg(quietRange = "22:00-07:00")
        assertTrue(decide(g, hour = 12).reply)
    }

    @Test
    fun `at 别人不插嘴`() {
        val g = cfg()
        val d = decide(g, mentionsOther = true)
        assertFalse(d.reply)
        assertEquals(GroupGate.Reason.OTHER_MENTIONS, d.reason)
    }

    @Test
    fun `零概率永不接话`() {
        val d = decide(cfg(replyChance = 0))
        assertFalse(d.reply)
        assertEquals(GroupGate.Reason.SAMPLED_OUT, d.reason)
    }

    @Test
    fun `概率按掷骰结果判定`() {
        val g = cfg(replyChance = 30)
        assertTrue(decide(g, roll = 0).reply)
        assertTrue(decide(g, roll = 299).reply)
        assertFalse(decide(g, roll = 300).reply)
        assertEquals(GroupGate.Reason.SAMPLED_OUT, decide(g, roll = 300).reason)
    }

    @Test
    fun `满概率直接接话`() {
        val d = decide(cfg(replyChance = 100))
        assertTrue(d.reply)
        assertEquals(GroupGate.Reason.ALWAYS, d.reason)
    }

    @Test
    fun `概率越界按边界处理`() {
        assertEquals(0, cfg(replyChance = -5).replyChanceSane)
        assertEquals(100, cfg(replyChance = 250).replyChanceSane)
    }

    @Test
    fun `静音时段支持跨零点`() {
        assertTrue(QuietRange.contains("22:00-07:00", 23, 0))
        assertTrue(QuietRange.contains("22:00-07:00", 6, 59))
        assertFalse(QuietRange.contains("22:00-07:00", 7, 0))
        assertFalse(QuietRange.contains("22:00-07:00", 12, 0))
    }

    @Test
    fun `静音时段留空表示不静音`() {
        assertFalse(QuietRange.contains("", 3, 0))
        assertNull(QuietRange.problem(""))
        assertEquals(0, QuietRange.minutesOf(""))
    }

    @Test
    fun `写坏的静音时段被识别并当作不静音`() {
        assertNull(QuietRange.problem("22:00-07:00"))
        assertTrue(QuietRange.problem("22点") != null)
        assertTrue(QuietRange.problem("25:00-07:00") != null)
        assertFalse(QuietRange.contains("22点", 23, 0))
    }

    @Test
    fun `静音时长按跨零点累加`() {
        assertEquals(9 * 60, QuietRange.minutesOf("22:00-07:00"))
        assertEquals(120, QuietRange.minutesOf("08:00-10:00"))
        assertEquals("每天静音 9 小时", QuietRange.describe("22:00-07:00"))
    }
}
