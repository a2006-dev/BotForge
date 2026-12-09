package com.ajx.botforge.plugin

import com.ajx.botforge.permission.PermissionGuide

object PermissionGate {
    fun summary(app: android.content.Context): String =
        PermissionGuide.summary(app)
}
