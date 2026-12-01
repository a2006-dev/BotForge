package com.ajx.botforge.plugin

import com.ajx.botforge.permission.PermissionGuide

/** 给工具与插件看的权限摘要，避免各处重复拼字符串。 */
object PermissionGate {

    fun summary(app: android.content.Context): String =
        PermissionGuide.summary(app)
}