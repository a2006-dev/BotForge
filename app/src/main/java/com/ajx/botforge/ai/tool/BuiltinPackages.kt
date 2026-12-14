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

    fun groupPackage() = ToolPackage(
        id = "group",
        displayName = "群管理",
        description = "直接按名字管群：查人、禁言、移出群、刷新昵称表，" +
            "以及调整本群的机器人行为（是否必须 @、回复概率、免打扰时段等）。" +
            "不需要用户提供 openid，也不需要用户去发斜杠命令。",
        category = "群聊",
        defs = listOf(
            ToolDef(
                GroupAdminTools.WhoIsTool,
                ToolPermission.ALLOW,
                "只读：按名字查群成员，返回 openid 与称呼"
            ),
            ToolDef(
                GroupAdminTools.SyncNicksTool,
                ToolPermission.ALLOW,
                "只读：向 QQ 拉一次群成员列表来补昵称。" +
                    "该接口需要开放平台白名单，未开放时会失败并说明原因"
            ),
            ToolDef(
                GroupConfigTool.GetTool,
                ToolPermission.ALLOW,
                "只读：查看本群的机器人配置（启用、必须 @、回复概率、免打扰时段等）。限主人或管理员。"
            ),
            ToolDef(
                GroupConfigTool.SetTool,
                ToolPermission.ALLOW,
                "修改本群的机器人配置并立即生效。限主人或管理员，只能改当前群。"
            ),
            ToolDef(
                GroupAdminTools.MuteTool,
                ToolPermission.ASK,
                "禁言群成员，默认需确认。按名字指定，重名时不猜、直接失败。\n" +
                    "影响：被禁言的人在这段时间内不能发言，到期自动解除。\n" +
                    "要求：机器人必须是群管理员，且开放平台已开通禁言接口。"
            ),
            ToolDef(
                GroupAdminTools.KickTool,
                ToolPermission.ASK,
                "把群成员移出群，默认需确认。按名字指定，重名时不猜、直接失败。\n" +
                    "影响：不可撤销，被移出的人会看到提示，需要重新申请入群。\n" +
                    "要求：机器人必须是群管理员。"
            ),
        )
    )

    fun settingsPackage() = ToolPackage(
        id = "settings",
        displayName = "设置",
        description = "让用户用说话的方式改设置和改自己的人设，不用去设置页翻。" +
            "只开放白名单内的项，敏感凭据不在这条路径上。",
        category = "基础",
        defs = listOf(
            ToolDef(
                SettingsTool.ListTool,
                ToolPermission.ALLOW,
                "只读：列出可改设置项与现值"
            ),
            ToolDef(
                SettingsTool.SetTool,
                ToolPermission.ASK,
                "修改一项设置并立即生效，默认需确认。\n" +
                    "只接受白名单内的 key，超出取值范围的请求会失败并返回允许范围。\n" +
                    "不包含模型密钥、令牌、机器人凭据这类敏感项，它们不在这条路径上。"
            ),
            ToolDef(
                PersonaTool.GetTool,
                ToolPermission.ALLOW,
                "只读：查看当前人设（名字、称呼、语气、记忆深度）。限主人。"
            ),
            ToolDef(
                PersonaTool.SetTool,
                ToolPermission.ALLOW,
                "改当前人设并立即生效：名字、称呼、语气、人设正文、记忆开关与深度、温度。限主人。"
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
                    "与插件执行同一套权限规则；声明了需要确认的指令不会在这里跑。"
            ),
            ToolDef(
                PluginConfigTool.ListTool,
                ToolPermission.ALLOW,
                "只读：列出插件声明的配置项与当前值。限主人。"
            ),
            ToolDef(
                PluginConfigTool.SetTool,
                ToolPermission.ASK,
                "修改一项插件配置并立即生效，默认需确认。\n" +
                    "影响：改动对整机所有群生效，不是只影响当前群。\n" +
                    "限制：只有主人能改；键名与类型取自插件清单，写错会失败并说明原因。"
            ),
        )
    )
    fun all(): List<ToolPackage> = listOf(
        corePackage(),
        devicePackage(),
        groupPackage(),
        settingsPackage(),
        systemPackage(),
        pluginPackage(),
    )
}
