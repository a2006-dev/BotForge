package com.ajx.botforge.qq

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageSplitterTest {


    @Test
    fun shortText_isNotSplit() {
        val text = "  你好，世界  "
        val out = MessageSplitter.split(text, 1200)
        assertEquals(1, out.size)
        assertEquals(text, out[0])
    }

    @Test
    fun lengthExactlyAtLimit_isSingleChunk() {
        val text = "0123456789"
        val out = MessageSplitter.split(text, 10)
        assertEquals(1, out.size)
        assertEquals(text, out[0])
    }

    @Test
    fun lengthJustOverLimit_isSplit() {
        val text = "a".repeat(1201)
        assertEquals(1, MessageSplitter.split("a".repeat(1200)).size)
        val out = MessageSplitter.split(text)
        assertEquals(2, out.size)
        assertEquals(1200, out[0].length)
        assertEquals(1, out[1].length)
    }

    @Test
    fun emptyString_returnsSingleEmptyChunk() {
        val out = MessageSplitter.split("")
        assertEquals(1, out.size)
        assertEquals("", out[0])
    }


    @Test
    fun longText_breaksAtPunctuation() {
        val text = "你好世界。你好世界。你好世界。"
        val out = MessageSplitter.split(text, 10)
        assertEquals(2, out.size)
        assertTrue("首片应以句号收尾，实际=" + out[0], out[0].endsWith("。"))
        assertEquals("你好世界。", out[1])
    }

    @Test
    fun breakPoint_tooEarly_isIgnored() {
        val text = "a。bbbbbbbbbbbb"
        val out = MessageSplitter.split(text, 9)
        assertEquals(2, out.size)
        assertEquals("a。bbbbbbb", out[0])
        assertEquals(9, out[0].length)
        assertEquals("bbbbb", out[1])
    }

    @Test
    fun consecutiveNewlines_produceNoBlankChunk() {
        val text = "aaaa\n\n\n\nbbbbbbbbbbbb"
        val out = MessageSplitter.split(text, 10)
        assertEquals(3, out.size)
        assertEquals("aaaa", out[0])
        assertEquals("bbbbbbbbbb", out[1])
        assertEquals("bb", out[2])
        out.forEach { assertTrue("不应出现空白分片", it.isNotEmpty()) }
    }


    @Test
    fun noPunctuation_hardCutsAtLimit() {
        val text = "0123456789".repeat(4)
        val out = MessageSplitter.split(text, 10)
        assertEquals(4, out.size)
        out.forEach { assertEquals("0123456789", it) }
        assertEquals(text, out.joinToString(""))
    }


    @Test
    fun chunks_concatenateBackToOriginal() {
        val text = "句子一内容。句子二内容。句子三内容。"
        val out = MessageSplitter.split(text, 12)
        assertEquals(2, out.size)
        assertEquals(text, out.joinToString(""))
    }

    @Test
    fun nonDefaultLimit_behavesConsistently() {
        val text = "abcdefghij"
        val out = MessageSplitter.split(text, 5)
        assertEquals(2, out.size)
        assertEquals("abcde", out[0])
        assertEquals("fghij", out[1])
        assertEquals(text, out.joinToString(""))
        assertEquals(1, MessageSplitter.split(text).size)
    }

    @Test
    fun defaultLimit_isStill1200() {
        assertEquals(1200, MessageSplitter.DEFAULT_LIMIT)
    }

    @Test
    fun shortReply_isNotSegmented() {
        val out = MessageSplitter.splitNatural("嗯，在的。", 60, 4)
        assertEquals(1, out.size)
        assertEquals("嗯，在的。", out[0])
    }

    @Test
    fun longReply_isSegmentedAtSentenceEnds() {
        val text = "今天去看了那场电影，比想象中好。回来路上顺便买了点水果，有点酸。晚上不想做饭，就煮了碗面。"
        val out = MessageSplitter.splitNatural(text, 20, 4)
        assertTrue("应该断成多条", out.size > 1)
        out.forEach { assertTrue("每片都该以句末收尾或足够长：" + it, it.length <= 40) }
        assertEquals(text, out.joinToString(""))
    }

    @Test
    fun segmentation_capsAtMaxParts() {
        val text = "第一句话在这里。第二句话在这里。第三句话在这里。第四句话在这里。第五句话在这里。第六句话在这里。"
        val out = MessageSplitter.splitNatural(text, 10, 3)
        assertEquals(3, out.size)
        assertEquals(text, out.joinToString(""))
    }

    @Test
    fun textWithoutSentenceEnd_isNotForcedApart() {
        val text = "a".repeat(200)
        val out = MessageSplitter.splitNatural(text, 60, 4)
        assertEquals(1, out.size)
    }
}