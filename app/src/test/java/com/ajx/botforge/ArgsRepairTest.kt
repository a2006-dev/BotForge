package com.ajx.botforge

import com.ajx.botforge.ai.tool.ArgsRepair
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArgsRepairTest {
    @Test
    fun `合法参数原样保留`() {
        val raw = """{"cmd":"ls -la /sdcard"}"""
        assertEquals(raw, ArgsRepair.forUpstream(raw))
        assertEquals("ls -la /sdcard", ArgsRepair.parse(raw)?.getString("cmd"))
    }

    @Test
    fun `尾逗号被去掉`() {
        val fixed = ArgsRepair.repair("""{"cmd":"ls","limit":10,}""")
        assertNotNull(fixed)
        assertEquals("ls", JSONObject(fixed!!).getString("cmd"))
        assertEquals(10, JSONObject(fixed).getInt("limit"))
    }

    @Test
    fun `单引号被换成双引号`() {
        val fixed = ArgsRepair.repair("""{'cmd':'echo hi'}""")
        assertNotNull(fixed)
        assertEquals("echo hi", JSONObject(fixed!!).getString("cmd"))
    }

    @Test
    fun `裸 key 被补上引号`() {
        val fixed = ArgsRepair.repair("""{cmd:"pwd"}""")
        assertNotNull(fixed)
        assertEquals("pwd", JSONObject(fixed!!).getString("cmd"))
    }

    @Test
    fun `注释被去掉`() {
        val fixed = ArgsRepair.repair(
            """
            {
              "cmd": "ls" // 列目录
            }
            """.trimIndent()
        )
        assertNotNull(fixed)
        assertEquals("ls", JSONObject(fixed!!).getString("cmd"))
    }

    @Test
    fun `字符串里的换行被转义`() {
        val fixed = ArgsRepair.repair("{\"cmd\":\"echo a\necho b\"}")
        assertNotNull(fixed)
        assertEquals("echo a\necho b", JSONObject(fixed!!).getString("cmd"))
    }

    @Test
    fun `代码围栏和前后废话被剥掉`() {
        val fixed = ArgsRepair.repair("好的，参数如下：\n```json\n{\"cmd\":\"date\"}\n```\n请执行")
        assertNotNull(fixed)
        assertEquals("date", JSONObject(fixed!!).getString("cmd"))
    }

    @Test
    fun `引号里的逗号和花括号不能被当成结构`() {
        val raw = """{"cmd":"echo '},]' ","x":1,}"""
        val fixed = ArgsRepair.repair(raw)
        assertNotNull(fixed)
        val o = JSONObject(fixed!!)
        assertEquals("echo '},]' ", o.getString("cmd"))
        assertEquals(1, o.getInt("x"))
    }

    @Test
    fun `修不好时返回 null 而不是瞎猜`() {
        assertNull(ArgsRepair.repair("""{"cmd":"""))
    }

    @Test
    fun `修不好时不伪造参数对象`() {
        assertNull(ArgsRepair.forUpstream("""{"cmd":"""))
        assertNull(ArgsRepair.forUpstream("帮我看看磁盘"))
        assertEquals("{}", ArgsRepair.forUpstream(""))
    }

    @Test
    fun `纯文本参数仍能认出字段名`() {
        assertEquals(listOf("cmd"), ArgsRepair.textualKeys("""{"cmd": "curl "https://a.com""}"""))
    }

    @Test
    fun `字符串里的裸双引号不会吃掉外层字段`() {
        val fixed = ArgsRepair.repair("""{"cmd":"curl "https://example.com/a?b=1""}""")
        assertNotNull(fixed)
        assertEquals(
            "curl \"https://example.com/a?b=1\"",
            JSONObject(fixed!!).getString("cmd")
        )
    }

    @Test
    fun `修不好时 repairable 为假`() {
        assertFalse(ArgsRepair.repairable("""{"cmd":"""))
        assertTrue(ArgsRepair.repairable("""{"cmd":"ls"}"""))
    }

    @Test
    fun `合法 JSON 原样回传不被改写`() {
        val raw = """{"cmd":"curl -H \"UA: x\" https://a.com"}"""
        assertEquals(raw, ArgsRepair.forUpstream(raw))
    }

    @Test
    fun `正则里的非法转义被改成字面量`() {
        // JSON 只认 \" \\ \/ \b \f \n \r \t \uXXXX，正则的 \s 是非法转义
        val broken = "{\"cmd\":\"grep -v '^\\s*$'\"}"
        assertNull(runCatching { JSONObject(broken) }.getOrNull())
        val fixed = ArgsRepair.forUpstream(broken)
        assertNotNull(fixed)
        assertEquals("grep -v '^\\s*$'", JSONObject(fixed!!).getString("cmd"))
    }

    @Test
    fun `修不好时的回传占位必须是合法 JSON`() {
        // 上游要求 arguments 是合法 JSON，塞原串会让整轮请求 400
        val raw = "{\"cmd\":\"grep -v '^\\s*$'\"}"
        val obj = JSONObject(ArgsRepair.unparsedPlaceholder(raw))
        assertEquals(raw, obj.getString("__unparsed_args"))
        assertTrue(obj.has("__error"))
        // 占位里不能有 cmd，否则会伪装成“缺字段”或骗过校验
        assertFalse(obj.has("cmd"))
    }

    @Test
    fun `合法 JSON 不进入修补路径也不被改写`() {
        val raw = """{"cmd":"printf \"a\nb\\c\u4e2d\""}"""
        assertEquals(raw, ArgsRepair.forUpstream(raw))
    }
    @Test
    fun `模型漏掉结尾花括号时能补齐`() {
        // 真实日志：模型发来的 cmd 里的 shell 双引号没转义，且结尾少了 }
        val raw = """{"cmd": "curl -s -m 20 \"https://news.baidu.com/\" | grep -oE '<a[^>]*>[^<]{8,40}</a>' | sed 's/<[^>]*>//g' | head -40", "timeout": 60"""
        val fixed = ArgsRepair.repair(raw)
        assertNotNull(fixed)
        val o = JSONObject(fixed!!)
        assertEquals(60, o.getInt("timeout"))
        assertTrue(o.getString("cmd").contains("news.baidu.com"))
        assertTrue(o.getString("cmd").contains("head -40"))
    }
}
