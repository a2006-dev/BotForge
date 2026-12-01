package com.ajx.botforge

import com.ajx.botforge.ai.ProtocolLeak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolLeakTest {

    private val leak = """
        <| | DSML | | calls>
        <| | DSML | | invoke name="run_command">
        <| | DSML | | parameter name="command" string="true">
        ls /sdcard
        </ | | invoke>
        </ | | calls>
    """.trimIndent()

    @Test
    fun `识别协议标记`() {
        assertTrue(ProtocolLeak.hit(leak))
        assertFalse(ProtocolLeak.hit("今天降温了，记得加件衣服。"))
    }

    @Test
    fun `纯协议文本整段删空`() {
        assertEquals("", ProtocolLeak.strip(leak))
    }

    @Test
    fun `标记两侧的话保留`() {
        val out = ProtocolLeak.strip("我看一眼。" + leak + "等我一下。")
        assertEquals("我看一眼。等我一下。", out)
        assertFalse(out.contains("DSML"))
        assertFalse(out.contains("run_command"))
    }

    @Test
    fun `正常文本原样返回`() {
        val src = "刚吃了碗面，有点咸。"
        assertEquals(src, ProtocolLeak.strip(src))
    }
}
