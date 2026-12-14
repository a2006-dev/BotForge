package com.ajx.botforge.pkg

import java.io.File

enum class Runtime {
    ANDROID_SH,
    PROOT;

    companion object {
        const val WARNING_PROOT_NO_COMMANDS =
            "该包声明 runtime=proot，但它没有 commands，也没有 ui_actions，只有 AI 工具；" +
                "AI 工具当前不读 runtime，实际仍以 android_sh 方式运行。"

        fun parse(raw: String?, fallback: Runtime = ANDROID_SH): Runtime {
            if (raw == null) return fallback
            return when (raw.trim().lowercase()) {
                "proot" -> PROOT
                "android_sh", "android-sh", "android", "sh" -> ANDROID_SH
                else -> fallback
            }
        }
    }
}

fun runtimeWarnings(
    runtime: Runtime,
    hasCommands: Boolean = false,
    hasUiActions: Boolean = false
): List<String> = when {
    runtime != Runtime.PROOT -> emptyList()
    hasCommands || hasUiActions -> emptyList()
    else -> listOf(Runtime.WARNING_PROOT_NO_COMMANDS)
}

enum class Origin {
    V1_PLUGIN,
    V1_TOOL,
    V2
}

enum class PermissionTag(val tag: String, val risk: Int) {
    NETWORK("network", 1),
    STORAGE_READ("storage_read", 1),
    STORAGE_WRITE("storage_write", 2),
    SHIZUKU("shizuku", 2),
    LINUX_ROOT_CMD("linux_root_cmd", 3),
    SENSITIVE_DATA("sensitive_data", 3);

    companion object {
        fun parse(raw: String?): PermissionTag? {
            if (raw == null) return null
            val key = raw.trim().lowercase()
            if (key.isEmpty()) return null
            return PermissionTag.values().firstOrNull { it.tag == key }
        }
    }
}

data class PackageCommand(
    val command: String,
    val description: String = "",
    val usage: String = "",
    val entry: String = "main.sh",
    val timeout: Int = 15,
    val scope: List<String> = listOf("c2c"),
    val confirm: Boolean = false
) {
    val timeoutSec: Int get() = timeout.coerceIn(MIN_TIMEOUT_SEC, MAX_TIMEOUT_SEC)

    fun allows(scene: String): Boolean {
        val key = scene.trim().lowercase()
        if (key.isEmpty()) return false
        return scope.any { it.trim().lowercase() == key }
    }

    companion object {
        const val MIN_TIMEOUT_SEC = 1
        const val MAX_TIMEOUT_SEC = 120
        const val DEFAULT_TIMEOUT_SEC = 15

        val DEFAULT_SCOPE: List<String> = listOf("c2c")
    }
}

data class PackageAiTool(
    val name: String,
    val description: String = "",
    val parametersJson: String = "{}",
    val permission: String = PERMISSION_ALLOW,
    val entry: String = "run.sh"
) {
    companion object {
        const val PERMISSION_ALLOW = "ALLOW"
        const val PERMISSION_ASK = "ASK"
        const val PERMISSION_DENY = "DENY"

        fun normalizePermission(
            raw: String?,
            fallback: String = PERMISSION_ALLOW
        ): String {
            val key = raw?.trim()?.uppercase() ?: return fallback
            if (key.isEmpty()) return fallback
            return when (key) {
                PERMISSION_ALLOW -> PERMISSION_ALLOW
                PERMISSION_ASK -> PERMISSION_ASK
                PERMISSION_DENY -> PERMISSION_DENY
                else -> PERMISSION_ASK
            }
        }
    }
}

data class PackageParam(
    val name: String,
    val label: String = "",
    val type: String = TYPE_TEXT,
    val default: String = "",
    val required: Boolean = false,
    val hint: String = "",
    val options: List<String> = emptyList()
) {
    companion object {
        const val TYPE_TEXT = "text"
        const val TYPE_NUMBER = "number"
        const val TYPE_BOOLEAN = "boolean"
        const val TYPE_SELECT = "select"
    }
}

data class PackageUiAction(
    val id: String,
    val label: String = "",
    val description: String = "",
    val entry: String = "run.sh",
    val params: List<PackageParam> = emptyList(),
    val timeoutSec: Int = DEFAULT_TIMEOUT_SEC
) {
    companion object {
        const val DEFAULT_TIMEOUT_SEC = 60
    }
}

data class PermissionDecl(
    val tag: PermissionTag,
    val reason: String = ""
)

data class PackageConfigField(
    val name: String,
    val label: String = "",
    val type: String = TYPE_TEXT,
    val default: String = "",
    val required: Boolean = false,
    val hint: String = "",
    val options: List<String> = emptyList(),
    /** 选项来源。空表示用 options；"models" 表示从 App 已配置的模型里取。 */
    val source: String = ""
) {
    companion object {
        const val TYPE_TEXT = "text"
        const val TYPE_NUMBER = "number"
        const val TYPE_BOOLEAN = "boolean"
        const val TYPE_SELECT = "select"

        const val SOURCE_MODELS = "models"
    }
}

fun isValidConfigKey(name: String): Boolean {
    if (name.isEmpty()) return false
    for (ch in name) {
        val ok = ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '_'
        if (!ok) return false
    }
    return true
}

data class PackageSpec(
    val id: String,
    val name: String = "",
    val version: String = "0.0.0",
    val api: Int = CURRENT_API,
    val author: String = "",
    val description: String = "",
    val homepage: String = "",
    val license: String = "",
    val releaseDate: String = "",
    val updatedDate: String = "",
    val runtime: Runtime = Runtime.ANDROID_SH,
    val origin: Origin = Origin.V2,
    val commands: List<PackageCommand> = emptyList(),
    val aiTools: List<PackageAiTool> = emptyList(),
    val uiActions: List<PackageUiAction> = emptyList(),
    val permissions: List<PermissionDecl> = emptyList(),
    val config: List<PackageConfigField> = emptyList(),
    val category: String = "other",
    val dir: File = File(".")
) {
    val capabilities: List<String>
        get() {
            val out = ArrayList<String>(3)
            if (commands.isNotEmpty()) out.add(CAP_COMMANDS)
            if (aiTools.isNotEmpty()) out.add(CAP_AI_TOOLS)
            if (uiActions.isNotEmpty()) out.add(CAP_UI_ACTIONS)
            return out
        }

    companion object {
        const val CURRENT_API = 2

        const val CAP_COMMANDS = "指令"
        const val CAP_AI_TOOLS = "AI 工具"
        const val CAP_UI_ACTIONS = "面板"
    }
}

fun isSafePackageId(id: String): Boolean = packageIdProblem(id) == null

fun packageIdProblem(id: String): String? {
    if (id.isBlank()) return "包 id 不能为空"
    if (id != id.trim()) return "包 id 首尾不能有空白字符"
    if (id.contains('/')) return "包 id 不能包含斜杠，否则会被拼成越界路径"
    if (id.contains('\\')) return "包 id 不能包含反斜杠"
    if (id.contains("..")) return "包 id 不能包含两个连续的点"
    if (id.startsWith(".")) return "包 id 不能以点开头，会与隐藏目录混淆"
    return null
}

sealed class ApiCheck {
    object OK : ApiCheck()

    object TOO_NEW : ApiCheck()

    object LEGACY : ApiCheck()
}

fun checkApi(declared: Int, current: Int = PackageSpec.CURRENT_API): ApiCheck = when {
    declared > current -> ApiCheck.TOO_NEW
    declared < current -> ApiCheck.LEGACY
    else -> ApiCheck.OK
}
