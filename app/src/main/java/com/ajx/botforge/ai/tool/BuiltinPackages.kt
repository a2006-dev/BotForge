package com.ajx.botforge.ai.tool
object BuiltinPackages {
    fun corePackage() = ToolPackage(
        id = "core",
        displayName = "核心",
        description = "执行命令、读写文件、自检终端环境、把文件发回当前会话。包本身不可关闭，包内每个工具仍可单独设为禁用。",
        category = "基础",
        defs = listOf(
            ToolDef(
                BuiltinTools.RunCommandTool,
                ToolPermission.ASK,
                "在本机 proot 容器内执行 shell 命令，默认需确认。可读写容器内全部文件，" +
                    "也可经 /sdcard 等挂载点读写共享存储；命令效果取决于容器权限，无法撤销。"
            ),
            ToolDef(
                BuiltinTools.ReadFileTool,
                ToolPermission.ALLOW,
                "只读：读取本应用有权访问的文本文件，不修改磁盘内容"
            ),
            ToolDef(
                BuiltinTools.WriteFileTool,
                ToolPermission.ASK,
                "写入文件，默认需确认。目标已存在且未指定追加时按覆盖处理，先截断原内容再写入，" +
                    "原内容不可恢复；路径需由调用方给出绝对路径。"
            ),
            ToolDef(
                BuiltinTools.DiagnoseTerminalTool,
                ToolPermission.ALLOW,
                "环境自检，只读并落一份诊断文件"
            ),
            ToolDef(
                BuiltinTools.SendToUserTool,
                ToolPermission.ALLOW,
                "把手机上的图片/文件发回当前 QQ 会话（send_to_user）"
            ),
            ToolDef(
                BuiltinTools.WebSearchTool,
                ToolPermission.ALLOW,
                "只读：用浏览器联网搜索并读回页面正文，不修改任何本地内容"
            ),
        )
    )
    fun systemPackage() = ToolPackage(
        id = "system",
        displayName = "系统控制",
        description = "通过 Shizuku 以 ADB 身份执行系统命令。权限很高，建议按需在本页关闭。",
        category = "高级",
        defs = listOf(
            ToolDef(
                SystemCommandTool,
                ToolPermission.ASK,
                "以 shell:2000 身份执行系统命令，可打开应用、改系统设置、模拟点击"
            ),
        )
    )
    fun devicePackage() = ToolPackage(
        id = "device",
        displayName = "设备能力",
        description = "直接读时间、位置、机型存储与权限状态，走应用内桥接，不依赖插件脚本。",
        category = "基础",
        defs = listOf(
            ToolDef(
                DeviceTools.TimeTool,
                ToolPermission.ALLOW,
                "只读：系统时间与时区"
            ),
            ToolDef(
                DeviceTools.LocationTool,
                ToolPermission.ALLOW,
                "只读：当前位置坐标，需要定位权限；结果只回给模型，不落盘"
            ),
            ToolDef(
                DeviceTools.DeviceInfoTool,
                ToolPermission.ALLOW,
                "只读：机型、系统版本、存储与应用版本"
            ),
            ToolDef(
                DeviceTools.PermissionStateTool,
                ToolPermission.ALLOW,
                "只读：查看权限开关状态"
            ),
        )
    )

    fun pluginPackage() = ToolPackage(
        id = "plugin",
        displayName = "插件",
        description = "列出并执行已安装插件。插件脚本以应用权限运行。",
        category = "扩展",
        defs = listOf(
            ToolDef(
                BuiltinTools.ListPluginsTool,
                ToolPermission.ALLOW,
                "只列出插件清单"
            ),
            ToolDef(
                BuiltinTools.RunPluginTool,
                ToolPermission.ALLOW,
                "执行第三方插件脚本，脚本拥有本应用的读写权限。" +
                    "执行前按当前会话的身份校验白名单与群权限，" +
                    "与直接发斜杠命令同一套规则；声明了需要确认的指令不会在这里跑。"
            ),
        )
    )
    fun all(): List<ToolPackage> = listOf(
        corePackage(),
        devicePackage(),
        systemPackage(),
        pluginPackage(),
    )
}
