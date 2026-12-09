package com.ajx.botforge.plugin

import com.ajx.botforge.pkg.Runtime
import com.ajx.botforge.pkg.isValidConfigKey
import org.json.JSONObject
import java.io.File

data class PluginManifest(
    val id: String,
    val name: String,
    val version: String,
    val api: Int,
    val author: String,
    val description: String,
    val commands: List<PluginCommand>,
    val events: List<PluginEvent> = emptyList(),
    val config: List<PluginConfigField> = emptyList(),
    val license: String = "",
    val homepage: String = "",
    val permissions: List<String> = emptyList(),
    val runtime: Runtime = Runtime.ANDROID_SH,
    val releaseDate: String = "",
    val updatedDate: String = "",
    val installedAt: Long = 0L,
    val dir: File
) {
    companion object {
        const val CURRENT_API = 1

        fun parse(json: JSONObject, dir: File): PluginManifest? {
            return try {
                val id = json.optString("id").trim()
                val api = json.optInt("api", 0)
                if (id.isEmpty()) return null
                val cmdsArr = json.optJSONArray("commands") ?: return null
                val cmds = mutableListOf<PluginCommand>()
                for (i in 0 until cmdsArr.length()) {
                    val c = cmdsArr.getJSONObject(i)
                    val cmd = c.optString("command").trim().removePrefix("/")
                    if (cmd.isEmpty()) continue
                    cmds.add(
                        PluginCommand(
                            command = cmd.lowercase(),
                            description = c.optString("description", ""),
                            usage = c.optString("usage", "/$cmd"),
                            entry = c.optString("entry", "main.sh"),
                            timeout = c.optInt("timeout", 15).coerceIn(1, 120),
                            scope = parseScope(c),
                            confirm = c.optBoolean("confirm", false)
                        )
                    )
                }
                val cfgArr = json.optJSONArray("config")
                val cfg = mutableListOf<PluginConfigField>()
                if (cfgArr != null) {
                    for (i in 0 until cfgArr.length()) {
                        val o = cfgArr.optJSONObject(i) ?: continue
                        val key = o.optString("name").trim()
                        if (!isValidConfigKey(key)) continue
                        val opts = mutableListOf<String>()
                        val optArr = o.optJSONArray("options")
                        if (optArr != null) {
                            for (j in 0 until optArr.length()) {
                                val s = optArr.optString(j)
                                if (s.isNotEmpty()) opts.add(s)
                            }
                        }
                        cfg.add(
                            PluginConfigField(
                                name = key,
                                label = o.optString("label", key),
                                type = o.optString("type", PluginConfigField.TYPE_TEXT),
                                default = o.optString("default", ""),
                                required = o.optBoolean("required", false),
                                hint = o.optString("hint", ""),
                                options = opts
                            )
                        )
                    }
                }
                val events = parseEvents(json)
                if (cmds.isEmpty() && events.isEmpty()) return null
                val releaseDate = json.optString("releaseDate").trim()
                val updatedDate = json.optString("updatedDate").trim()
                PluginManifest(
                    id = id,
                    name = json.optString("name", id),
                    version = json.optString("version", "0.0.0"),
                    api = api,
                    author = json.optString("author", ""),
                    description = json.optString("description", ""),
                    commands = cmds,
                    events = events,
                    config = cfg,
                    license = json.optString("license", "").trim(),
                    homepage = json.optString("homepage", "").trim(),
                    permissions = parsePermissions(json),
                    runtime = Runtime.parse(json.optString("runtime", "")),
                    releaseDate = releaseDate,
                    updatedDate = updatedDate,
                    installedAt = File(dir, "plugin.json").let { f ->
                        runCatching { f.lastModified() }.getOrDefault(0L)
                    },
                    dir = dir
                )
            } catch (e: Exception) {
                null
            }
        }

        private fun parseEvents(json: JSONObject): List<PluginEvent> {
            val arr = json.optJSONArray("events") ?: return emptyList()
            val out = mutableListOf<PluginEvent>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("event").trim().lowercase()
                if (name.isEmpty()) continue
                out.add(
                    PluginEvent(
                        event = name,
                        entry = o.optString("entry", "hook.sh"),
                        timeout = o.optInt("timeout", 60).coerceIn(1, 120)
                    )
                )
            }
            return out
        }

        private fun parsePermissions(json: JSONObject): List<String> {
            val arr = json.optJSONArray("permissions") ?: return emptyList()
            val out = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.opt(i)
                val raw = when (item) {
                    is String -> item
                    is JSONObject -> item.optString("tag", "")
                    else -> ""
                }
                val tag = raw.trim()
                if (tag.isNotEmpty()) out.add(tag)
            }
            return out
        }

        private fun parseScope(c: JSONObject): List<String> {
            val arr = c.optJSONArray("scope")
            if (arr != null) {
                val out = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i).lowercase()
                    if (s.isNotEmpty()) out.add(s)
                }
                if (out.isNotEmpty()) return out
            }
            val single = c.optString("scope", "").lowercase()
            if (single == "both") return listOf("c2c", "group")
            if (single == "group") return listOf("group")
            if (single == "c2c") return listOf("c2c")
            return listOf("c2c")
        }
    }
}

data class PluginCommand(
    val command: String,
    val description: String,
    val usage: String,
    val entry: String,
    val timeout: Int,
    val scope: List<String>,
    val confirm: Boolean
) {
    fun allows(scene: String): Boolean = scope.contains(scene)
}

data class PluginEvent(
    val event: String,
    val entry: String,
    val timeout: Int
)

data class CommandGroup(
    val id: String,
    val name: String,
    val version: String,
    val commands: List<PluginCommand>,
    val description: String = ""
)

data class PluginConfigField(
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
