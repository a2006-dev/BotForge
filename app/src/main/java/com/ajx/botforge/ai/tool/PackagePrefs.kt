package com.ajx.botforge.ai.tool
import android.content.Context
import android.content.SharedPreferences
object PackagePrefs {
    private const val FILE = "botforge_packages"
    private lateinit var sp: SharedPreferences
    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    }
    private fun ready(): Boolean = ::sp.isInitialized
    fun packageEnabled(id: String, defaultForBuiltin: Boolean): Boolean {
        if (!ready()) return defaultForBuiltin
        return sp.getBoolean("pkg_enabled_$id", defaultForBuiltin)
    }
    fun setPackageEnabled(id: String, on: Boolean) {
        if (!ready()) return
        sp.edit().putBoolean("pkg_enabled_$id", on).apply()
    }
    fun toolPermission(pkgId: String, toolName: String): String? {
        if (!ready()) return null
        return sp.getString("tool_perm_${pkgId}__$toolName", null)
    }
    fun setToolPermission(pkgId: String, toolName: String, perm: String) {
        if (!ready()) return
        sp.edit().putString("tool_perm_${pkgId}__$toolName", perm).apply()
    }
    fun clearToolPermission(pkgId: String, toolName: String) {
        if (!ready()) return
        sp.edit().remove("tool_perm_${pkgId}__$toolName").apply()
    }

    fun packageConfig(pkgId: String): Map<String, String> {
        if (!ready()) return emptyMap()
        val prefix = "pkg_cfg_${pkgId}__"
        val out = LinkedHashMap<String, String>()
        for ((k, v) in sp.all) {
            if (!k.startsWith(prefix)) continue
            val name = k.substring(prefix.length)
            if (name.isEmpty()) continue
            out[name] = v?.toString() ?: ""
        }
        return out
    }
    fun setPackageConfig(pkgId: String, key: String, value: String) {
        if (!ready()) return
        if (key.isBlank()) return
        sp.edit().putString("pkg_cfg_${pkgId}__$key", value).apply()
    }
    fun clearPackageConfig(pkgId: String, key: String) {
        if (!ready()) return
        sp.edit().remove("pkg_cfg_${pkgId}__$key").apply()
    }
    fun clearPackage(pkgId: String) {
        if (!ready()) return
        val ed = sp.edit()
        ed.remove("pkg_enabled_$pkgId")
        ed.remove("plugin_enabled_$pkgId")
        sp.all.keys.filter {
            it.startsWith("tool_perm_${pkgId}__") || it.startsWith("pkg_cfg_${pkgId}__")
        }.forEach { ed.remove(it) }
        ed.apply()
    }

    fun pluginEnabled(id: String): Boolean {
        if (!ready()) return true
        return sp.getBoolean("plugin_enabled_$id", true)
    }

    fun setPluginEnabled(id: String, on: Boolean) {
        if (!ready()) return
        sp.edit().putBoolean("plugin_enabled_$id", on).apply()
    }
}
