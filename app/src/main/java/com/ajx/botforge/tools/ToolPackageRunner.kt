package com.ajx.botforge.tools
import android.content.Context
import com.ajx.botforge.term.TerminalEnvironment
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
object ToolPackageRunner {
    const val API_VERSION = 1
    fun dir(context: Context): File =
        File(context.filesDir, "plugins").apply { mkdirs() }
    suspend fun scan(context: Context): List<ToolManifest> = withContext(Dispatchers.IO) {
        val root = dir(context)
        val list = mutableListOf<ToolManifest>()
        root.listFiles()?.sortedBy { it.name }?.forEach { sub ->
            if (!sub.isDirectory) return@forEach
            val manifest = readManifest(sub)
            if (manifest != null) list += manifest
        }
        list
    }
    fun readManifest(sub: File): ToolManifest? {
        val f = File(sub, "tool.json")
        if (!f.exists()) return null
        return runCatching {
            val o = JSONObject(f.readText())
            val params = mutableListOf<ToolParam>()
            o.optJSONArray("params")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val p = arr.getJSONObject(i)
                    params += ToolParam(
                        name = p.optString("name"),
                        label = p.optString("label", p.optString("name")),
                        type = p.optString("type", "text"),
                        default = p.optString("default", ""),
                        required = p.optBoolean("required", false),
                        hint = p.optString("hint", ""),
                        options = p.optJSONArray("options")?.toStringList() ?: emptyList()
                    )
                }
            }
            ToolManifest(
                id = o.optString("id", sub.name),
                name = o.optString("name", sub.name),
                version = o.optString("version", "0.0.0"),
                description = o.optString("description", ""),
                entry = o.optString("entry", "run.sh"),
                author = o.optString("author", ""),
                homepage = o.optString("homepage", ""),
                license = o.optString("license", ""),
                api = o.optInt("api", 1),
                params = params,
                timeoutSec = o.optInt("timeoutSec", 60),
                risky = o.optBoolean("risky", false)
            )
        }.getOrNull()
    }
    private fun JSONArray.toStringList(): List<String> {
        val out = mutableListOf<String>()
        for (i in 0 until length()) out += optString(i)
        return out
    }
    suspend fun run(
        context: Context,
        manifest: ToolManifest,
        values: Map<String, String>
    ): ToolResult = withContext(Dispatchers.IO) {
        if (manifest.api > API_VERSION) {
            return@withContext ToolResult(
                ok = false, output = "", error = "清单格式版本不支持"
            )
        }
        if (!TerminalEnvironment.isReady(context)) {
            return@withContext ToolResult(
                ok = false, output = "", error = "运行环境未初始化"
            )
        }
        val pluginDir = File(dir(context), manifest.id)
        val entryFile = File(pluginDir, manifest.entry)
        if (!entryFile.exists()) {
            return@withContext ToolResult(
                ok = false, output = "", error = "入口脚本不存在"
            )
        }
        val containerDir = toContainerPath(context, pluginDir)
        val exports = buildString {
            append("cd '").append(containerDir).append("' && ")
            values.forEach { (k, v) ->
                if (k.matches(Regex("[A-Za-z0-9_]+"))) {
                    append("export BF_PARAM_").append(k).append('=')
                        .append(shellQuote(v)).append(" && ")
                }
            }
            append("sh '").append(manifest.entry).append("'")
        }
        val started = System.currentTimeMillis()
        val result = TerminalEnvironment.exec(context, exports, manifest.timeoutSec.toLong())
        val cost = System.currentTimeMillis() - started
        ToolResult(
            ok = result.ok,
            output = result.output.trim(),
            exitCode = result.code,
            durationMs = cost,
            error = result.error
        )
    }
    fun toContainerPath(context: Context, file: File): String {
        val dataDir = context.applicationInfo.dataDir
        if (file.absolutePath == dataDir || file.absolutePath.startsWith("$dataDir/")) {
            val rel = file.absolutePath.removePrefix(dataDir).trimStart('/')
            return "/data/data/${context.packageName}/$rel"
        }
        val ext = context.getExternalFilesDir(null)
        if (ext != null && file.absolutePath.startsWith(ext.absolutePath)) {
            val rel = file.absolutePath.removePrefix(ext.absolutePath).trimStart('/')
            return "/sdcard/Android/data/${context.packageName}/files/$rel"
        }
        return file.absolutePath
    }
    private fun shellQuote(s: String): String =
        "'" + s.replace("'", "'\\''") + "'"
    suspend fun ensureSample(context: Context) = withContext(Dispatchers.IO) {
        val sampleDir = File(dir(context), "system-info")
        if (sampleDir.exists()) return@withContext
        sampleDir.mkdirs()
        File(sampleDir, "tool.json").writeText(
            """
            {
              "id": "system-info",
              "name": "环境信息",
              "version": "1.0.0",
              "description": "输出内置 Linux 环境的系统标识、内核版本与磁盘占用",
              "entry": "run.sh",
              "author": "BotForge",
              "license": "Apache-2.0",
              "api": 1,
              "timeoutSec": 20,
              "params": []
            }
            """.trimIndent()
        )
        File(sampleDir, "run.sh").writeText(
            """
            #!/bin/sh
            # 示例工具包：把结果写到标准输出即可，退出码 0 表示成功。
            echo "系统: ${'$'}(cat /etc/alpine-release 2>/dev/null || echo unknown)"
            echo "内核: ${'$'}(uname -m)"
            echo "目录: ${'$'}(pwd)"
            echo "磁盘: ${'$'}(df -h / | tail -n 1)"
            """.trimIndent()
        )
    }
}
