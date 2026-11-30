package com.ajx.botforge

import com.ajx.botforge.ai.NaturalTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NaturalToneTest {

    @Test
    fun `对举句改成直接陈述`() {
        val out = NaturalTone.clean("这个不错，不是功能多，而是用得顺手。")
        assertFalse("对举句应被改写", out.contains("而是"))
        assertTrue("应保留两侧信息", out.contains("顺手") && out.contains("功能多"))
    }

    @Test
    fun `总结升华的整句被删掉`() {
        val out = NaturalTone.clean("今天跑了三公里。总之，这就是未来的方向。")
        assertFalse("升华句应被删除", out.contains("未来"))
        assertTrue("具体事实要留下", out.contains("三公里"))
    }

    @Test
    fun `含具体数字的总结只去提示词`() {
        val out = NaturalTone.clean("总之，本月新增 12 个用户。")
        assertFalse("句首总之应去掉", out.startsWith("总之"))
        assertTrue("数字信息必须保留", out.contains("12"))
    }

    @Test
    fun `套话起手被删掉`() {
        val out = NaturalTone.clean("值得注意的是，他今天没来。")
        assertFalse("套话应被删除", out.contains("值得注意的是"))
        assertTrue(out.contains("没来"))
    }

    @Test
    fun `带逗号的句首连接词被删掉`() {
        val out = NaturalTone.clean("首先，把文件存好。")
        assertFalse(out.startsWith("首先"))
        assertTrue(out.contains("文件"))
    }

    @Test
    fun `不带逗号的连接词不动`() {
        val src = "他同时在做两件事。"
        assertEquals(src, NaturalTone.clean(src))
    }

    @Test
    fun `正常口语原样返回`() {
        val src = "刚吃了碗面，有点咸。"
        assertEquals(src, NaturalTone.clean(src))
    }

    @Test
    fun `改写过头时保留原话`() {
        val src = "总之，一切都会好的。"
        val out = NaturalTone.clean(src)
        assertTrue("不能把整条回复清空", out.isNotBlank())
    }

    @Test
    fun `空输入不崩`() {
        assertEquals("", NaturalTone.clean(""))
    }
}