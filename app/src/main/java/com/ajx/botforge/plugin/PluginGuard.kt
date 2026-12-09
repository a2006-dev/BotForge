package com.ajx.botforge.plugin

import android.content.SharedPreferences

object PluginGuard {
    private var sp: SharedPreferences? = null

    private const val KEY_USERS = "plugin_allow_users"
    private const val KEY_GROUPS = "plugin_allow_groups"
    private const val KEY_GROUP_ENABLED = "plugin_group_enabled"

    fun init(sp: SharedPreferences) {
        this.sp = sp
    }

    fun allowedUsers(): Set<String> =
        sp?.getStringSet(KEY_USERS, emptySet())?.toSet() ?: emptySet()

    fun allowedGroups(): Set<String> =
        sp?.getStringSet(KEY_GROUPS, emptySet())?.toSet() ?: emptySet()

    var groupEnabled: Boolean
        get() = sp?.getBoolean(KEY_GROUP_ENABLED, false) ?: false
        set(v) { sp?.edit()?.putBoolean(KEY_GROUP_ENABLED, v)?.apply() }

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

    fun addGroup(openId: String) {
        val id = openId.trim()
        if (id.isEmpty()) return
        val s = allowedGroups().toMutableSet().apply { add(id) }
        sp?.edit()?.putStringSet(KEY_GROUPS, s)?.apply()
    }

    fun removeGroup(openId: String) {
        val s = allowedGroups().toMutableSet().apply { remove(openId.trim()) }
        sp?.edit()?.putStringSet(KEY_GROUPS, s)?.apply()
    }

    fun check(scene: String, userOpenId: String, groupOpenId: String): String? {
        val users = allowedUsers()

        if (scene == "c2c") {
            if (users.isEmpty()) return "插件未授权：请先在设置里把自己加入插件白名单"
            return if (users.contains(userOpenId)) null else "你不在插件白名单里"
        }

        if (scene == "group") {
            if (!groupEnabled) return "群聊插件功能未开启"
            val groups = allowedGroups()
            if (groups.isEmpty()) return "未配置允许的群"
            if (!groups.contains(groupOpenId)) return "本群不在插件白名单里"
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
