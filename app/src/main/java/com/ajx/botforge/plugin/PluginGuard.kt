package com.ajx.botforge.plugin

import android.content.SharedPreferences
import com.ajx.botforge.data.Config

/**
 * 插件安全层（P6）
 *
 * 规划书原则：白名单必须用 openid，因为官方机器人 API 拿不到 QQ 号。
 * 黑名单不作为防线——只能挡明显滥用的，真正的安全靠白名单默认拒绝。
 *
 * 策略：
 *  - 私聊白名单为空 → 视为「未配置」，提示先加白名单
 *  - 私聊白名单非空 → 只有名单内的 openid 能执行插件
 *  - 群聊是否放行，直接读 Config.Bot.groups：用户在「群管理」里打开的那个开关
 *    就是唯一开关。曾经另存一份 plugin_allow_groups / plugin_group_enabled，
 *    但全仓库没有任何界面写这两个 key，结果群里永远提示「群聊插件功能未开启」。
 *    这里改为单一数据源。
 *  - 所有插件执行都记审计日志
 */
object PluginGuard {

    private var sp: SharedPreferences? = null

    private const val KEY_USERS = "plugin_allow_users"

    fun init(sp: SharedPreferences) {
        this.sp = sp
    }

    // ---------------------------------------------------------------- 白名单
    /** 允许执行插件的用户 openid 列表 */
    fun allowedUsers(): Set<String> =
        sp?.getStringSet(KEY_USERS, emptySet())?.toSet() ?: emptySet()

    /**
     * 允许执行插件的群 openid 列表。
     *
     * 数据源是 `Config.Bot.groups` 里 enabled=true 的群——也就是「群管理」页
     * 卡片上那个启用/停用按钮。多个机器人下同一个群取并集：群本身被放行即可，
     * 具体哪个机器人响应由各自的 groups 配置决定。
     */
    fun allowedGroups(): Set<String> =
        runCatching {
            Config.loadBots()
                .flatMap { it.groups }
                .filter { it.enabled }
                .map { it.groupOpenId.trim() }
                .filter { it.isNotEmpty() }
                .toSet()
        }.getOrDefault(emptySet())

    /** 是否至少有一个群开启了插件（只读，供 /whoami 展示） */
    val groupEnabled: Boolean
        get() = allowedGroups().isNotEmpty()

    fun addUser(openId: String) {
        val id = openId.trim()
        if (id.isEmpty()) return
        val s = allowedUsers().toMutableSet().apply { add(id) }
        sp?.edit()?.putStringSet(KEY_USERS, s)?.apply()
    }

    fun removeUser(openId: String) {
        val s = allowedUsers().toMutableSet().apply { remove(openId.trim()) }
        sp?.edit()?.putStringSet(KEY_USERS, s)?.apply()
    }

    fun check(scene: String, userOpenId: String, groupOpenId: String): String? {
        val users = allowedUsers()

        if (scene == "c2c") {
            if (users.isEmpty()) return "插件未授权：请先在设置里把自己加入插件白名单"
            return if (users.contains(userOpenId)) null else "你不在插件白名单里"
        }

        if (scene == "group") {
            val groups = allowedGroups()
            if (groups.isEmpty()) {
                return "还没有群开启插件：BotForge → 机器人 → 群管理 → 打开目标群的开关"
            }
            if (!groups.contains(groupOpenId.trim())) {
                return "本群未开启插件：请在 机器人 → 群管理 里启用本群"
            }
            return null
        }

        return "未知场景"
    }

    fun gate(scene: String, userOpenId: String, groupOpenId: String): String? {
        if (scene == "c2c") {
            if (com.ajx.botforge.data.AuthStore.isOwnerOnly(userOpenId)) return null
            return check(scene, userOpenId, groupOpenId)
        }
        if (scene == "group") {
            check(scene, userOpenId, groupOpenId)?.let { return it }
            if (!com.ajx.botforge.data.AuthStore.isPrivileged(userOpenId, groupOpenId)) {
                return com.ajx.botforge.ui.text.Txt.CMD_PLUGIN_NO_PERMISSION
            }
            return null
        }
        return com.ajx.botforge.ui.text.Txt.CMD_UNKNOWN_SCENE
    }

    fun audit(scene: String, userOpenId: String, groupOpenId: String, command: String, ok: Boolean, brief: String) {
        val who = if (scene == "group") "群 $groupOpenId / $userOpenId" else userOpenId
        val flag = if (ok) "OK " else "ERR"
        com.ajx.botforge.data.Logger.i(
            "Audit",
            "$flag [$scene] $who → /$command :: ${brief.take(80).replace("\n", " ")}"
        )
    }
}
