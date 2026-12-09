package com.ajx.botforge.ai.tool
import com.ajx.botforge.data.Logger
enum class ToolPermission {
    ALLOW,
    ASK,
    DENY;
    companion object {
        fun parse(raw: String?, fallback: ToolPermission): ToolPermission {
            if (raw == null) return fallback
            return runCatching { valueOf(raw) }.getOrDefault(fallback)
        }
    }
}
data class ToolDef(
    val tool: Tool,
    val permission: ToolPermission = ToolPermission.ALLOW,
    val note: String = "",
)
data class ToolPackage(
    val id: String,
    val displayName: String,
    val description: String,
    val defs: List<ToolDef>,
    val builtin: Boolean = true,
    val category: String = "",
)
object PackageRegistry {
    private val packages = LinkedHashMap<String, ToolPackage>()
    val ALWAYS_ON = setOf("core")
    fun install(pkg: ToolPackage) {
        packages[pkg.id] = pkg
    }
    fun installAll(list: List<ToolPackage>) {
        list.forEach { install(it) }
    }
    fun all(): List<ToolPackage> = packages.values.toList()
    fun find(id: String): ToolPackage? = packages[id]

    fun findTool(toolName: String): Pair<ToolPackage, ToolDef>? {
        packages.values.forEach { pkg ->
            pkg.defs.firstOrNull { it.tool.name == toolName }?.let { return pkg to it }
        }
        return null
    }
    fun isEnabled(pkg: ToolPackage): Boolean {
        if (pkg.id in ALWAYS_ON) return true
        val default = pkg.builtin
        return PackagePrefs.packageEnabled(pkg.id, default)
    }
    fun setEnabled(pkgId: String, on: Boolean) {
        if (pkgId in ALWAYS_ON) {
            Logger.w("Pkg", "包 $pkgId 属于 ALWAYS_ON，忽略关闭请求")
            return
        }
        PackagePrefs.setPackageEnabled(pkgId, on)
    }
    fun permissionOf(pkg: ToolPackage, def: ToolDef): ToolPermission =
        ToolPermission.parse(PackagePrefs.toolPermission(pkg.id, def.tool.name), def.permission)
    fun setPermission(pkgId: String, toolName: String, perm: ToolPermission) {
        PackagePrefs.setToolPermission(pkgId, toolName, perm.name)
    }
    fun resetPermission(pkgId: String, toolName: String) {
        PackagePrefs.clearToolPermission(pkgId, toolName)
    }
    fun activeTools(): List<Tool> {
        val out = ArrayList<Tool>()
        packages.values.forEach { pkg ->
            if (!isEnabled(pkg)) {
                Logger.i("Pkg", "包 ${pkg.id} 已关闭，跳过 ${pkg.defs.size} 个工具")
                return@forEach
            }
            pkg.defs.forEach { def ->
                if (permissionOf(pkg, def) != ToolPermission.DENY) out.add(def.tool)
            }
        }
        return out
    }
    fun stats(): Pair<Int, Int> {
        val enabled = packages.values.count { isEnabled(it) }
        return enabled to activeTools().size
    }
    fun reset() {
        packages.clear()
    }
}
