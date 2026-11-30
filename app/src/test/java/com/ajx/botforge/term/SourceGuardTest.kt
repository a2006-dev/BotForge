package com.ajx.botforge.term

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceGuardTest {

    private fun read(rel: String): String {
        val candidates = listOf(
            File("src/main/java/com/ajx/botforge/$rel"),
            File("app/src/main/java/com/ajx/botforge/$rel")
        )
        val f = candidates.firstOrNull { it.exists() }
        assertTrue(
            "找不到源文件 $rel，尝试过：${candidates.joinToString { it.absolutePath }}",
            f != null
        )
        return f!!.readText()
    }

    private val kotlinFiles = listOf(
        "term/Envelope.kt",
        "term/HiddenExec.kt",
        "term/TerminalEnvironment.kt",
        "term/TerminalSession.kt",
        "term/LinuxShell.kt",
        "ai/tool/BuiltinTools.kt"
    )

    @Test
    fun `花括号必须配平`() {
        kotlinFiles.forEach { rel ->
            val s = read(rel)
            assertEquals(
                "$rel 花括号不配平",
                s.count { it == '{' },
                s.count { it == '}' }
            )
        }
    }

    @Test
    fun `顶层只能有 package import 声明与少量顶层声明`() {
        kotlinFiles.forEach { rel ->
            val s = read(rel)
            s.lines().forEachIndexed { idx, raw ->
                val line = raw.trimEnd()
                if (line.isBlank()) return@forEachIndexed
                if (line.startsWith("package ")) return@forEachIndexed
                if (line.startsWith("import ")) return@forEachIndexed
                if (line.startsWith("//") || line.startsWith("*")) return@forEachIndexed
                if (line.startsWith("/*") || line.startsWith("*/")) return@forEachIndexed
                if (line.startsWith(" ")) return@forEachIndexed
                if (line == ") {" || line.startsWith(") :") || line.startsWith("){")) {
                    return@forEachIndexed
                }
                val ok = line == "}" ||
                    line.startsWith("object ") ||
                    line.startsWith("class ") ||
                    line.startsWith("data class ") ||
                    line.startsWith("fun ") ||
                    line.startsWith("val ") ||
                    line.startsWith("internal ") ||
                    line.startsWith("@")
                assertTrue(
                    "$rel:${idx + 1} 出现可疑的顶层行（很可能是缩进被吃掉，函数掉出了 object）：\n  $line",
                    ok
                )
            }
        }
    }

    @Test
    fun `object 声明后必须有配对的收尾`() {
        val special = listOf("term/Envelope.kt", "term/HiddenExec.kt", "term/TerminalEnvironment.kt")
        special.forEach { rel ->
            val lines = read(rel).lines().map { it.trimEnd() }
            val start = lines.indexOfFirst { it.startsWith("object ") }
            assertTrue("$rel 找不到顶层 object", start >= 0)
            val last = lines.lastOrNull { it.isNotBlank() }
            assertEquals("$rel 最后一行应该是 object 的收尾括号", "}", last)
        }
    }

    @Test
    fun `行尾不允许出现连续两个引号`() {
        kotlinFiles.forEach { rel ->
            read(rel).lines().forEachIndexed { idx, raw ->
                val line = raw.trimEnd()
                if (line.endsWith("\"\"")) {
                    val suspicious = !line.contains("(") || !line.contains(")")
                    assertTrue(
                        "$rel:${idx + 1} 行尾连续引号，疑似笔误：\n  $line",
                        !suspicious
                    )
                }
            }
        }
    }

    @Test
    fun `Envelope 与 HiddenExec 的协议常量保持一致`() {
        val hidden = read("term/HiddenExec.kt")
        assertTrue(
            "HiddenExec 的就绪标记应从 Envelope 取，避免两处硬编码漂移",
            hidden.contains("Envelope.READY_MARKER")
        )
        assertTrue(
            "HiddenExec 不应再自带一份 end 标记常量",
            !hidden.contains("const val END_PREFIX")
        )
    }

    @Test
    fun `使用 Composable 的函数必须带 @Composable 注解`() {
        val files = listOf(
            "ui/screens/SettingsScreen.kt",
            "ui/screens/DashboardScreen.kt",
            "ui/components/Buttons.kt",
            "ui/components/Layout.kt"
        )
        val composableCall = Regex(
            "\\b(Column|Row|Box|Spacer|Surface|LazyColumn|LazyRow|" +
            "SettingGroup|ThemeRow|SwitchRow|ActionRow|TrackSwitch|" +
            "PageTopBar|SettingDivider|SectionHeader|SmallButton|" +
            "PrimaryButton|DangerButton|StatusHero|AttentionCard)\\s*\\("
        )
        files.forEach { rel ->
            val lines = read(rel).lines()
            lines.forEachIndexed { i, raw ->
                val m = Regex("^(?:private\\s+)?fun\\s+(\\w+)").find(raw) ?: return@forEachIndexed
                val name = m.groupValues[1]
                var depth = 0
                var started = false
                var j = i + 1
                while (j < lines.size) {
                    depth += lines[j].count { it == '{' } - lines[j].count { it == '}' }
                    if (lines[j].contains('{')) started = true
                    if (started && depth <= 0) break
                    j++
                }
                val body = lines.subList(i + 1, minOf(j + 1, lines.size)).joinToString("\n")
                val cleaned = body
                    .replace(Regex("//[^\\n]*"), "")
                    .replace(Regex("\"([^\"\\\\]|\\\\.)*\""), "\"\"")
                if (!composableCall.containsMatchIn(cleaned)) return@forEachIndexed

                var k = i - 1
                var ann: String? = null
                while (k >= 0) {
                    val t = lines[k].trim()
                    if (t.isEmpty()) { k--; continue }
                    ann = t
                    break
                }
                assertEquals(
                    "$rel:${i + 1} 函数 $name 调用了 Composable 却没有 @Composable 注解" +
                        "（上一行是 ${ann ?: "文件开头"}）",
                    "@Composable",
                    ann
                )
            }
        }
    }
}
