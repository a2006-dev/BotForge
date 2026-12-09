package com.ajx.botforge.plugin

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgePermissionTest {

    private fun bridge(): String {
        val candidates = listOf(
            File("src/main/java/com/ajx/botforge/plugin/PluginBridge.kt"),
            File("app/src/main/java/com/ajx/botforge/plugin/PluginBridge.kt")
        )
        val f = candidates.firstOrNull { it.exists() }
        assertTrue(
            "找不到 PluginBridge.kt，尝试过：${candidates.joinToString { it.absolutePath }}",
            f != null
        )
        return f!!.readText()
    }

    @Test
    fun `权限校验必须发生在 call 之前`() {
        val s = bridge()
        val check = s.indexOf("requiredPermission(action)")
        val call = s.indexOf("return call(ctx, action, args)")
        assertTrue("桥接里找不到权限校验", check >= 0)
        assertTrue("桥接里找不到 call 调用", call >= 0)
        assertTrue("校验必须排在实际执行之前，否则拦不住", check < call)
        assertTrue(
            "未声明权限时必须直接返回错误，不能继续执行",
            s.substring(check, call).contains("return error(")
        )
    }

    @Test
    fun `会动别人或读设备状态的 action 都要权限`() {
        val s = bridge()
        val start = s.indexOf("private fun requiredPermission")
        assertTrue("缺少 requiredPermission", start >= 0)
        val body = s.substring(start, minOf(start + 700, s.length))
        listOf(
            "\"group.kick\"",
            "\"group.mute\"",
            "\"group.recall\"",
            "\"group.join_review\"",
            "\"device.info\""
        ).forEach { action ->
            assertTrue("action $action 没有映射到权限", body.contains(action))
        }
        assertTrue(
            "这些 action 需要 sensitive_data 权限",
            body.contains("PermissionTag.SENSITIVE_DATA")
        )
    }

    @Test
    fun `v2 包与旧插件的权限声明都能读到`() {
        val s = bridge()
        val start = s.indexOf("private fun declaredPermissions")
        assertTrue("缺少 declaredPermissions", start >= 0)
        val body = s.substring(start, minOf(start + 800, s.length))
        assertTrue("没有查 v2 包的权限声明", body.contains("PluginRegistry.v2Packages()"))
        assertTrue("没有回退到旧插件的 permissions", body.contains("PluginRegistry.all()"))
        assertTrue("旧插件的字符串权限没有解析", body.contains("PermissionTag.parse"))
    }
}
