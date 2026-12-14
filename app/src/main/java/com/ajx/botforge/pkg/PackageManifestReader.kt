package com.ajx.botforge.pkg

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

sealed class ReadResult {
    data class Success(
        val spec: PackageSpec,
        val warnings: List<String> = emptyList()
    ) : ReadResult()

    data class Failure(val reason: String) : ReadResult()
}

object PackageManifestReader {
    const val MANIFEST_JSON = "manifest.json"

    const val PLUGIN_JSON = "plugin.json"

    const val TOOL_JSON = "tool.json"

    private const val RUN_ACTION_ID = "run"

    private const val DEFAULT_ENTRY_SH = "main.sh"
    private const val DEFAULT_ENTRY_RUN = "run.sh"

    private class ManifestException(message: String) : Exception(message)

    fun read(dir: File): ReadResult {
        if (!dir.exists()) return ReadResult.Failure("包目录不存在：${dir.name}")
        if (!dir.isDirectory) return ReadResult.Failure("${dir.name} 不是目录，无法作为包读取")

        val manifestFile = File(dir, MANIFEST_JSON)
        val pluginFile = File(dir, PLUGIN_JSON)
        val toolFile = File(dir, TOOL_JSON)

        val primary = when {
            manifestFile.isFile -> manifestFile
            pluginFile.isFile -> pluginFile
            toolFile.isFile -> toolFile
            else -> return ReadResult.Failure(
                "目录里没有 $MANIFEST_JSON，也没有 $PLUGIN_JSON 或 $TOOL_JSON，" +
                    "无法判断这是什么格式的包。"
            )
        }

        val warnings = ArrayList<String>(4)

        val shadowed = listOf(manifestFile, pluginFile, toolFile)
            .filter { it.isFile && it.name != primary.name }
            .map { it.name }
        if (shadowed.isNotEmpty()) {
            warnings.add(
                "目录里同时存在 ${primary.name} 与 ${shadowed.joinToString("、")}，" +
                    "已按 ${primary.name} 读取，另一份请删掉以免混淆。"
            )
        }

        val json = try {
            JSONObject(primary.readText())
        } catch (e: Exception) {
            return ReadResult.Failure("${primary.name} 不是合法 JSON：${e.message ?: "未知原因"}")
        }

        val parsed = try {
            when (primary.name) {
                MANIFEST_JSON -> parseV2(json, dir)
                PLUGIN_JSON -> parseV1Plugin(json, dir)
                else -> parseV1Tool(json, dir)
            }
        } catch (e: ManifestException) {
            return ReadResult.Failure(e.message ?: "清单解析失败")
        } catch (e: Exception) {
            return ReadResult.Failure("解析 ${primary.name} 时出错：${e.message ?: "未知原因"}")
        }

        val idProblem = packageIdProblem(parsed.spec.id)
        if (idProblem != null) {
            return ReadResult.Failure("包 id 不合法（${parsed.spec.id}）：$idProblem")
        }

        when (checkApi(parsed.spec.api, PackageSpec.CURRENT_API)) {
            ApiCheck.TOO_NEW -> return ReadResult.Failure(
                "这个包要求协议 v${parsed.spec.api}，当前只支持到 v${PackageSpec.CURRENT_API}。" +
                    "请更新 BotForge 后再装。"
            )
            ApiCheck.LEGACY -> warnings.add(
                "该包使用旧协议 v${parsed.spec.api}，已按兼容模式读取；" +
                    "建议作者升级到 v${PackageSpec.CURRENT_API}。"
            )
            ApiCheck.OK -> Unit
        }

        if (parsed.spec.commands.isEmpty() &&
            parsed.spec.aiTools.isEmpty() &&
            parsed.spec.uiActions.isEmpty()
        ) {
            return ReadResult.Failure(
                "这个包没有任何能力：commands、ai_tools、ui_actions 三类都是空的。"
            )
        }

        val spec = parsed.spec.copy(
            permissions = parsed.spec.permissions.sortedByDescending { it.tag.risk }
        )

        return ReadResult.Success(spec, warnings + parsed.warnings)
    }

    private class Parsed(val spec: PackageSpec, val warnings: List<String>)

    private fun parseV2(json: JSONObject, dir: File): Parsed {
        val id = json.optString("id").trim()
        if (id.isEmpty()) throw ManifestException("$MANIFEST_JSON 缺少 id 字段")

        val warnings = ArrayList<String>(4)

        val commands = readCommands(json.optJSONArray("commands"))
        val aiTools = readAiTools(json.optJSONArray("ai_tools"))
        val uiActions = readUiActions(json.optJSONArray("ui_actions"))
        val permissions = readPermissions(json.optJSONArray("permissions"), warnings)
        val config = readConfig(json.optJSONArray("config"), warnings)

        val runtime = Runtime.parse(json.optString("runtime", ""))

        warnings.addAll(
            runtimeWarnings(
                runtime,
                hasCommands = commands.isNotEmpty(),
                hasUiActions = uiActions.isNotEmpty()
            )
        )

        val spec = PackageSpec(
            id = id,
            name = json.optString("name", id).ifBlank { id },
            version = json.optString("version", "0.0.0").ifBlank { "0.0.0" },
            api = json.optInt("api", PackageSpec.CURRENT_API),
            author = json.optString("author", ""),
            description = json.optString("description", ""),
            homepage = json.optString("homepage", ""),
            license = json.optString("license", ""),
            releaseDate = json.optString("releaseDate").trim(),
            updatedDate = json.optString("updatedDate").trim(),
            category = com.ajx.botforge.plugin.Category.normalize(json.optString("category", "")),
            runtime = runtime,
            origin = Origin.V2,
            commands = commands,
            aiTools = aiTools,
            uiActions = uiActions,
            permissions = permissions,
            config = config,
            dir = dir
        )
        return Parsed(spec, warnings)
    }

    private fun parseV1Plugin(json: JSONObject, dir: File): Parsed {
        val id = json.optString("id").trim()
        if (id.isEmpty()) throw ManifestException("$PLUGIN_JSON 缺少 id 字段")

        val arr = json.optJSONArray("commands")
            ?: throw ManifestException("$PLUGIN_JSON 缺少 commands 数组")

        val commands = readCommands(arr)
        if (commands.isEmpty()) {
            throw ManifestException(
                "$PLUGIN_JSON 里没有一条有效指令。纯 AI 工具包请改用 $MANIFEST_JSON 描述。"
            )
        }

        val warnings = mutableListOf<String>()
        warnings.add("这是 v1 指令包，已按兼容模式导入；建议迁移到 $MANIFEST_JSON。")

        val config = readConfig(json.optJSONArray("config"), warnings)

        val spec = PackageSpec(
            id = id,
            name = json.optString("name", id).ifBlank { id },
            version = json.optString("version", "0.0.0").ifBlank { "0.0.0" },
            api = json.optInt("api", 1),
            author = json.optString("author", ""),
            description = json.optString("description", ""),
            runtime = Runtime.parse(json.optString("runtime", "")),
            origin = Origin.V1_PLUGIN,
            commands = commands,
            config = config,
            dir = dir
        )
        return Parsed(spec, warnings)
    }

    private fun parseV1Tool(json: JSONObject, dir: File): Parsed {
        val id = json.optString("id").trim()
        if (id.isEmpty()) throw ManifestException("$TOOL_JSON 缺少 id 字段")

        val displayName = json.optString("name", id).ifBlank { id }
        val entry = json.optString("entry", DEFAULT_ENTRY_RUN).ifBlank { DEFAULT_ENTRY_RUN }
        val params = readParams(json.optJSONArray("params"))
        val timeoutSec = json.optInt("timeoutSec", PackageUiAction.DEFAULT_TIMEOUT_SEC)

        val action = PackageUiAction(
            id = RUN_ACTION_ID,
            label = displayName,
            description = json.optString("description", ""),
            entry = entry,
            params = params,
            timeoutSec = timeoutSec
        )

        val warnings = mutableListOf<String>()
        warnings.add("这是 v1 工具包，已按兼容模式导入为一条面板动作；建议迁移到 $MANIFEST_JSON。")
        if (json.optBoolean("risky", false)) {
            warnings.add("该包在原 $TOOL_JSON 里声明了 risky，启用前请确认它要做什么。")
        }
        warnings.add(
            "v1 工具包已按 proot 迁移为一条面板动作，仍由工具页执行；" +
                "执行前需要先用 设置 → 终端环境 完成初始化。"
        )

        val spec = PackageSpec(
            id = id,
            name = displayName,
            version = json.optString("version", "0.0.0").ifBlank { "0.0.0" },
            api = json.optInt("api", 1),
            author = json.optString("author", ""),
            description = json.optString("description", ""),
            homepage = json.optString("homepage", ""),
            license = json.optString("license", ""),
            runtime = Runtime.PROOT,
            origin = Origin.V1_TOOL,
            uiActions = listOf(action),
            dir = dir
        )
        return Parsed(spec, warnings)
    }

    private fun readCommands(arr: JSONArray?): List<PackageCommand> {
        if (arr == null) return emptyList()
        val out = ArrayList<PackageCommand>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i)
            if (o == null) continue
            val raw = o.optString("command").trim().removePrefix("/").trim()
            if (raw.isEmpty()) continue
            val name = raw.lowercase()
            out.add(
                PackageCommand(
                    command = name,
                    description = o.optString("description", ""),
                    usage = o.optString("usage", "/$name"),
                    entry = o.optString("entry", DEFAULT_ENTRY_SH).ifBlank { DEFAULT_ENTRY_SH },
                    timeout = o.optInt("timeout", PackageCommand.DEFAULT_TIMEOUT_SEC),
                    scope = readScope(o),
                    confirm = o.optBoolean("confirm", false)
                )
            )
        }
        return out
    }

    private fun readScope(o: JSONObject): List<String> {
        val arr = o.optJSONArray("scope")
        if (arr != null) {
            val out = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim().lowercase()
                if (s.isNotEmpty()) out.add(s)
            }
            if (out.isNotEmpty()) return out
        }
        return when (o.optString("scope", "").trim().lowercase()) {
            "both" -> listOf("c2c", "group")
            "group" -> listOf("group")
            "c2c" -> listOf("c2c")
            else -> PackageCommand.DEFAULT_SCOPE
        }
    }

    private fun readAiTools(arr: JSONArray?): List<PackageAiTool> {
        if (arr == null) return emptyList()
        val out = ArrayList<PackageAiTool>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name").trim()
            if (name.isEmpty()) continue
            val params = o.opt("parameters")
            out.add(
                PackageAiTool(
                    name = name,
                    description = o.optString("description", ""),
                    parametersJson = if (params == null) "{}" else params.toString(),
                    permission = PackageAiTool.normalizePermission(o.optString("permission")),
                    entry = o.optString("entry", DEFAULT_ENTRY_RUN).ifBlank { DEFAULT_ENTRY_RUN }
                )
            )
        }
        return out
    }

    private fun readUiActions(arr: JSONArray?): List<PackageUiAction> {
        if (arr == null) return emptyList()
        val out = ArrayList<PackageUiAction>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val actionId = o.optString("id").trim()
            if (actionId.isEmpty()) continue
            out.add(
                PackageUiAction(
                    id = actionId,
                    label = o.optString("label", actionId).ifBlank { actionId },
                    description = o.optString("description", ""),
                    entry = o.optString("entry", DEFAULT_ENTRY_RUN).ifBlank { DEFAULT_ENTRY_RUN },
                    params = readParams(o.optJSONArray("params")),
                    timeoutSec = o.optInt(
                        "timeoutSec",
                        PackageUiAction.DEFAULT_TIMEOUT_SEC
                    )
                )
            )
        }
        return out
    }

    private fun readParams(arr: JSONArray?): List<PackageParam> {
        if (arr == null) return emptyList()
        val out = ArrayList<PackageParam>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name").trim()
            if (name.isEmpty()) continue
            val opts = ArrayList<String>()
            val optArr = o.optJSONArray("options")
            if (optArr != null) {
                for (k in 0 until optArr.length()) {
                    val v = optArr.optString(k)
                    if (v.isNotEmpty()) opts.add(v)
                }
            }
            out.add(
                PackageParam(
                    name = name,
                    label = o.optString("label", name).ifBlank { name },
                    type = o.optString("type", PackageParam.TYPE_TEXT).ifBlank { PackageParam.TYPE_TEXT },
                    default = o.optString("default", ""),
                    required = o.optBoolean("required", false),
                    hint = o.optString("hint", ""),
                    options = opts,
                    source = o.optString("source", "")
                )
            )
        }
        return out
    }

    private fun readConfig(
        arr: JSONArray?,
        warnings: MutableList<String>
    ): List<PackageConfigField> {
        if (arr == null) return emptyList()
        val out = ArrayList<PackageConfigField>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i)
            if (o == null) {
                continue
            }
            val name = o.optString("name").trim()
            if (name.isEmpty()) continue
            if (!isValidConfigKey(name)) {
                warnings.add(
                    "忽略了配置项 $name：名字会拼进环境变量 BF_CFG_<name>，" +
                        "只能由字母、数字、下划线组成。"
                )
                continue
            }
            val opts = ArrayList<String>()
            val optArr = o.optJSONArray("options")
            if (optArr != null) {
                for (k in 0 until optArr.length()) {
                    val v = optArr.optString(k)
                    if (v.isNotEmpty()) opts.add(v)
                }
            }
            out.add(
                PackageConfigField(
                    name = name,
                    label = o.optString("label", name).ifBlank { name },
                    type = o.optString("type", PackageConfigField.TYPE_TEXT)
                        .ifBlank { PackageConfigField.TYPE_TEXT },
                    default = o.optString("default", ""),
                    required = o.optBoolean("required", false),
                    hint = o.optString("hint", ""),
                    options = opts,
                    source = o.optString("source", "")
                )
            )
        }
        return out
    }

    private fun readPermissions(arr: JSONArray?, warnings: MutableList<String>): List<PermissionDecl> {
        if (arr == null) return emptyList()
        val out = ArrayList<PermissionDecl>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i)
            val rawTag = if (obj != null) obj.optString("tag") else arr.optString(i)
            val tag = PermissionTag.parse(rawTag)
            if (tag == null) {
                val shown = rawTag.trim().ifEmpty { "#$i" }
                warnings.add("忽略了无法识别的权限标签：$shown")
                continue
            }
            out.add(PermissionDecl(tag = tag, reason = obj?.optString("reason", "") ?: ""))
        }
        return out
    }
}
