package com.ajx.botforge

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentLoopTailGuardTest {

    private fun readAgentLoop(): String {
        val candidates = listOf(
            File("src/main/java/com/ajx/botforge/ai/tool/AgentLoop.kt"),
            File("app/src/main/java/com/ajx/botforge/ai/tool/AgentLoop.kt")
        )
        val f = candidates.firstOrNull { it.exists() }
        assertTrue(
            "找不到 AgentLoop.kt，尝试过：${candidates.joinToString { it.absolutePath }}",
            f != null
        )
        return f!!.readText()
    }

    private fun sectionAfterTail(src: String): String {
        val marker = "val tail = buildString {"
        val at = src.indexOf(marker)
        assertTrue("AgentLoop 里找不到 `$marker`，收尾约束可能被改名或删除", at >= 0)
        return src.substring(at)
    }

    @Test
    fun `收尾约束必须真的送进对话`() {
        val body = sectionAfterTail(readAgentLoop())

        val injected = body.contains("\"role\", \"system\"") ||
            body.contains("\"role\",\"system\"")
        assertTrue(
            "tail 构造后必须作为 system 消息 put 进 msgs，否则收尾轮看不到约束",
            injected
        )

        assertTrue(
            "system 消息的 content 必须是 tail 本身，不能换个拼凑字符串糊过去",
            body.contains("\"content\", tail")
        )
    }

    @Test
    fun `收尾约束必须包含禁止谎报完成`() {
        val src = readAgentLoop()
        val body = sectionAfterTail(src)

        assertTrue("缺少轮数上限说明", body.contains("轮数已达上限"))
        assertTrue("缺少按人设口吻说的要求", body.contains("别写成工作报告"))
        assertTrue("缺少禁止谎报完成的硬性要求", body.contains("别声称"))
    }

    @Test
    fun `收尾轮失败时必须提示模型交代失败原因`() {
        val body = sectionAfterTail(readAgentLoop())
        assertTrue(
            "lastFailed 分支应要求模型交代失败原因，否则用户只看到一句「已完成」",
            body.contains("lastFailed") && body.contains("什么原因")
        )
    }

    @Test
    fun `回复正文不再拼审计括号`() {
        val src = readAgentLoop()
        assertTrue(
            "正文尾部不该再出现「本轮 N 次工具调用失败：… 状态：…」这类审计括号",
            !src.contains("statusSuffix") && !src.contains("AGENT_STATUS_")
        )
        assertTrue(
            "失败说明必须判断模型是否已提到，避免重复贴",
            src.contains("mentionFailure") || src.contains("mentionsFailure") ||
                src.contains("retellFailure")
        )
    }

    @Test
    fun `预审提示必须并进 system 而不是插在 user 之后`() {
        val src = readAgentLoop()
        val putUser = src.indexOf("\"role\", \"user\")")
        assertTrue("找不到 user 消息的插入点", putUser >= 0)
        val preHint = src.indexOf("val systemFull")
        assertTrue("预审结果应合成到 system 里", preHint >= 0 && preHint < putUser)
        assertTrue(
            "不应再在 user 之后追加 system 消息盛放预审",
            !src.contains("content\", preHint)")
        )
    }

    @Test
    fun `复审驳回时必须给出可调用的工具名`() {
        val src = readAgentLoop()
        assertTrue(
            "驳回后要让模型这一轮真的去调工具，得把工具名塞进提示",
            src.contains("POST_REVIEW_SYSTEM,") && src.contains("toolMap.keys.joinToString")
        )
    }

    @Test
    fun `收尾轮仍然带着工具定义`() {
        val src = readAgentLoop()
        val m = Regex("""(?:private|internal)\s+fun\s+callOnce\(""").find(src)
        assertTrue("找不到 callOnce", m != null)
        val idx = m?.range?.first ?: -1
        val seg = src.substring(idx)
        assertTrue(
            "callOnce 不应无条件剥离 tools：部分反代在末尾才给工具",
            seg.contains("if (tools != null && tools.length() > 0)")
        )
    }


    @Test
    fun `主题必须经由 botColors 取色`() {
        val themeDir = listOf(
            File("src/main/java/com/ajx/botforge/ui"),
            File("app/src/main/java/com/ajx/botforge/ui")
        ).firstOrNull { it.exists() }
        assertTrue("找不到 ui 源码目录", themeDir != null)

        val oldConsts = listOf(
            "Bg0", "Bg1", "Bg2", "Bg3", "Bg4",
            "TextHigh", "TextMid", "TextLow", "TextInverse",
            "BrandPressed", "BrandDisabled", "BrandGhost",
            "LineStrong", "Scrim"
        )
        val offenders = mutableListOf<String>()

        themeDir!!.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".kt") }
            .forEach { f ->
                if (f.parentFile?.name == "theme") return@forEach
                val text = f.readText()
                oldConsts.forEach { c ->
                    val re = Regex(
                        "\\bimport\\s+\\S+\\.ui\\.theme\\." +
                            Regex.escape(c) + "\\s*$",
                        RegexOption.MULTILINE
                    )
                    if (re.containsMatchIn(text)) {
                        offenders += f.name + " -> " + c
                    }
                }
            }

        assertEquals(
            "以下文件仍在 import 编译期色值常量，浅色主题下不会变色：" +
                offenders.joinToString(", "),
            0,
            offenders.size
        )
    }

    @Test
    fun `环境事实断言必须被识别为编造`() {
        assertTrue(com.ajx.botforge.ai.tool.AgentLoop.claimsFacts("目录里只有个 .cache"))
        assertTrue(com.ajx.botforge.ai.tool.AgentLoop.claimsFacts("能看 HeyBox、Scan"))
        assertTrue(com.ajx.botforge.ai.tool.AgentLoop.claimsFacts("pid 19902"))
    }

    @Test
    fun `假设与未查询不该被误判`() {
        assertEquals(false, com.ajx.botforge.ai.tool.AgentLoop.claimsFacts("如果目录里没有，我再查"))
        assertEquals(false, com.ajx.botforge.ai.tool.AgentLoop.claimsFacts("我还没有去查"))
        assertEquals(false, com.ajx.botforge.ai.tool.AgentLoop.claimsFacts("可能不在这个目录"))
    }

    @Test
    fun `已删除的 Color_kt 不应被重新加回来`() {
        val candidates = listOf(
            File("src/main/java/com/ajx/botforge/ui/theme/Color.kt"),
            File("app/src/main/java/com/ajx/botforge/ui/theme/Color.kt")
        )
        assertEquals(
            "Color.kt 已并入 Tokens.kt 的 Dark/Light 两套。" +
                "重新加回来会让「页面直接吃编译期色值」的老毛病立刻复发。",
            false,
            candidates.any { it.exists() }
        )
    }
}