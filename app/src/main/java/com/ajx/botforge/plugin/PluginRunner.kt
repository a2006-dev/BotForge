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
            extraEnvs = pairs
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
        extraEnvs: List<Pair<String, String>> = emptyList()
    ): Result {
        val script = File(host.dir, entry)
        if (!script.exists()) return Result(false, "入口脚本不存在：$entry")
        if (!script.isFile) return Result(false, "入口不是文件：$entry")

        if (host.runtime == Runtime.PROOT) {
            return runInProot(context, host, timeoutSec, script, args, paramValues, bridge, extraEnvs)
        }
        return runWithSystemSh(
            host, tag, timeoutSec, script, args, paramValues, context, bridge, extraEnvs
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
        extraEnvs: List<Pair<String, String>> = emptyList()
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
            val base = envPairs(host, args, paramValues, host.dir.absolutePath) + extraEnvs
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
        extraEnvs: List<Pair<String, String>> = emptyList()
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
            for ((k, v) in envPairs(host, args, paramValues, guestDir) + guestBridge + extraEnvs) {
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
        Logger.w("Plugin", "补装 python3 未成功: ${r.output.take(200)}")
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
        pluginDirPath: String
    ): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>(4 + paramValues.size)
        out.add("BF_PLUGIN_DIR" to pluginDirPath)
        out.add("BF_PLUGIN_ID" to host.id)
        out.add("BF_ARGS" to args.joinToString(" "))
        for ((rawKey, v) in paramValues) {
            if (!isEnvKey(rawKey)) continue
            out.add("BF_PARAM_$rawKey" to v)
        }
        for ((k, v) in PackagePrefs.packageConfig(host.id)) {
            if (!isEnvKey(k)) continue
            out.add("BF_CFG_$k" to v)
        }
        return out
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