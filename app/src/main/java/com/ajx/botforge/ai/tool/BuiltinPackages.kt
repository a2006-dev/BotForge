package com.ajx.botforge.ai.tool
object BuiltinPackages {
    fun corePackage() = ToolPackage(
        id = "core",
        displayName = "核心",
        description = "执行命令、读写文件、自检终端环境、把文件发回当前会话。关掉这一包，机器人只剩聊天。",
        category = "基础",
        defs = listOf(
            ToolDef(
                BuiltinTools.RunCommandTool,
                ToolPermission.ALLOW,
                "在 proot 容器里执行 shell 命令"
            ),
            ToolDef(
                BuiltinTools.ReadFileTool,
                ToolPermission.ALLOW,
                "读取手机上任意可访问的文本文件"
            ),
            ToolDef(
                BuiltinTools.WriteFileTool,
                ToolPermission.ALLOW,
                "写入或覆盖文件，会改动磁盘内容"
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
                ToolPermission.ASK,
                "执行第三方插件脚本，脚本拥有本应用的读写权限"
            ),
        )
    )
    fun all(): List<ToolPackage> = listOf(
        corePackage(),
        systemPackage(),
        pluginPackage(),
    )
}
