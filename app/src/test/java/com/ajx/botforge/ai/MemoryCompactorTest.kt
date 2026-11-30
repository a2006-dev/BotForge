package com.ajx.botforge.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryCompactorTest {

    private fun turns(n: Int, prefix: String = "内容"): List<Memory.Turn> {
        val base = 1_700_000_000_000L
        return (0 until n).map { i ->
            val role = if (i % 2 == 0) "user" else "assistant"
            Memory.Turn(role, prefix + i, base + i * 60_000L)
        }
    }

    @Test
    fun `不超限时原样返回且不动入参`() {
        val src = turns(5)
        val out = MemoryCompactor.compact(src, 10)
        assertEquals("未超限时条数不变", 5, out.size)
        assertEquals("未超限时顺序与内容都不变", src, out)
        assertEquals("调用后入参仍应是原来的 5 条", 5, src.size)
        assertEquals("入参内容不该被就地替换", "内容0", src[0].content)
    }

    @Test
    fun `超限时条数为 keepTurns 加一且尾部逐条相同`() {
        val src = turns(30)
        val out = MemoryCompactor.compact(src, 10)
        assertEquals("结果应为 1 条摘要 + keepTurns 条原文", 11, out.size)
        for (i in 0 until 10) {
            assertEquals(
                "尾部第 " + i + " 条必须与原文逐字一致（role 也不能错）",
                src[src.size - 10 + i],
                out[1 + i]
            )
        }
    }

    @Test
    fun `摘要 turn 的角色是 system`() {
        val out = MemoryCompactor.compact(turns(30), 10)
        assertEquals("摘要必须是 system，否则会被当成用户或助手的话", "system", out[0].role)
        assertTrue(
            "摘要内容应以固定前缀开头，供二次压缩识别",
            out[0].content.startsWith(MemoryCompactor.SUMMARY_PREFIX)
        )
        assertEquals(
            "摘要的 ts 应取被压缩区间的最后一条，表示概括到那一刻",
            turns(30)[19].ts,
            out[0].ts
        )
    }

    @Test
    fun `摘要里保留被压掉轮次的内容片段`() {
        val src = turns(30)
        val out = MemoryCompactor.compact(src, 10)
        val summary = out[0].content
        assertTrue("摘要应带上最早那条的独特关键词 内容0", summary.contains("内容0"))
        assertTrue("也应带上被压掉的最后一条 内容19", summary.contains("内容19"))
        assertTrue("角色应写成中文「用户」", summary.contains("- 用户："))
        assertTrue("角色应写成中文「助手」", summary.contains("- 助手："))
        assertTrue(
            "不应把保留下来的那 10 条也塞进摘要",
            !summary.contains("内容29")
        )
    }

    @Test
    fun `摘要长度不超过上限`() {
        val filler = "x".repeat(500)
        val src = (0 until 200).map { i ->
            Memory.Turn(
                if (i % 2 == 0) "user" else "assistant",
                filler + i,
                1_700_000_000_000L + i * 60_000L
            )
        }
        val out = MemoryCompactor.compact(src, 60)
        assertEquals("条数仍应是 keepTurns + 1", 61, out.size)
        val len = out[0].content.length
        assertTrue(
            "摘要长度 $len 不应超过上限 " + MemoryCompactor.MAX_SUMMARY_CHARS,
            len <= MemoryCompactor.MAX_SUMMARY_CHARS
        )
        assertTrue("超限时应留下省略提示", out[0].content.contains("条已省略"))
    }

    @Test
    fun `对结果再压缩条数不变`() {
        val first = MemoryCompactor.compact(turns(30), 10)
        val second = MemoryCompactor.compact(first, 10)
        assertEquals("二次压缩后条数不应变化", first.size, second.size)
        assertEquals("新摘要仍在开头且角色仍是 system", "system", second[0].role)
        assertTrue(
            "旧摘要应被继承而不是重新套壳",
            second[0].content.count { it == '\n' } >= first[0].content.count { it == '\n' }
        )
        assertEquals("非摘要部分不应被改动", first.drop(1), second.drop(1))
    }

    @Test
    fun `二次压缩继承旧摘要的条目`() {
        val src = turns(10)
        val first = MemoryCompactor.compact(src, 3)
        assertTrue("第一次压缩应含关键词 内容0", first[0].content.contains("内容0"))
        val second = MemoryCompactor.compact(first, 2)
        assertEquals("二次压缩条数应为 keepTurns + 1", 3, second.size)
        assertTrue(
            "旧摘要里的关键词必须被继承：实际=" + second[0].content,
            second[0].content.contains("内容0")
        )
        assertTrue("被压掉的新轮次也应出现", second[0].content.contains("内容7"))
        assertNotEquals("摘要不该被原样复制成多条", first[0].content, second[0].content)
        assertEquals(
            "摘要前缀只应出现一次，不能层层套壳",
            1,
            second[0].content.split(MemoryCompactor.SUMMARY_PREFIX).size - 1
        )
    }

    @Test
    fun `默认保留轮数为上限的一半`() {
        assertEquals("keepTurns 默认值应为 MAX_TURNS 的一半", 60, MemoryCompactor.KEEP_TURNS)
        val src = turns(100)
        val withDefault = MemoryCompactor.compact(src)
        assertEquals("不传 keepTurns 时应保留 60 条原文", 61, withDefault.size)
        assertEquals(
            "不传 keepTurns 时尾部应与显式传默认值一致",
            MemoryCompactor.compact(src, MemoryCompactor.KEEP_TURNS).drop(1),
            withDefault.drop(1)
        )
    }

    @Test
    fun `摘要里的用户条目用说话人名而不是“用户”`() {
        val base = 1_700_000_000_000L
        val src = listOf(
            Memory.Turn("user", "今天上线吗", base, "老张"),
            Memory.Turn("assistant", "在的", base + 1000L),
            Memory.Turn("user", "那开工吧", base + 2000L, "小李"),
            Memory.Turn("assistant", "好", base + 3000L),
            Memory.Turn("user", "你先来", base + 4000L, "老张")
        )
        val out = MemoryCompactor.compact(src, 2)
        val summary = out[0].content
        assertTrue("摘要应保留第一句说话人老张", summary.contains("- 老张："))
        assertTrue("摘要应保留第二个说话人小李", summary.contains("- 小李："))
        assertTrue("助手条目仍用角色名", summary.contains("- 助手："))
        assertTrue("不应再出现泛称“用户”", !summary.contains("- 用户："))
    }

    @Test
    fun `没有说话人时摘要回退到角色名`() {
        val base = 1_700_000_000_000L
        val src = listOf(
            Memory.Turn("user", "旧记录一", base),
            Memory.Turn("assistant", "好", base + 1000L),
            Memory.Turn("user", "旧记录二", base + 2000L),
            Memory.Turn("assistant", "嗯", base + 3000L)
        )
        val out = MemoryCompactor.compact(src, 1)
        assertTrue("无说话人时仍应写“用户”", out[0].content.contains("- 用户："))
    }
}
