package com.ajx.botforge.ai.tool

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class RunPluginPermissionTest {

    private fun read(rel: String): String {
        val candidates = listOf(File(rel), File("app/" + rel), File("../" + rel))
        val f = candidates.firstOrNull { it.exists() }
        assertTrue(
            "找不到 " + rel + "，试过：" + candidates.joinToString { it.absolutePath },
            f != null
        )
        return f!!.readText()
    }

    private fun blockOf(src: String, anchor: String): String {
        val start = src.indexOf(anchor)
        assertTrue("找不到 " + anchor, start >= 0)
        val body = src.substring(start)
        val end = body.indexOf("\n    }\n")
        return if (end > 0) body.substring(0, end) else body
    }

    @Test
    fun `run_plugin 不能是 ASK`() {
        val src = read("src/main/java/com/ajx/botforge/ai/tool/BuiltinPackages.kt")
        val start = src.indexOf("fun pluginPackage()")
        assertTrue("BuiltinPackages 里找不到 pluginPackage()", start >= 0)
        val scoped = blockOf(src.substring(start), "RunPluginTool")
        val head = scoped.substring(0, minOf(400, scoped.length))

        assertTrue(
            "run_plugin 设成 ASK 会让自然语言调用每次都卡在确认码，用户说一句话就弹一张卡。" +
                "实际声明：" + head,
            head.contains("ToolPermission.ALLOW")
        )
        assertTrue(
            "run_plugin 不该是 ASK 或 DENY，实际声明：" + head,
            !head.contains("ToolPermission.ASK") && !head.contains("ToolPermission.DENY")
        )
    }

    @Test
    fun `run_plugin 自己做白名单校验`() {
        val src = read("src/main/java/com/ajx/botforge/ai/tool/BuiltinTools.kt")
        val scoped = blockOf(src, "object RunPluginTool")

        assertTrue(
            "自然语言路径把 run_plugin 改成 ALLOW 后，白名单校验必须留在工具里，" +
                "否则能说话的人都能绕过斜杠命令直接跑插件。",
            scoped.contains("PluginGuard.gate(")
        )
        assertTrue(
            "指令自带 confirm 时不能绕过确认",
            scoped.contains("cmd.confirm")
        )
        assertTrue(
            "必须传 bridge，否则插件用不了 bot.info 与 reply.text",
            scoped.contains("bridgeOf(")
        )
    }

    @Test
    fun `插件清单带指令描述与匹配规则`() {
        val cb = read("src/main/java/com/ajx/botforge/qq/ContextBuilder.kt")
        val scoped = blockOf(cb, "fun pluginList()")

        assertTrue(
            "只给指令名不给描述，模型无法把用户的大白话对到指令，只能把原话推回去要斜杠。",
            scoped.contains("PROMPT_PLUGIN_CMD_DESC_FMT")
        )
        assertTrue(
            "清单后要有一句明确的匹配规则",
            scoped.contains("PROMPT_PLUGIN_MATCH_RULE")
        )
    }

    @Test
    fun `没挂工具时不给插件清单`() {
        val cb = read("src/main/java/com/ajx/botforge/qq/ContextBuilder.kt")
        val scoped = blockOf(cb, "fun systemPrompt(")

        val toolAt = scoped.indexOf("toolList(tools)")
        val pluginAt = scoped.indexOf("pluginList()")
        assertTrue("systemPrompt 里没有 pluginList()", pluginAt >= 0)
        assertTrue(
            "pluginList() 不能在 tools 判断外面，否则没挂工具时模型看到插件却叫不动 run_plugin。",
            toolAt >= 0 && pluginAt > toolAt
        )
    }
}
