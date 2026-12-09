package com.ajx.botforge.ui.navigation

object Routes {
    const val DASHBOARD = "dashboard"
    const val BOTS = "bots"
    const val BOT_EDIT = "bots/edit"
    const val BOT_GROUPS = "bots/groups"
    const val BOT_GROUP_MEMBERS = "bots/groups/members"
    const val BOT_FRIENDS = "bots/friends"
    const val CHAT_HISTORY = "bots/history"
    const val PERSONAS = "personas"
    const val PERSONA_EDIT = "personas/edit"

    const val PERSONA_LEARNED = "personas/learned"
    const val MODEL_HUB = "models/hub"
    const val MODELS = "models"
    const val MODEL_EDIT = "models/edit"
    const val MODEL_ASSIGN = "models/assign"
    const val LOGS = "logs"
    const val SETTINGS = "settings"
    const val TTS_LOGIN = "settings/tts-login"
    const val PLUGIN_DETAIL = "plugins/detail"
    const val ABOUT = "about"
    const val PERMISSIONS = "permissions"
    const val TERMINAL = "terminal"
    const val TOOLS = "tools"
    const val TOOL_PACKAGES = "tools/packages"
    const val MEMORY = "memory"
    const val CAPABILITIES = "capabilities"
    const val AUDIT_LOG = "audit/log"
    const val TOKEN_STATS = "settings/token-stats"

    const val EXTENSIONS = "extensions"

    const val PLUGIN_MARKET = "plugin_market"

    const val EXTENSION_DETAIL = "extensions/detail"

    const val TEST_CHAT = "tools/test_chat"

    fun ttsLogin(accountId: String): String = "$TTS_LOGIN?accountId=$accountId"

    fun botEdit(id: String? = null): String =
        if (id.isNullOrEmpty()) BOT_EDIT else "$BOT_EDIT?id=$id"

    fun botGroups(botId: String): String = "$BOT_GROUPS?botId=$botId"

    fun botGroupMembers(botId: String, groupOpenId: String): String =
        "$BOT_GROUP_MEMBERS?botId=$botId&groupOpenId=$groupOpenId"

    fun botFriends(botId: String): String = "$BOT_FRIENDS?botId=$botId"

    /** 群聊传 groupOpenId，私聊传 userOpenId；title 用会话名字。 */
    fun chatHistory(botId: String, scene: String, targetId: String, title: String): String =
        "$CHAT_HISTORY?botId=$botId&scene=$scene&targetId=${java.net.URLEncoder.encode(targetId, "UTF-8")}" +
            "&title=${java.net.URLEncoder.encode(title, "UTF-8")}"

    fun personaEdit(id: String? = null): String =
        if (id.isNullOrEmpty()) PERSONA_EDIT else "$PERSONA_EDIT?id=$id"

    fun personaLearned(id: String): String = "$PERSONA_LEARNED?id=$id"

    fun modelEdit(id: String? = null): String =
        if (id.isNullOrEmpty()) MODEL_EDIT else "$MODEL_EDIT?id=$id"

    fun pluginDetail(name: String): String = "$PLUGIN_DETAIL?name=$name"

    fun extensionDetail(pluginId: String): String = "$EXTENSION_DETAIL?pluginId=$pluginId"
}
