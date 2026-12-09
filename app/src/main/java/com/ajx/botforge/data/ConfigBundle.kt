package com.ajx.botforge.data

import com.ajx.botforge.ai.tool.PackagePrefs
import com.ajx.botforge.ai.tool.PackageRegistry
import com.ajx.botforge.ai.tool.ToolPermission
import org.json.JSONArray
import org.json.JSONObject

object ConfigBundle {
    const val FORMAT = "botforge.preset"

    const val VERSION = 1

    data class Result(
        val ok: Boolean,
        val json: String = "",
        val error: String = "",
        val warnings: List<String> = emptyList(),
    )

    fun export(personaIds: List<String>? = null): Result {
        val warnings = mutableListOf<String>()
        return try {
            val personas = Config.readPersonas()
            val models = Config.readModels()

            val pArr = JSONArray()
            for (p in personas) {
                if (personaIds != null && !personaIds.contains(p.id)) continue
                pArr.put(personaJson(p))
            }
            if (personaIds != null) {
                val existing = mutableSetOf<String>()
                for (p in personas) existing.add(p.id)
                for (id in personaIds) {
                    if (!existing.contains(id)) warnings.add("人设不存在，已跳过：$id")
                }
            }

            val mArr = JSONArray()
            for (m in models) {
                mArr.put(modelJson(m))
            }

            val root = JSONObject()
            root.put("format", FORMAT)
            root.put("version", VERSION)
            root.put("exportedAt", System.currentTimeMillis())
            root.put("personas", pArr)
            root.put("models", mArr)
            root.put("packages", packagesJson(warnings))

            if (pArr.length() == 0) warnings.add("没有可导出的人设")

            Result(true, root.toString(2), warnings = warnings)
        } catch (e: Exception) {
            Result(false, error = "导出失败：${e.javaClass.simpleName} ${e.message ?: ""}")
        }
    }

    private fun personaJson(p: Config.Persona): JSONObject = JSONObject()
        .put("id", p.id)
        .put("name", p.name)
        .put("prompt", p.prompt)
        .put("tone", p.tone)
        .put("address", p.address)
        .put("memoryEnabled", p.memoryEnabled)
        .put("memoryDepth", p.memoryDepth)
        .put("temperature", p.temperature.toDouble())
        .put("maxTokens", p.maxTokens)

    private fun modelJson(m: Config.Model): JSONObject {
        val pool = JSONArray()
        for (e in m.pool) {
            pool.put(
                JSONObject()
                    .put("id", e.id)
                    .put("baseUrl", e.baseUrl)
                    .put("apiKey", "")
                    .put("model", e.model)
                    .put("note", e.note)
            )
        }
        return JSONObject()
            .put("id", m.id)
            .put("name", m.name)
            .put("baseUrl", m.baseUrl)
            .put("apiKey", "")
            .put("model", m.model)
            .put("type", m.type)
            .put("timeout", m.timeout)
            .put("maxTokens", m.maxTokens)
            .put("thinking", m.thinking)
            .put("temperature", m.temperature)
            .put("topP", m.topP)
            .put("topK", m.topK)
            .put("presencePenalty", m.presencePenalty)
            .put("frequencyPenalty", m.frequencyPenalty)
            .put("seed", m.seed)
            .put("stop", m.stop)
            .put("anthropicVersion", m.anthropicVersion)
            .put("extraHeaders", m.extraHeaders)
            .put("extraBody", m.extraBody)
            .put("pool", pool)
    }

    private fun packagesJson(warnings: MutableList<String>): JSONArray {
        val arr = JSONArray()
        for (pkg in PackageRegistry.all()) {
            if (pkg.id in PackageRegistry.ALWAYS_ON) continue
            val defaultOn = pkg.builtin
            val enabled = PackagePrefs.packageEnabled(pkg.id, defaultOn)
            var overridden = enabled != defaultOn

            val tools = JSONObject()
            for (def in pkg.defs) {
                val raw = PackagePrefs.toolPermission(pkg.id, def.tool.name) ?: continue
                val perm = parsePerm(raw)
                if (perm == null) {
                    warnings.add("权限值无效，未导出：${pkg.id}/${def.tool.name} = $raw")
                    continue
                }
                tools.put(def.tool.name, perm.name)
                overridden = true
            }
            if (!overridden) continue

            arr.put(
                JSONObject()
                    .put("id", pkg.id)
                    .put("enabled", enabled)
                    .put("tools", tools)
            )
        }
        return arr
    }

    fun importFrom(json: String): Result {
        val warnings = mutableListOf<String>()

        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            return Result(false, error = "不是合法的 JSON：${e.message ?: e.javaClass.simpleName}")
        }

        val fmt = root.optString("format")
        if (fmt != FORMAT) {
            return Result(false, error = "不是 BotForge 配置包（format=$fmt）")
        }
        val ver = root.optInt("version", -1)
        if (ver != VERSION) {
            return Result(false, error = "配置包版本不支持（version=$ver，当前支持 $VERSION）")
        }

        return try {
            Config.withWriteLock { writeInto(root, warnings) }
            Result(true, warnings = warnings)
        } catch (e: Exception) {
            Result(false, error = "导入失败：${e.javaClass.simpleName} ${e.message ?: ""}", warnings = warnings)
        }
    }

    private fun writeInto(root: JSONObject, warnings: MutableList<String>) {
        var seq = 0

        val personas = Config.readPersonas()
        val personaIds = mutableSetOf<String>()
        for (p in personas) personaIds.add(p.id)
        var addedPersonas = 0
        val pArr = root.optJSONArray("personas")
        if (pArr != null) {
            for (i in 0 until pArr.length()) {
                val o = pArr.optJSONObject(i)
                if (o == null) {
                    warnings.add("人设第 ${i + 1} 项不是对象，已跳过")
                    continue
                }
                val srcId = o.optString("id")
                if (srcId.isNotEmpty() && personaIds.contains(srcId)) {
                    warnings.add("人设已存在同 id，已跳过：$srcId")
                    continue
                }
                val name = o.optString("name").trim()
                if (name.isEmpty()) {
                    warnings.add("人设第 ${i + 1} 项没有名字，已跳过")
                    continue
                }
                seq++
                val freshId = newId("persona", seq)
                personas.add(
                    Config.Persona(
                        id = freshId,
                        name = name,
                        prompt = o.optString("prompt"),
                        tone = o.optString("tone"),
                        address = o.optString("address", "你"),
                        memoryEnabled = o.optBoolean("memoryEnabled", true),
                        memoryDepth = o.optInt("memoryDepth", 20),
                        temperature = o.optDouble("temperature", 0.8).toFloat(),
                        maxTokens = o.optInt("maxTokens", 400)
                    )
                )
                personaIds.add(freshId)
                addedPersonas++
                warnings.add("人设已重新编号：${showId(srcId)} → $freshId")
            }
        }
        if (addedPersonas > 0) Config.savePersonas(personas)

        val models = Config.readModels()
        val modelIds = mutableSetOf<String>()
        for (m in models) modelIds.add(m.id)
        var addedModels = 0
        val mArr = root.optJSONArray("models")
        if (mArr != null) {
            for (i in 0 until mArr.length()) {
                val o = mArr.optJSONObject(i)
                if (o == null) {
                    warnings.add("模型第 ${i + 1} 项不是对象，已跳过")
                    continue
                }
                val srcId = o.optString("id")
                if (srcId.isNotEmpty() && modelIds.contains(srcId)) {
                    warnings.add("模型已存在同 id，已跳过：$srcId")
                    continue
                }
                val name = o.optString("name").trim()
                if (name.isEmpty()) {
                    warnings.add("模型第 ${i + 1} 项没有名字，已跳过")
                    continue
                }
                seq++
                val freshId = newId("model", seq)
                models.add(
                    Config.Model(
                        id = freshId,
                        name = name,
                        baseUrl = o.optString("baseUrl"),

                        apiKey = o.optString("apiKey"),
                        model = o.optString("model"),
                        type = o.optString("type", "openai"),
                        timeout = o.optInt("timeout", 120),
                        maxTokens = o.optInt("maxTokens", 400),
                        pool = readPool(o.optJSONArray("pool")),
                        thinking = o.optString("thinking", "default"),
                        temperature = o.optString("temperature", ""),
                        topP = o.optString("topP", ""),
                        topK = o.optString("topK", ""),
                        presencePenalty = o.optString("presencePenalty", ""),
                        frequencyPenalty = o.optString("frequencyPenalty", ""),
                        seed = o.optString("seed", ""),
                        stop = o.optString("stop", ""),
                        anthropicVersion = o.optString("anthropicVersion", ""),
                        extraHeaders = o.optString("extraHeaders", ""),
                        extraBody = o.optString("extraBody", "")
                    )
                )
                modelIds.add(freshId)
                addedModels++
                warnings.add("模型已重新编号：${showId(srcId)} → $freshId")
            }
        }
        if (addedModels > 0) Config.saveModels(models)

        val pkgArr = root.optJSONArray("packages")
        if (pkgArr != null) {
            for (i in 0 until pkgArr.length()) {
                val o = pkgArr.optJSONObject(i)
                if (o == null) {
                    warnings.add("工具包第 ${i + 1} 项不是对象，已跳过")
                    continue
                }
                val pid = o.optString("id").trim()
                if (pid.isEmpty()) {
                    warnings.add("工具包第 ${i + 1} 项没有 id，已跳过")
                    continue
                }
                val pkg = PackageRegistry.find(pid)
                if (pkg == null) {
                    warnings.add("本机未安装该工具包，已跳过：$pid")
                    continue
                }

                if (o.has("enabled")) {
                    if (pid in PackageRegistry.ALWAYS_ON) {
                        warnings.add("工具包不可关闭，已忽略开关：$pid")
                    } else {
                        val want = o.optBoolean("enabled", true)
                        val now = PackagePrefs.packageEnabled(pid, pkg.builtin)

                        if (now != pkg.builtin) {
                            warnings.add("工具包开关已被用户设置过，未覆盖：$pid")
                        } else if (now != want) {
                            PackageRegistry.setEnabled(pid, want)
                        }
                    }
                }

                val tools = o.optJSONObject("tools")
                if (tools != null) {
                    val keys = tools.keys()
                    while (keys.hasNext()) {
                        val toolName = keys.next()
                        val raw = tools.optString(toolName)
                        val perm = parsePerm(raw)
                        if (perm == null) {
                            warnings.add("权限值无效，已跳过：$pid/$toolName = $raw")
                            continue
                        }
                        var known = false
                        for (def in pkg.defs) {
                            if (def.tool.name == toolName) {
                                known = true
                                break
                            }
                        }
                        if (!known) {
                            warnings.add("该工具包没有这个工具，已跳过：$pid/$toolName")
                            continue
                        }

                        if (PackagePrefs.toolPermission(pid, toolName) != null) {
                            warnings.add("工具权限已设置过，未覆盖：$pid/$toolName")
                            continue
                        }
                        PackageRegistry.setPermission(pid, toolName, perm)
                    }
                }
            }
        }

        if (addedPersonas == 0 && addedModels == 0 && warnings.isEmpty()) {
            warnings.add("配置包里没有人设和模型")
        }
    }

    private fun readPool(arr: JSONArray?): List<Config.PoolEntry> {
        if (arr == null) return emptyList()
        val out = mutableListOf<Config.PoolEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(
                Config.PoolEntry(
                    id = o.optString("id").ifBlank { "p$i" },
                    baseUrl = o.optString("baseUrl"),
                    apiKey = o.optString("apiKey"),
                    model = o.optString("model"),
                    note = o.optString("note")
                )
            )
        }
        return out
    }

    private fun parsePerm(raw: String?): ToolPermission? = when (raw) {
        "ALLOW" -> ToolPermission.ALLOW
        "ASK" -> ToolPermission.ASK
        "DENY" -> ToolPermission.DENY
        else -> null
    }

    private fun newId(prefix: String, seq: Int): String =
        prefix + "_" + System.currentTimeMillis().toString(36) + "_" + seq

    private fun showId(raw: String): String = raw.ifEmpty { "(无 id)" }
}
