package com.ajx.botforge.plugin

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BfpackImporterTest {

    private fun tmpRoot(): File =
        File(System.getProperty("java.io.tmpdir"), "bfpack_test_${System.nanoTime()}").apply { mkdirs() }

    private fun makeZip(target: File, vararg entries: Pair<String, String>): File {
        ZipOutputStream(target.outputStream().buffered()).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray())
                zos.closeEntry()
            }
        }
        return target
    }


    @Test
    fun `拒绝上层目录穿越`() {
        val root = tmpRoot()
        val outside = File(root.parentFile, "bfpack_escaped_${System.nanoTime()}.txt")
        val pack = makeZip(
            File(root, "evil.bfpack"),
            "../${outside.name}" to "leaked"
        )
        var threw = false
        try {
            BfpackImporter.preview(pack, root)
        } catch (e: SecurityException) {
            threw = true
        }
        assertTrue("含 ../ 的条目必须抛 SecurityException", threw)
        assertFalse("绝不能把文件写到上级目录", outside.exists())
    }

    @Test
    fun `拒绝嵌套形式穿越`() {
        val root = tmpRoot()
        val pack = makeZip(
            File(root, "evil2.bfpack"),
            "a/b/../../../bfpack_escaped2_${System.nanoTime()}.txt" to "x"
        )
        var threw = false
        try {
            BfpackImporter.preview(pack, root)
        } catch (e: SecurityException) {
            threw = true
        }
        assertTrue("a/b/../.. 也是穿越，必须拒绝", threw)
    }

    @Test
    fun `拒绝绝对路径条目`() {
        val root = tmpRoot()
        val pack = makeZip(File(root, "abs.bfpack"), "/data/local/tmp/bf_abs_test.txt" to "x")
        var threw = false
        try {
            BfpackImporter.preview(pack, root)
        } catch (e: SecurityException) {
            threw = true
        }
        assertTrue("以 / 开头的条目必须拒绝", threw)
    }


    @Test
    fun `preview 不留下临时目录`() {
        val root = tmpRoot()
        val pack = makeZip(
            File(root, "p.bfpack"),
            "plugin.json" to "{}",
            "main.sh" to "echo hi"
        )
        runCatching { BfpackImporter.preview(pack, root) }
        val leftovers = root.listFiles { f -> f.name.startsWith(".staging_") } ?: emptyArray()
        assertEquals("preview 必须清理临时目录", 0, leftovers.size)
    }


    @Test
    fun `卸载会删掉包目录`() {
        val root = tmpRoot()
        val pkg = File(root, "com.demo.rm").apply { mkdirs() }
        File(pkg, "plugin.json").writeText("{}")
        File(pkg, "main.sh").writeText("echo hi")
        assertNull("正常卸载应返回 null", BfpackImporter.uninstall(root, "com.demo.rm"))
        assertFalse("目录应被删除", pkg.exists())
    }

    @Test
    fun `卸载拒绝非法 id`() {
        val root = tmpRoot()
        assertNotNull(".. 必须拒绝", BfpackImporter.uninstall(root, ".."))
        assertNotNull("带斜杠必须拒绝", BfpackImporter.uninstall(root, "a/b"))
        assertNotNull("空串必须拒绝", BfpackImporter.uninstall(root, " "))
        assertNotNull("反斜杠路径必须拒绝", BfpackImporter.uninstall(root, "a\\b"))
    }

    @Test
    fun `卸载不存在的包给出明确原因`() {
        val root = tmpRoot()
        val e = BfpackImporter.uninstall(root, "com.not.exists")
        assertNotNull("应返回错误", e)
        assertTrue("应说明没找到，而不是静默成功", e!!.contains("没有找到"))
    }
}
