package com.ajx.botforge.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [MemoryCompactor] 的回归测试。
 *
 * ## 为什么这段逻辑值得单独钉住
 *
 * 压缩是「记忆不再无痕丢失」的唯一保障，而它的失败方式是安静的：
 * 摘要丢了关键条目、或摘要本身无限膨胀，都不会抛异常，只表现为模型
 * 突然答非所问、或者每轮请求的 token 反而更多。所以这里把条数、角色、
 * 关键词留存、长度上限、幂等性逐条钉死。
 *
 * ## 为什么能跑在 JVM 单测里
 *
 * [MemoryCompactor] 不 import android 与 org.json，只吃 `Memory.Turn` 这个
 * 普通 data class（构造它不会触发任何 android 桩方法），因此不会撞上
 * not mocked 的假红。
 */
class MemoryCompactorTest {

    private fun turns(n: Int, prefix: String = "内容"): List<Memory.Turn> {
        val base = 1_700_000_000_000L
        return (0 until n).map { i ->
            val role = if (i % 2 == 0) "user" else "assistant"
            Memory.Turn(role, prefix + i, base + i * 60_000L)
        }
    }

    /** 1. 不超限时原样返回：条数、内容、顺序都不能变，也不能改动入参 */
    @Test
    fun `不超限时原样返回且不动入参`() {
        val src = turns(5)
        val out = MemoryCompactor.compact(src, 10)
        assertEquals("未超限时条数不变", 5, out.size)
        assertEquals("未超限时顺序与内容都不变", src, out)
        assertEquals("调用后入参仍应是原来的 5 条", 5, src.size)
        assertEquals("入参内容不该被就地替换", "内容0", src[0].content)
    }

    /** 2. 超限时压成一条摘要 + 尾部 keepTurns 条原文 */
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

    /** 3. 摘要的角色是 system：它不是任何一方说的话 */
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

    /** 4. 被压掉的轮次要留下可检索的内容片段，不能只剩一句「已压缩」 */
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

    /** 5. 摘要长度有硬上限：压缩完不能比原文占更多 token */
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

    /** 6. 幂等：对结果再压一次，条数不变，也不会多出一条摘要 */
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

    /** 7. 二次压缩继承旧摘要的条目行：关键词不能因为「摘要在头部」而蒸发 */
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

    /** 附：默认保留轮数是一半，且与 Memory 的 120 上限配套 */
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
}