package com.ajx.botforge

import com.ajx.botforge.ai.tool.ToolSignature
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolSignatureTest {

    private fun schema(): JSONObject = JSONObject()
        .put("type", "object")
        .put(
            "properties",
            JSONObject()
                .put("cmd", JSONObject().put("type", "string").put("description", "要执行的命令"))
                .put("timeout", JSONObject().put("type", "integer").put("description", "超时秒数"))
        )
        .put("required", JSONArray().put("cmd"))

    @Test
    fun `字段行列出名字类型必填`() {
        val p = ToolSignature.parse(schema())
        assertTrue("缺 cmd：${p.fields}", p.fields.contains("cmd:string必需"))
        assertTrue("缺 timeout：${p.fields}", p.fields.contains("timeout:integer可选"))
    }

    @Test
    fun `参数说明跟着字段一起给`() {
        val p = ToolSignature.parse(schema())
        assertTrue("缺 cmd 说明：${p.notes}", p.notes.contains("cmd：要执行的命令"))
        assertTrue("缺 timeout 说明：${p.notes}", p.notes.contains("timeout：超时秒数"))
    }

    @Test
    fun `无参数工具给出明确提示`() {
        assertEquals("无参数", ToolSignature.parse(null).fields)
        assertEquals("无参数", ToolSignature.parse(JSONObject().put("type", "object")).fields)
        assertEquals("", ToolSignature.parse(null).notes)
    }

    @Test
    fun `枚举值写进字段行`() {
        val schema = JSONObject()
            .put("type", "object")
            .put(
                "properties",
                JSONObject().put(
                    "mode",
                    JSONObject()
                        .put("type", "string")
                        .put("enum", JSONArray().put("fast").put("slow"))
                )
            )
        val p = ToolSignature.parse(schema)
        assertTrue("缺枚举：${p.fields}", p.fields.contains("mode:string可选=fast|slow"))
    }

    @Test
    fun `of 把字段与说明拼成一行`() {
        val s = ToolSignature.of(schema())
        assertTrue(s, s.contains("｜") && s.contains("cmd：要执行的命令"))
    }
}
