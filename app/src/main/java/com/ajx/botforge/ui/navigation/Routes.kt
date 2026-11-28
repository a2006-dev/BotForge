package com.ajx.botforge.ui.navigation

/**
 * 全站路由表。所有页面均为 Compose 单 Activity 内的路由，
 * 与 Manifest 中保留的空壳 Activity 无冲突。
 */
object Routes {
    const val DASHBOARD = "dashboard"
    const val BOTS = "bots"
    const val BOT_EDIT = "bots/edit"
    const val BOT_GROUPS = "bots/groups"
    const val PERSONAS = "personas"
    const val PERSONA_EDIT = "personas/edit"
    const val MODELS = "models"
    const val MODEL_EDIT = "models/edit"
    const val LOGS = "logs"
    const val SETTINGS = "settings"
    const val PLUGINS = "plugins"
    const val PLUGIN_DETAIL = "plugins/detail"
    const val ABOUT = "about"
    /** 主人绑定与管理员管理。 */
    const val PERMISSIONS = "permissions"
    /** 内置 Linux 终端。 */
    const val TERMINAL = "terminal"
    /** 工具列表页（插件/工具包安装）。 */
    const val TOOLS = "tools"
    /** 工具包权限管理：包开关与单工具 ALLOW/ASK/DENY。 */
    const val TOOL_PACKAGES = "tools/packages"
    /** 记忆管理：按会话列出本地记忆文件、预览与清理。 */
    const val MEMORY = "memory"
    /**
     * 能力清单：只读查看当前有哪些包、每个包里有哪些工具、各自什么权限档。
     *
     * 与 [TOOL_PACKAGES] 分工：那一页负责改（开关包、切权限），本页只负责看。
     */
    const val CAPABILITIES = "capabilities"
    /**
     * 工具调用审计日志：时间、工具名、调用来源、决策与参数摘要。
     *
     * 只读页，不提供清理与导出入口；清理仍走 AuditStore.prune 自动过期。
     */
    const val AUDIT_LOG = "audit/log"

    /**
     * 扩展中心：把两个分立入口（插件、工具包）合成一个页面。
     *
     * 它只负责「说清楚两者区别 + 给入口」，实际管理仍在各自页里，
     * 避免与 PluginScreen / ToolPackageScreen 形成两份真相。
     */
    const val EXTENSIONS = "extensions"

    /**
     * 单个扩展的详情页：只读摊开一个插件的清单字段与指令列表。
     *
     * 与 [PLUGIN_DETAIL] 分开：那一页管「插件包」的安装与文件，
     * 本页只按 id 读 [com.ajx.botforge.plugin.PluginRegistry] 里的现有条目，不做任何写操作。
     */
    const val EXTENSION_DETAIL = "extensions/detail"

    /**
     * 应用内试聊页：选定人设 + 模型 + 是否带工具，直接在 App 内测试对话与工具调用。
     *
     * 不需要配置 QQ 机器人，也不需要切出 App。
     */
    const val TEST_CHAT = "tools/test_chat"

    /** 带机器人 id 的编辑页路由，id 为空表示新建。 */
    fun botEdit(id: String? = null): String =
        if (id.isNullOrEmpty()) BOT_EDIT else "$BOT_EDIT?id=$id"

    fun botGroups(botId: String): String = "$BOT_GROUPS?botId=$botId"

    fun personaEdit(id: String? = null): String =
        if (id.isNullOrEmpty()) PERSONA_EDIT else "$PERSONA_EDIT?id=$id"

    fun modelEdit(id: String? = null): String =
        if (id.isNullOrEmpty()) MODEL_EDIT else "$MODEL_EDIT?id=$id"

    fun pluginDetail(name: String): String = "$PLUGIN_DETAIL?name=$name"

    fun extensionDetail(pluginId: String): String = "$EXTENSION_DETAIL?pluginId=$pluginId"
}