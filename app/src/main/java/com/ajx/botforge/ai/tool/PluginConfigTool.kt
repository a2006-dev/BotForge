package com.ajx.botforge.ai.tool

import com.ajx.botforge.data.AuthStore
import com.ajx.botforge.data.Config
import com.ajx.botforge.plugin.PluginRegistry
import com.ajx.botforge.pkg.PackageConfigField
import org.json.JSONArray
import org.json.JSONObject

/**
 * 读写插件配置。
 *
 * 插件不再提供 /guard 这类斜杠命令后，配置只能靠对话改。这里把 plugin.json 里声明的
 * config 字段直接暴露给模型：键名、类型、默认值、可选值都来自插件自己的清单，
 * 不在宿主里另抄一份，插件改了清单这里自动跟着变。
 *
 * 只限主人：插件配置影响整机所有群，不是某个群友能决定的事。
 */
object PluginConfigTool {
    private fun ownerOnly(ctx: AuditContext): String? {
        val uid = ctx.userOpenId.orEmpty()
        if (uid.isEmpty()) return "拿不到当前用户身份，无法确认是主人，插件配置不改。"
        if (!AuthStore.isOwnerOnly(uid)) {
            return "插件配置只有主人能改。你不是主人，这次不改。"
        }
        return null
    }

    private data class Pkg(val id: String, val name: String, val fields: List<PackageConfigField>)

    /** 收集所有声明了 config 的插件。v1 走 PluginManifest，v2 走 PackageSpec。 */
    private fun packages(): List<Pkg> {
        val out = ArrayList<Pkg>()
        for (m in runCatching { PluginRegistry.all() }.getOrDefault(emptyList())) {
            if (m.config.isEmpty()) continue
            val fields = m.config.map {
                PackageConfigField(
                    name = it.name,
                    label = it.label,
                    type = it.type,
                    default = it.default,
                    required = it.required,
                    hint = it.hint,
                    options = it.options
                )
            }
            out.add(Pkg(m.id, m.name.ifBlank { m.id }, fields))
        }
        for (s in runCatching { PluginRegistry.v2Packages() }.getOrDefault(emptyList())) {
            if (s.config.isEmpty()) continue
            out.add(Pkg(s.id, s.name.ifBlank { s.id }, s.config))
        }
        return out.distinctBy { it.id }
    }

    private fun Pkg.toJson(): JSONObject {
        val arr = JSONArray()
        val current = PackagePrefs.packageConfig(id)
        for (f in fields) {
            val o = JSONObject()
                .put("name", f.name)
                .put("label", f.label.ifBlank { f.name })
                .put("type", f.type)
                .put("current", current[f.name] ?: f.default)
            if (f.default.isNotEmpty()) o.put("default", f.default)
            if (f.hint.isNotEmpty()) o.put("hint", f.hint)
            if (f.options.isNotEmpty()) o.put("options", JSONArray(f.options))
            arr.put(o)
        }
        return JSONObject()
            .put("id", id)
            .put("name", name)
            .put("fields", arr)
    }

    object ListTool : Tool {
        override val name = "list_plugin_config"
        override val description =
            "列出所有声明了配置项的插件，以及每项的类型、默认值和当前值。" +
                "用户问某个插件现在怎么配的、能调哪些项时用它。" +
                "只有主人能调用；不是主人会失败。"
        override val parameters: JSONObject = noParams()
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            ownerOnly(ctx)?.let { return ToolResult.fail(it) }
            val list = packages()
            if (list.isEmpty()) return ToolResult.ok("当前没有插件声明可配置项。")
            val sb = StringBuilder("可配置的插件共 ${list.size} 个：\n")
            for (p in list) {
                sb.append("\n[${p.id}] ${p.name}\n")
                val cur = PackagePrefs.packageConfig(p.id)
                for (f in p.fields) {
                    val now = cur[f.name] ?: f.default
                    sb.append("  ${f.name} = ${now.ifEmpty { "（空）" }}")
                    sb.append("  <${f.type}")
                    if (f.options.isNotEmpty()) sb.append(": " + f.options.joinToString("/"))
                    sb.append(">")
                    val label = f.label.ifBlank { f.name }
                    if (label != f.name) sb.append("  $label")
                    if (f.hint.isNotEmpty()) sb.append(" — ${f.hint}")
                    sb.append("\n")
                }
            }
            sb.append("\n改动用 set_plugin_config，package 用方括号里的 id，key 用左边的名字。")
            return ToolResult.ok(sb.toString().trim())
        }
    }

    object SetTool : Tool {
        override val name = "set_plugin_config"
        override val description =
            "修改某个插件的一项配置并立即生效。用户说「把群管的禁言时长改成 30 分钟」" +
                "「违禁词加上某某」这类话时用它，不要让用户自己去设置页翻。" +
                "**只有主人能改**，不是主人会失败。package 与 key 必须先用 list_plugin_config 查到，" +
                "不要自己编键名；类型不匹配会失败并说明原因。"
        override val parameters: JSONObject = JSONObject()
            .put("type", "object")
            .put(
                "properties",
                JSONObject()
                    .put(
                        "package",
                        JSONObject().put("type", "string")
                            .put("description", "插件 id，例如 botforge-guard")
                    )
                    .put(
                        "key",
                        JSONObject().put("type", "string")
                            .put("description", "配置项名，例如 MUTE_SECONDS")
                    )
                    .put(
                        "value",
                        JSONObject().put("type", "string")
                            .put("description", "新值。布尔填 true/false，数字直接填数字")
                    )
            )
            .put("required", JSONArray().put("package").put("key").put("value"))
        /**
         * 选中模型后，把地址/密钥/模型名/超时写进插件声明过的键。
         *
         * 只碰 fields 里真实存在的项：不同插件的键名可能不一样，硬写会塞进无关配置。
         */
        private fun applyModel(pluginId: String, fields: List<PackageConfigField>, m: Config.Model) {
            val map = mapOf(
                "LLM_BASE_URL" to m.baseUrl,
                "LLM_API_KEY" to m.apiKey,
                "LLM_MODEL" to m.model,
                "LLM_TIMEOUT" to m.timeout.toString(),
                "LLM_MAX_TOKENS" to m.maxTokens.toString()
            )
            for (f in fields) {
                val v = map[f.name] ?: continue
                PackagePrefs.setPackageConfig(pluginId, f.name, v)
            }
        }

        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            ownerOnly(ctx)?.let { return ToolResult.fail(it) }
            val pkgId = args.optString("package").trim()
            val key = args.optString("key").trim()
            if (pkgId.isEmpty()) return ToolResult.fail("没有给出插件 id")
            if (key.isEmpty()) return ToolResult.fail("没有给出配置项名")

            val pkg = packages().firstOrNull { it.id.equals(pkgId, ignoreCase = true) }
                ?: return ToolResult.fail(
                    "没有「$pkgId」这个可配置插件。可配置的有：" +
                        packages().joinToString("、") { it.id }.ifEmpty { "（无）" }
                )
            val field = pkg.fields.firstOrNull { it.name.equals(key, ignoreCase = true) }
                ?: return ToolResult.fail(
                    "插件 ${pkg.id} 没有「$key」这个配置项。可改的有：" +
                        pkg.fields.joinToString("、") { it.name }
                )

            val raw = args.opt("value")?.toString() ?: ""
            val v = raw.trim()

            // 按清单声明的类型校验，错了就说清该填什么，不让模型反复试。
            when (field.type) {
                PackageConfigField.TYPE_BOOLEAN -> {
                    val ok = v.lowercase() in setOf("true", "false", "1", "0", "on", "off", "开", "关", "是", "否")
                    if (!ok) return ToolResult.fail("「${field.name}」是布尔项，只能填 true 或 false，收到「$v」")
                }
                PackageConfigField.TYPE_NUMBER -> {
                    if (v.toLongOrNull() == null && v.toDoubleOrNull() == null) {
                        return ToolResult.fail("「${field.name}」是数字项，收到「$v」不是数字")
                    }
                }
                PackageConfigField.TYPE_SELECT -> {
                    if (field.source == PackageConfigField.SOURCE_MODELS) {
                        // 按 id / 名字 / 模型名任一匹配，用户说「换成 xxx」就能直接用。
                        val models = Config.loadModels()
                        val hit = models.firstOrNull {
                            it.id.equals(v, true) || it.name.equals(v, true) || it.model.equals(v, true)
                        } ?: return ToolResult.fail(
                            "没有叫「$v」的模型。已配置的有：" +
                                models.joinToString("、") { it.name.ifBlank { it.model } }
                        )
                        val before = PackagePrefs.packageConfig(pkg.id)[field.name] ?: field.default
                        PackagePrefs.setPackageConfig(pkg.id, field.name, hit.id)
                        applyModel(pkg.id, pkg.fields, hit)
                        return ToolResult.ok(
                            "${pkg.name} 的 ${field.name}：$before → ${hit.name.ifBlank { hit.model }}" +
                                "（地址、密钥、模型名、超时已一并更新）"
                        )
                    }
                    if (field.options.isNotEmpty() && v !in field.options) {
                        return ToolResult.fail(
                            "「${field.name}」只能取：" + field.options.joinToString("、") + "，收到「$v」"
                        )
                    }
                }
            }

            val before = PackagePrefs.packageConfig(pkg.id)[field.name] ?: field.default
            PackagePrefs.setPackageConfig(pkg.id, field.name, v)
            val after = PackagePrefs.packageConfig(pkg.id)[field.name] ?: v
            return ToolResult.ok("${pkg.name} 的 ${field.name}：$before → $after")
        }
    }
}