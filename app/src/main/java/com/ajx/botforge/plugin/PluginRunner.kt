package com.ajx.botforge.plugin

import android.content.Context
import com.ajx.botforge.ai.tool.PackagePrefs
import com.ajx.botforge.data.Logger
import com.ajx.botforge.pkg.PackageCommand
import com.ajx.botforge.pkg.PackageUiAction
import com.ajx.botforge.pkg.Runtime
import com.ajx.botforge.term.HiddenExec
import java.io.File
import java.util.concurrent.TimeUnit

object PluginRunner {
    private const val MAX_OUTPUT = 1800

    private const val CONTAINER_DOWN_HINT =
        "容器不可用，这个包声明了 runtime=proot。请先到 设置 → 终端环境 完成初始化。\n"

    data class Result(val ok: Boolean, val output: String)

    fun run(
        cmd: PluginCommand,
        args: List<String>,
        context: Context? = null,
        bridge: PluginBridge.Ctx? = null
    ): Result {
        val host = PluginRegistry.hostOf(cmd) ?: return Result(false, "插件未加载")
        return execute(host, cmd.command, cmd.entry, cmd.timeout, args, emptyList(), context, bridge)
    }

    fun runHook(
        entry: HookEntry,
        event: String,
        extra: Map<String, String>,
        context: Context? = null,
        bridge: PluginBridge.Ctx? = null
    ): Result {
        val pairs = extra.entries
            .filter { isEnvKey(it.key) }
            .map { "BF_" + it.key to it.value }
        return execute(
            host = entry.host,
            tag = "event:$event",
            entry = entry.event.entry,
            timeoutSec = entry.event.timeout,
            args = emptyList(),
            paramValues = emptyList(),
            context = context,
            bridge = bridge,
            extraEnvs = pairs,
            event = event
        )
    }

    fun runUiAction(
        host: CommandHost,
        action: PackageUiAction,
        values: Map<String, String>,
        context: Context? = null,
        bridge: PluginBridge.Ctx? = null
    ): Result = execute(
        host = host,
        tag = action.id,
        entry = action.entry,
        timeoutSec = action.timeoutSec.coerceIn(
            PackageCommand.MIN_TIMEOUT_SEC,
            PackageCommand.MAX_TIMEOUT_SEC
        ),
        args = emptyList(),
        paramValues = paramPairs(values),
        context = context,
        bridge = bridge
    )

    private fun execute(
        host: CommandHost,
        tag: String,
        entry: String,
        timeoutSec: Int,
        args: List<String>,
        paramValues: List<Pair<String, String>>,
        context: Context?,
        bridge: PluginBridge.Ctx?,
        extraEnvs: List<Pair<String, String>> = emptyList(),
        event: String = ""
    ): Result {
        val script = File(host.dir, entry)
        if (!script.exists()) return Result(false, "入口脚本不存在：$entry")
        if (!script.isFile) return Result(false, "入口不是文件：$entry")

        if (host.runtime == Runtime.PROOT) {
            return runInProot(
                context, host, timeoutSec, script, args, paramValues, bridge, extraEnvs, event
            )
        }
        return runWithSystemSh(
            host, tag, timeoutSec, script, args, paramValues, context, bridge, extraEnvs, event
        )
    }

    private fun runWithSystemSh(
        host: CommandHost,
        tag: String,
        timeoutSec: Int,
        script: File,
        args: List<String>,
        paramValues: List<Pair<String, String>>,
        context: Context?,
        bridge: PluginBridge.Ctx?,
        extraEnvs: List<Pair<String, String>> = emptyList(),
        event: String = ""
    ): Result {
        val bridgeDir = if (bridge != null && context != null) {
            PluginBridge.prepare(context, host.dir)
        } else {
            null
        }
        val bridgeServer = if (bridge != null && bridgeDir != null) {
            PluginBridge.Server(bridgeDir, bridge).also { it.start() }
        } else {
            null
        }
        var proc: Process? = null
        return try {
            val pb = ProcessBuilder(listOf("/system/bin/sh", script.absolutePath) + args)
            pb.directory(host.dir)
            pb.redirectErrorStream(true)
            val base =
                envPairs(host, args, paramValues, host.dir.absolutePath, event) + extraEnvs
            val pairs = if (bridgeDir != null) base + PluginBridge.env(host.dir) else base
            for ((k, v) in pairs) {
                pb.environment()[k] = v
            }

            proc = pb.start()
            proc.outputStream.close()

            val sb = StringBuilder()
            val reader = Thread {
                try {
                    proc.inputStream.bufferedReader().use { br ->
                        val buf = CharArray(1024)
                        while (true) {
                            val n = br.read(buf)
                            if (n <= 0) break
                            if (sb.length < MAX_OUTPUT * 4) {
                                synchronized(sb) { sb.appendRange(buf, 0, n) }
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }
            reader.isDaemon = true
            reader.start()

            val finished = proc.waitFor(timeoutSec.toLong(), TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                reader.join(500)
                return Result(false, "执行超时（${timeoutSec}s），已终止")
            }

            reader.join(1000)
            val exit = proc.exitValue()
            val body = clip(synchronized(sb) { sb.toString() }.trim())

            if (exit == 0) Result(true, body) else Result(false, "退出码 $exit\n$body")
        } catch (e: Exception) {
            Logger.w("Plugin", "执行失败 $tag: ${e.message}")
            Result(false, "执行出错：${e.message}")
        } finally {
            try { proc?.destroy() } catch (_: Exception) {}
            bridgeServer?.stop()
        }
    }

    private fun runInProot(
        context: Context?,
        host: CommandHost,
        timeoutSec: Int,
        script: File,
        args: List<String>,
        paramValues: List<Pair<String, String>>,
        bridge: PluginBridge.Ctx?,
        extraEnvs: List<Pair<String, String>> = emptyList(),
        event: String = ""
    ): Result {
        if (context == null) {
            return Result(false, "该包声明 runtime=proot，但调用方没有传入上下文，无法启动容器。")
        }
        val ctx = context

        val bridgeDir = if (bridge != null) PluginBridge.prepare(ctx, host.dir) else null
        val bridgeServer = if (bridge != null && bridgeDir != null) {
            PluginBridge.Server(bridgeDir, bridge).also { it.start() }
        } else {
            null
        }

        val guestDir = containerPath(ctx, host.dir)
        val guestScript = containerPath(ctx, script)

        val guestBridge = if (bridgeDir != null) {
            PluginBridge.env(host.dir).map { (k, v) -> k to containerPath(ctx, File(v)) }
        } else {
            emptyList()
        }

        val command = buildString {
            val envs =
                envPairs(host, args, paramValues, guestDir, event) + guestBridge + extraEnvs
            for ((k, v) in envs) {
                append("export ").append(k).append('=').append(shellQuote(v)).append('\n')
            }
            append("bash ").append(shellQuote(guestScript))
            for (a in args) {
                append(' ').append(shellQuote(a))
            }
            append('\n')
        }

        val r = try {
            HiddenExec.run(
                ctx,
                command,
                timeoutSec = timeoutSec.toLong(),
                workdir = guestDir
            )
        } finally {
            bridgeServer?.stop()
        }

        val rawOut = r.output.trim()
        if (r.ok) return Result(true, clip(rawOut))

        val reason = r.error?.trim().orEmpty()
        if (looksLikeContainerDown(reason)) {
            return Result(false, CONTAINER_DOWN_HINT + reason)
        }

        val missingPy = looksLikeMissingPython(reason + "\n" + rawOut)
        if (missingPy != null) {
            val fixed = installPython(ctx, timeoutSec)
            if (fixed) {
                Logger.i("Plugin", "已补装 python3，重跑 ${script.name}")
                val again = runCatching {
                    HiddenExec.run(ctx, command, timeoutSec = timeoutSec.toLong(), workdir = guestDir)
                }.getOrNull()
                if (again != null && again.ok) return Result(true, clip(again.output.trim()))
                val out2 = again?.output?.trim().orEmpty()
                if (out2.isNotEmpty()) return Result(true, clip(out2))
            }
            return Result(false, missingPy)
        }
        val detail = when {
            reason.isEmpty() -> clip(rawOut)
            rawOut.isEmpty() -> reason
            else -> "$reason\n${clip(rawOut)}"
        }
        if (r.timedOut) return Result(false, "执行超时（${timeoutSec}s）\n$detail")
        return Result(false, "退出码 ${r.exitCode}\n$detail")
    }

    private fun looksLikeMissingPython(output: String): String? {
        val hit = output.contains("python3: not found") ||
            output.contains("python: not found") ||
            output.contains("python3: command not found") ||
            output.contains("python: command not found") ||
            output.contains("/usr/bin/env: python")
        if (!hit) return null
        return "这个包用 python3 渲染结果，但 Linux 容器里没有装 python3，" +
            "自动装也没成功（多半是网络或源的问题）。\n" +
            "可以在终端里手动 pkg install python 再试一次，" +
            "或者改用内置的 device_time / device_location / device_info，它们不依赖脚本。"
    }

    private fun installPython(context: Context, timeoutSec: Int): Boolean {
        val probe = { script: String ->
            runCatching {
                HiddenExec.run(
                    context,
                    script,
                    timeoutSec = (timeoutSec + 180).toLong(),
                    workdir = null
                )
            }.getOrNull()
        }
        val check = { r: HiddenExec.Result? ->
            r != null && r.ok && (r.output.contains("Python 3") || r.output.contains("python 3"))
        }
        if (check(probe("python3 -V 2>&1 || python -V 2>&1"))) return true

        val script = buildString {
            append("export DEBIAN_FRONTEND=noninteractive\n")
            append("(pkg install -y python 2>&1 || apt-get install -y python 2>&1 || ")
            append("apt-get update >/dev/null 2>&1 && apt-get install -y python 2>&1)\n")
            append("python3 -V 2>&1 || python -V 2>&1\n")
        }
        val r = probe(script) ?: return false
        if (check(r)) return true
        Logger.w("Plugin", "补装 python3 未成功：${r.output.take(200)}")
        return false
    }

    private fun looksLikeContainerDown(reason: String): Boolean {
        if (reason.isEmpty()) return false
        return reason.contains("启动 shell 失败") ||
            reason.contains("未就绪") ||
            reason.contains("冷却") ||
            reason.contains("熔断") ||
            reason.contains("not ready")
    }

    private fun envPairs(
        host: CommandHost,
        args: List<String>,
        paramValues: List<Pair<String, String>>,
        pluginDirPath: String,
        event: String = ""
    ): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>(8 + paramValues.size)
        out.add("BF_PLUGIN_DIR" to pluginDirPath)
        out.add("BF_PLUGIN_ID" to host.id)
        out.add("BF_ARGS" to args.joinToString(" "))
        // 框架自描述：动作清单、参数边界、副作用、事件字段都在里面。
        // 插件不用猜自己跑在什么环境、能调什么，也不用把清单硬编码在脚本里。
        out.add("BF_FRAMEWORK" to PluginContract.describeJson())
        out.add("BF_CONTRACT_VERSION" to PluginContract.VERSION.toString())
        if (event.isNotEmpty()) out.add("BF_EVENT" to event)
        for ((rawKey, v) in paramValues) {
            if (!isEnvKey(rawKey)) continue
            out.add("BF_PARAM_$rawKey" to v)
        }
        for ((k, v) in PackagePrefs.packageConfig(host.id)) {
            if (!isEnvKey(k)) continue
            out.add("BF_CFG_$k" to v)
        }
        // 已配置的模型清单（不含密钥），给插件做选择用。
        out.add("BF_MODELS" to modelsJson())
        // 只把「被插件选中的那一个」的完整凭据注入进来。
        // 插件声明了 source=models 的字段，其值就是模型 id；没有就不注入。
        selectedModel(host.id)?.let { m ->
            out.add("BF_MODEL_ID" to m.id)
            out.add("BF_MODEL_NAME" to m.name)
            out.add("BF_MODEL_BASE_URL" to m.baseUrl)
            out.add("BF_MODEL_API_KEY" to m.apiKey)
            out.add("BF_MODEL_NAME_IN_API" to m.model)
            out.add("BF_MODEL_TYPE" to m.type)
        }
        return out
    }

    /**
     * 把 App 里的模型压成一行 JSON 给插件用。
     *
     * 不带 apiKey：完整凭据只按需注入被选中的那一个，不把全部密钥摊给每个脚本。
     */
    private fun modelsJson(): String {
        val arr = org.json.JSONArray()
        for (m in loadModelsSafe()) {
            arr.put(
                org.json.JSONObject()
                    .put("id", m.id)
                    .put("name", m.name)
                    .put("model", m.model)
                    .put("type", m.type)
            )
        }
        return arr.toString()
    }

    private fun loadModelsSafe(): List<com.ajx.botforge.data.Config.Model> =
        runCatching { com.ajx.botforge.data.Config.loadModels().toList() }.getOrDefault(emptyList())

    /**
     * 找出这个插件选中的模型。
     *
     * 判断依据是清单里声明了 source=models 的配置项，它的当前值存的是模型 id。
     * 这样「界面里选的」和「AI 改的」是同一个值，不需要再存第二份。
     */
    private fun selectedModel(pluginId: String): com.ajx.botforge.data.Config.Model? {
        // v1（plugin.json）和 v2（manifest.json）两种清单都可能声明模型来源。
        val v1 = runCatching {
            com.ajx.botforge.plugin.PluginRegistry.all()
                .firstOrNull { it.id == pluginId }
                ?.config
                ?.firstOrNull { it.source == com.ajx.botforge.plugin.PluginConfigField.SOURCE_MODELS }
                ?.name
        }.getOrNull()
        val v2 = runCatching {
            com.ajx.botforge.plugin.PluginRegistry.specOf(pluginId)
                ?.config
                ?.firstOrNull { it.source == com.ajx.botforge.pkg.PackageConfigField.SOURCE_MODELS }
                ?.name
        }.getOrNull()
        val key = v1 ?: v2 ?: return null
        val id = PackagePrefs.packageConfig(pluginId)[key].orEmpty()
        if (id.isEmpty()) return null
        return loadModelsSafe().firstOrNull { it.id == id }
    }

    private fun paramPairs(values: Map<String, String>): List<Pair<String, String>> {
        if (values.isEmpty()) return emptyList()
        return values.entries.map { it.key to it.value }
    }

    private fun isEnvKey(k: String): Boolean {
        if (k.isEmpty()) return false
        for (ch in k) {
            val ok = ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '_'
            if (!ok) return false
        }
        return true
    }

    private fun containerPath(context: Context, file: File): String {
        val path = file.absolutePath
        val dataDir = context.applicationInfo.dataDir
        if (path == dataDir || path.startsWith("$dataDir/")) {
            val rel = path.removePrefix(dataDir).trimStart('/')
            return "/data/data/${context.packageName}/$rel"
        }
        val ext = context.getExternalFilesDir(null)?.absolutePath
        if (ext != null && (path == ext || path.startsWith("$ext/"))) {
            val rel = path.removePrefix(ext).trimStart('/')
            return "/sdcard/Android/data/${context.packageName}/files/$rel"
        }
        val sd = "/storage/emulated/0"
        if (path == sd || path.startsWith("$sd/")) return "/sdcard" + path.removePrefix(sd)
        return path
    }

    private fun shellQuote(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    private fun clip(raw: String): String = when {
        raw.isEmpty() -> "（无输出）"
        raw.length > MAX_OUTPUT -> raw.take(MAX_OUTPUT) + "\n…（已截断）"
        else -> raw
    }
}
