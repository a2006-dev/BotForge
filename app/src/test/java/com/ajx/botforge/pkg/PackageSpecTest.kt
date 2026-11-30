package com.ajx.botforge.pkg

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PackageSpecTest {


    @Test
    fun `runtime 解析 proot`() {
        assertEquals(Runtime.PROOT, Runtime.parse("proot"))
        assertEquals("大小写与首尾空白都应宽容", Runtime.PROOT, Runtime.parse("  PROOT  "))
    }

    @Test
    fun `runtime 解析 android_sh`() {
        assertEquals(Runtime.ANDROID_SH, Runtime.parse("android_sh"))
        assertEquals("连字符写法同样接受", Runtime.ANDROID_SH, Runtime.parse("android-sh"))
    }

    @Test
    fun `runtime 未知值回落 android_sh`() {
        assertEquals("null 应回落默认", Runtime.ANDROID_SH, Runtime.parse(null))
        assertEquals("乱写应回落默认", Runtime.ANDROID_SH, Runtime.parse("wasm"))
        assertEquals("空串应回落默认", Runtime.ANDROID_SH, Runtime.parse("   "))
        assertEquals(
            "显式指定 fallback 时应尊重它",
            Runtime.PROOT,
            Runtime.parse("nonsense", Runtime.PROOT)
        )
    }


    @Test
    fun `权限标签字符串往返一致`() {
        PermissionTag.values().forEach { tag ->
            assertEquals(
                "标签 ${tag.name} 的字符串应能解析回自身",
                tag,
                PermissionTag.parse(tag.tag)
            )
            assertEquals(
                "标签字符串应大小写无关",
                tag,
                PermissionTag.parse("  " + tag.tag.uppercase() + " ")
            )
        }
    }

    @Test
    fun `未知权限标签返回 null 而不抛异常`() {
        assertNull(PermissionTag.parse("teleport"))
        assertNull(PermissionTag.parse(""))
        assertNull(PermissionTag.parse("   "))
        assertNull(PermissionTag.parse(null))
    }


    @Test
    fun `权限风险值都在 0 到 3 之间`() {
        PermissionTag.values().forEach { tag ->
            assertTrue(
                "标签 ${tag.name} 的 risk=${tag.risk} 越界",
                tag.risk in 0..3
            )
        }
    }

    @Test
    fun `高危权限的风险值不低于 2`() {
        listOf(
            PermissionTag.STORAGE_WRITE,
            PermissionTag.LINUX_ROOT_CMD,
            PermissionTag.SENSITIVE_DATA
        ).forEach { tag ->
            assertTrue(
                "标签 ${tag.name} 的 risk 应大于等于 2，实际 ${tag.risk}",
                tag.risk >= 2
            )
        }
        assertTrue(
            "linux_root_cmd 与 sensitive_data 应是最高的 3 档",
            PermissionTag.LINUX_ROOT_CMD.risk == 3 && PermissionTag.SENSITIVE_DATA.risk == 3
        )
        assertTrue(
            "只读类权限应低于写类",
            PermissionTag.STORAGE_READ.risk < PermissionTag.STORAGE_WRITE.risk
        )
    }


    @Test
    fun `反向域名风格的包 id 合法`() {
        assertTrue(isSafePackageId("com.example.hello"))
        assertTrue("短 id 也应合法", isSafePackageId("a"))
        assertTrue("带短横线应合法", isSafePackageId("com.example.hello-world"))
        assertTrue("中文 id 不在禁止列表内", isSafePackageId("示例.包"))
        assertNull(packageIdProblem("com.example.hello"))
    }

    @Test
    fun `含上级目录引用的包 id 非法`() {
        assertFalse(isSafePackageId("../evil"))
        assertFalse("尾部带 .. 同样非法", isSafePackageId("evil/.."))
        assertFalse(isSafePackageId(".."))
    }

    @Test
    fun `含路径分隔符或空白的包 id 非法`() {
        assertFalse("斜杠", isSafePackageId("a/b"))
        assertFalse("反斜杠", isSafePackageId("a\\b"))
        assertFalse("空串", isSafePackageId(""))
        assertFalse("纯空白", isSafePackageId("   "))
        assertFalse("以点开头的隐藏名", isSafePackageId(".hidden"))
        assertFalse("首尾空白", isSafePackageId(" hello"))
    }


    @Test
    fun `非法包 id 给出非空中文原因`() {
        val bads = listOf("", "   ", "a/b", "a\\b", "../evil", ".hidden", " hello", "evil..x")
        bads.forEach { bad ->
            val reason = packageIdProblem(bad)
            assertNotNull("id=[$bad] 应给出失败原因", reason)
            val text = reason ?: ""
            assertTrue("id=[$bad] 的原因不能是空白", text.isNotBlank())
            assertTrue(
                "id=[$bad] 的原因应是中文，便于直接显示给用户：$text",
                text.any { it.code > 127 }
            )
        }
    }


    @Test
    fun `指令超时被钳到 1 到 120 秒`() {
        assertEquals(1, PackageCommand(command = "a", timeout = 0).timeoutSec)
        assertEquals(1, PackageCommand(command = "a", timeout = -30).timeoutSec)
        assertEquals(120, PackageCommand(command = "a", timeout = 999).timeoutSec)
        assertEquals(45, PackageCommand(command = "a", timeout = 45).timeoutSec)
        assertEquals(
            "边界值本身不能被改",
            120,
            PackageCommand(command = "a", timeout = 120).timeoutSec
        )
        assertEquals(
            "默认值应落在合法区间",
            PackageCommand.DEFAULT_TIMEOUT_SEC,
            PackageCommand(command = "a").timeoutSec
        )
    }


    @Test
    fun `指令只允许群聊时不响应私聊`() {
        val onlyGroup = PackageCommand(command = "ping", scope = listOf("group"))
        assertTrue("群聊应允许", onlyGroup.allows("group"))
        assertFalse("私聊不应允许", onlyGroup.allows("c2c"))

        val both = PackageCommand(command = "ping", scope = listOf("c2c", "group"))
        assertTrue(both.allows("c2c"))
        assertTrue(both.allows("group"))
        assertTrue("大小写宽容", both.allows("GROUP"))

        assertFalse("空场景不应命中", both.allows(""))
        assertFalse("未知场景不应命中", both.allows("channel"))

        val defaultScope = PackageCommand(command = "ping")
        assertTrue("默认只私聊", defaultScope.allows("c2c"))
        assertFalse("默认不响应群聊", defaultScope.allows("group"))
    }


    @Test
    fun `api 版本比对分出三种结局`() {
        assertEquals(ApiCheck.OK, checkApi(2, 2))
        assertEquals(ApiCheck.TOO_NEW, checkApi(3, 2))
        assertEquals(ApiCheck.LEGACY, checkApi(1, 2))
        assertEquals(
            "默认与本模型当前版本比对",
            ApiCheck.OK,
            checkApi(PackageSpec.CURRENT_API)
        )
        assertEquals(
            "比当前模型新一档必须判 TOO_NEW",
            ApiCheck.TOO_NEW,
            checkApi(PackageSpec.CURRENT_API + 1)
        )
    }


    @Test
    fun `能力标签随三类能力的有无变化`() {
        val onlyCommands = PackageSpec(
            id = "com.example.cmd",
            commands = listOf(PackageCommand(command = "hello"))
        )
        assertTrue(onlyCommands.capabilities.contains(PackageSpec.CAP_COMMANDS))
        assertFalse(onlyCommands.capabilities.contains(PackageSpec.CAP_AI_TOOLS))
        assertFalse(onlyCommands.capabilities.contains(PackageSpec.CAP_UI_ACTIONS))

        val onlyTools = PackageSpec(
            id = "com.example.tools",
            aiTools = listOf(PackageAiTool(name = "lookup"))
        )
        assertFalse(onlyTools.capabilities.contains(PackageSpec.CAP_COMMANDS))
        assertTrue(onlyTools.capabilities.contains(PackageSpec.CAP_AI_TOOLS))
        assertFalse(onlyTools.capabilities.contains(PackageSpec.CAP_UI_ACTIONS))

        val onlyPanels = PackageSpec(
            id = "com.example.panel",
            uiActions = listOf(PackageUiAction(id = "run"))
        )
        assertEquals(
            "只有面板时应只报面板",
            listOf(PackageSpec.CAP_UI_ACTIONS),
            onlyPanels.capabilities
        )

        val everything = PackageSpec(
            id = "com.example.all",
            commands = listOf(PackageCommand(command = "hello")),
            aiTools = listOf(PackageAiTool(name = "lookup")),
            uiActions = listOf(PackageUiAction(id = "run"))
        )
        assertEquals(
            "三类齐备时顺序固定为 指令、AI工具、面板",
            listOf(
                PackageSpec.CAP_COMMANDS,
                PackageSpec.CAP_AI_TOOLS,
                PackageSpec.CAP_UI_ACTIONS
            ),
            everything.capabilities
        )

        val empty = PackageSpec(id = "com.example.empty")
        assertTrue("三类全空时不应有任何能力标签", empty.capabilities.isEmpty())
    }


    @Test
    fun `commands 为空的纯 ai 工具包可以构造`() {
        val spec = PackageSpec(
            id = "com.example.aitools",
            name = "纯 AI 工具包",
            aiTools = listOf(
                PackageAiTool(
                    name = "weather",
                    description = "查天气",
                    parametersJson = "{\"type\":\"object\"}",
                    permission = PackageAiTool.PERMISSION_ASK
                )
            )
        )

        assertTrue("v2 不强制 commands 非空，这是任务书 2.1 的核心要求", spec.commands.isEmpty())
        assertEquals(1, spec.aiTools.size)
        assertEquals("weather", spec.aiTools[0].name)
        assertEquals(PackageAiTool.PERMISSION_ASK, spec.aiTools[0].permission)
        assertEquals(
            "没有 commands 也应有能力标签，否则包列表页会显示成空壳",
            listOf(PackageSpec.CAP_AI_TOOLS),
            spec.capabilities
        )
        assertEquals("默认原产地是 v2", Origin.V2, spec.origin)
    }


    @Test
    fun `包 id 通过校验后才可拼进目录`() {
        val root = File("/tmp/bf_pkg_root")
        val ok = File(root, "com.example.hello")
        assertTrue("合法 id 拼出的路径应是它的直接子目录", ok.parentFile == root)

        val bad = packageIdProblem("../evil")
        assertNotNull("非法 id 必须在拼路径之前被拦下", bad)

        assertTrue("拒绝理由不能是空白", (bad ?: "").isNotBlank())
    }


    @Test
    fun `权限按风险降序排列可行`() {
        val decls = listOf(
            PermissionDecl(PermissionTag.NETWORK, "联网取数据"),
            PermissionDecl(PermissionTag.LINUX_ROOT_CMD, "执行 root 命令"),
            PermissionDecl(PermissionTag.STORAGE_WRITE, "写入下载目录")
        )
        val sorted = decls.sortedByDescending { it.tag.risk }
        assertEquals(PermissionTag.LINUX_ROOT_CMD, sorted[0].tag)
        assertEquals(PermissionTag.STORAGE_WRITE, sorted[1].tag)
        assertEquals(PermissionTag.NETWORK, sorted[2].tag)
        assertEquals("最低风险项应等于 network 的档位", 1, sorted[2].tag.risk)
    }


    @Test
    fun `未知权限值回落为 ask 而不是 allow`() {
        assertEquals(
            "小写 deny 应在归一化后正确识别为 DENY，而不是当成未知值",
            PackageAiTool.PERMISSION_DENY,
            PackageAiTool.normalizePermission("deny")
        )
        assertEquals(
            "带空格的 ASK 应在归一化后正确识别",
            PackageAiTool.PERMISSION_ASK,
            PackageAiTool.normalizePermission("ASK ")
        )
        assertEquals(
            "无法识别的档位必须回落 ASK",
            PackageAiTool.PERMISSION_ASK,
            PackageAiTool.normalizePermission("MAYBE")
        )
        assertEquals(
            "疑似新版档位也只能按 ASK 保守处理",
            PackageAiTool.PERMISSION_ASK,
            PackageAiTool.normalizePermission("CONFIRM")
        )
        assertEquals(
            "中文「允许」不是合法档位，不能因此直接放行",
            PackageAiTool.PERMISSION_ASK,
            PackageAiTool.normalizePermission("允许")
        )
        assertEquals(
            "三档本身也要逐字确认没有被改坏",
            PackageAiTool.PERMISSION_ALLOW,
            PackageAiTool.normalizePermission("allow")
        )
    }


    @Test
    fun `权限解析前做大小写与首尾空白归一化`() {
        val expectations = listOf(
            "ASK" to PackageAiTool.PERMISSION_ASK,
            "ask" to PackageAiTool.PERMISSION_ASK,
            " Ask " to PackageAiTool.PERMISSION_ASK,
            "\tAsK\n" to PackageAiTool.PERMISSION_ASK,
            "allow" to PackageAiTool.PERMISSION_ALLOW,
            "  ALLOW  " to PackageAiTool.PERMISSION_ALLOW,
            "Deny" to PackageAiTool.PERMISSION_DENY,
            " dEnY " to PackageAiTool.PERMISSION_DENY
        )
        expectations.forEach { (raw, want) ->
            assertEquals("raw=[$raw] 应归一为 $want", want, PackageAiTool.normalizePermission(raw))
        }
    }


    @Test
    fun `权限为空时才使用包声明的默认值`() {
        assertEquals(
            "null（字段缺失）应使用 fallback",
            PackageAiTool.PERMISSION_ALLOW,
            PackageAiTool.normalizePermission(null)
        )
        assertEquals(
            "空串等同缺失，应使用 fallback",
            PackageAiTool.PERMISSION_ALLOW,
            PackageAiTool.normalizePermission("")
        )
        assertEquals(
            "纯空白等同缺失，应使用 fallback",
            PackageAiTool.PERMISSION_ALLOW,
            PackageAiTool.normalizePermission("   ")
        )
        assertEquals(
            "fallback 可被调用方覆盖，且缺失时确实尊重它",
            PackageAiTool.PERMISSION_DENY,
            PackageAiTool.normalizePermission(null, PackageAiTool.PERMISSION_DENY)
        )
        assertEquals(
            "认不出的值不受 fallback 影响，一律 ASK：否则把 fallback 传成 ALLOW 就又漏了",
            PackageAiTool.PERMISSION_ASK,
            PackageAiTool.normalizePermission("nonsense", PackageAiTool.PERMISSION_ALLOW)
        )
        assertEquals(
            "PackageAiTool 的构造默认值仍是 ALLOW，即「作者没写这一栏」的历史语义不变",
            PackageAiTool.PERMISSION_ALLOW,
            PackageAiTool(name = "lookup").permission
        )
    }


    @Test
    fun `v1 的 timeoutSec 迁移后不丢值`() {
        assertEquals(
            "默认值必须与 v1 保持一致，否则迁移本身就会改变行为",
            60,
            PackageUiAction.DEFAULT_TIMEOUT_SEC
        )
        assertEquals(
            "未声明时取默认",
            PackageUiAction.DEFAULT_TIMEOUT_SEC,
            PackageUiAction(id = "run").timeoutSec
        )
        assertEquals(
            "作者声明的值必须原样保留",
            20,
            PackageUiAction(id = "run", timeoutSec = 20).timeoutSec
        )
        assertEquals(
            "copy 等派生操作也不该把它弄丢",
            20,
            PackageUiAction(id = "run", timeoutSec = 20).copy(label = "改个名").timeoutSec
        )
        assertEquals(
            "模型层不做钳制：存的是声明原值，钳制是执行层的策略",
            0,
            PackageUiAction(id = "run", timeoutSec = 0).timeoutSec
        )
    }


    @Test
    fun `声明 proot 但没有 commands 会产出未生效警告`() {
        val warnings = runtimeWarnings(Runtime.PROOT, hasCommands = false)
        assertEquals("这种包必须且只产出一条警告", 1, warnings.size)
        val text = warnings[0]
        assertTrue("警告必须点名 proot：$text", text.contains("proot"))
        assertTrue(
            "警告必须说明实际仍以 android_sh 运行，否则用户会以为包根本跑不起来：$text",
            text.contains("android_sh")
        )
        assertTrue(
            "警告必须是中文，能直接显示给用户：$text",
            text.any { it.code > 127 }
        )
        assertTrue(
            "警告要点明是「没有 commands」这个前提，而不是笼统说不支持：$text",
            text.contains("commands")
        )
        assertEquals(
            "文案常量与函数输出应同源，避免改一处漏一处",
            Runtime.WARNING_PROOT_NO_COMMANDS,
            text
        )
    }


    @Test
    fun `proot 包有 commands 时不再产出警告`() {
        assertTrue(
            "commands 已按 runtime 分流，声明 proot 是有效的，不该再告警",
            runtimeWarnings(Runtime.PROOT, hasCommands = true).isEmpty()
        )
        assertTrue(
            "ui_actions 已按 runtime 分流，只有面板动作的 proot 包不该再告警",
            runtimeWarnings(Runtime.PROOT, hasCommands = false, hasUiActions = true).isEmpty()
        )
    }


    @Test
    fun `runtime 为 android_sh 时不产出警告`() {
        assertTrue(
            "android_sh 是默认运行方式，不该打扰用户",
            runtimeWarnings(Runtime.ANDROID_SH).isEmpty()
        )
        assertTrue(
            "android_sh 且没有 commands 时同样安静：告警只针对 proot 无效声明",
            runtimeWarnings(Runtime.ANDROID_SH, hasCommands = false).isEmpty()
        )
        assertTrue(
            "默认构造的 spec 也应安静：默认 runtime 是 android_sh",
            runtimeWarnings(PackageSpec(id = "com.example.x").runtime).isEmpty()
        )
    }


    @Test
    fun `config 不是能力标签`() {
        val onlyConfig = PackageSpec(
            id = "com.example.cfg",
            config = listOf(PackageConfigField(name = "API_KEY", label = "密钥"))
        )
        assertTrue(
            "只声明 config 不应产生任何能力标签",
            onlyConfig.capabilities.isEmpty()
        )
        assertEquals(1, onlyConfig.config.size)
    }

    @Test
    fun `配置项类型常量与 v1 同名常量取值一致`() {
        assertEquals("text", PackageConfigField.TYPE_TEXT)
        assertEquals("number", PackageConfigField.TYPE_NUMBER)
        assertEquals("boolean", PackageConfigField.TYPE_BOOLEAN)
        assertEquals("select", PackageConfigField.TYPE_SELECT)
    }


    @Test
    fun `配置项名字必须是环境变量安全的`() {
        assertTrue(isValidConfigKey("API_KEY"))
        assertTrue(isValidConfigKey("a1"))
        assertTrue(isValidConfigKey("_"))
        assertTrue("大小写都要保留，不能悄悄转成小写", isValidConfigKey("ApiKey"))

        assertFalse(isValidConfigKey(""))
        assertFalse("连字符不是变量名字符", isValidConfigKey("API-KEY"))
        assertFalse("点不能进变量名", isValidConfigKey("api.key"))
        assertFalse("空格不能进变量名", isValidConfigKey("API KEY"))

        assertFalse("中文名字能过 v1 却读不到，必须在这里就拦住", isValidConfigKey("密钥"))
        assertFalse("全角字符同样不行", isValidConfigKey("API＿KEY"))
    }
}
