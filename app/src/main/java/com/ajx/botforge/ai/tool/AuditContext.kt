package com.ajx.botforge.ai.tool

data class AuditContext(
    val botId: String = "",
    val scene: String = "internal",
    val userOpenId: String? = null,
    val groupOpenId: String = ""
)
