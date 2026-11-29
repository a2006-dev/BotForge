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

/**
 * 插件脚本执行器
 *
 * 两种运行环境，由包自己声明（[PluginManifest.runtime] / [com.ajx.botforge.pkg.PackageSpec.runtime]）：
 *  - android_sh：直接交给系统 sh（toybox），不起容器，冷启动几十毫秒；
 *  - proot：交给 Term 层的 [HiddenExec]，在容器里用 bash 跑，能用到
 *    python / node / curl 这类只存在于 rootfs 的工具。
 *
 * 两种清单（v1 plugin.json、v2 manifest.json）的指令都走这里：分流看的是
 * [CommandHost.runtime] 而不是某一种清单对象，避免「v1 能按声明分流、v2 不能」
 * 这种同一字段两种行为的状态。环境变量、路径映射、失败文案也只有这一份。
 *
 * v2 `ui_actions`（App 内面板动作）同样走这份代码，见 [runUiAction]：一条面板动作
 * 与一条指令的差别只有「没有指令名、有表单字段、有 label」，为此另写一个执行器
 * 意味着分流、超时、路径映射、失败文案都要维护第二遍。
 *
 * ## 为什么不自己拼 proot 命令行
 *
 * proot 的 argv（绑定、loader、环境变量）全在 TerminalEnvironment 里，
 * 那边的注释记着「三处各写一遍，结果漏了一处」的教训。这里只把一段命令
 * 文本交给 HiddenExec，容器怎么起由它决定；唯一要知道的是它的 command
 * 最终会写进容器内的 `bash -i`，所以命令里可以照常写 export / 管道。
 */
object PluginRunner {

    /** QQ 单条消息保守上限 */
    private const val MAX_OUTPUT = 1800

    /**
     * 容器起不来时补在输出前面的引导。
     *
     * 内联而没有进 Txt.kt：本轮 Txt 已被锁定，不允许新增条目；而且这句
     * 是执行期的失败提示，与「超时」「退出码」这类运行时文案放在一起更好找。
     */
    private const val CONTAINER_DOWN_HINT =
        "容器不可用，这个包声明了 runtime=proot。请先到 设置 → 终端环境 完成初始化。\n"

    data class Result(val ok: Boolean, val output: String)

    /**
     * 执行插件指令。
     *
     * @param args 指令后面的参数，已按空格切分（会作为 $1、$2… 传给脚本）
     * @param context 只有 runtime=proot 的包需要它：容器要靠 Context 拿 filesDir
     *        与 native 库。声明成可空是为了让不关心运行环境的调用点不必造一个
     *        Context；真遇到 proot 包又没传，会明确失败而不是悄悄退回 android_sh。
     */
    fun run(cmd: PluginCommand, args: List<String>, context: Context? = null): Result {
        val host = PluginRegistry.hostOf(cmd) ?: return Result(false, "插件未加载")
        return execute(host, cmd.command, cmd.entry, cmd.timeout, args, emptyList(), context)
    }

    /**
     * 执行一条 v2 `ui_actions` 面板动作。
     *
     * 与 [run] 的唯一区别是参数形状：指令把参数按空格切成 `$1`、`$2`，面板动作
     * 拿到的是「字段名 → 值」。其余（分流、超时、工作目录、BF_CFG_* 注入、
     * 输出截断、失败文案）全部走 [execute]，不复制一份——这条链路上任何一处
     * 分叉都会变成「指令能跑、面板动作不能」这种只在某个包上复现的差异。
     *
     * `host` 由调用方给，而不是在这里按 id 反查 [PluginRegistry]：面板动作不进
     * 指令索引（它没有指令名，也没有 QQ 触发场景），索引里本来就查不到它。
     * 构造 host 用的是 [PackageCommandBridge.hostFor]，与 `commands` 同一个来源，
     * 因此 runtime 不会出现「面板动作一份、指令另一份」。
     *
     * 超时在这里钳到 1..120：模型层存的是清单原值（可能是 0 或 9999 这种笔误），
     * 钳制属于执行层策略，与指令共用 [PackageCommand] 的边界，不再写第二组数字。
     * 指令那条路径不钳：v1 `plugin.json` 的 timeout 在解析时已经钳过，
     * 这里再钳一次等于给一条已经生效的链路加了一层看不见的行为变化。
     */
    fun runUiAction(
        host: CommandHost,
        action: PackageUiAction,
        values: Map<String, String>,
        context: Context? = null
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
        context = context
    )

    /**
     * 走同一条分流。
     *
     * @param tag 只用于日志与报错定位（指令名或面板动作 id）
     * @param paramValues 面板动作的表单字段；指令传空表
     */
    private fun execute(
        host: CommandHost,
        tag: String,
        entry: String,
        timeoutSec: Int,
        args: List<String>,
        paramValues: List<Pair<String, String>>,
        context: Context?
    ): Result {
        val script = File(host.dir, entry)
        if (!script.exists()) return Result(false, "入口脚本不存在：$entry")
        if (!script.isFile) return Result(false, "入口不是文件：$entry")

        // 这里是「声明」与「生效」之间唯一的分叉点：包写 proot 就走容器，
        // 其余（包括没写这一栏的老包）维持原行为。
        if (host.runtime == Runtime.PROOT) {
            return runInProot(context, host, timeoutSec, script, args, paramValues)
        }
        return runWithSystemSh(host, tag, timeoutSec, script, args, paramValues)
    }

    // ------------------------------------------------------------ android_sh

    /** 原来的执行路径：/system/bin/sh <script> <args>，不经容器。 */
    private fun runWithSystemSh(
        host: CommandHost,
        tag: String,
        timeoutSec: Int,
        script: File,
        args: List<String>,
        paramValues: List<Pair<String, String>>
    ): Result {
        var proc: Process? = null
        return try {
            val pb = ProcessBuilder(listOf("/system/bin/sh", script.absolutePath) + args)
            pb.directory(host.dir)
            pb.redirectErrorStream(true)
            // 工作目录限定在包自己的目录，减少误伤范围。
            // 环境变量与 proot 分支同源，保证两个环境里脚本看到的东西一致。
            for ((k, v) in envPairs(host, args, paramValues, host.dir.absolutePath)) {
                pb.environment()[k] = v
            }

            proc = pb.start()
            proc.outputStream.close()   // 插件不需要 stdin

            val sb = StringBuilder()
            val reader = Thread {
                try {
                    proc.inputStream.bufferedReader().use { br ->
                        val buf = CharArray(1024)
                        while (true) {
                            val n = br.read(buf)
                            if (n <= 0) break
                            // 超过上限只保留前段，避免 OOM 与刷屏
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
        }
    }

    // ------------------------------------------------------------ proot

    /**
     * 在容器里跑脚本。
     *
     * 命令由三部分组成，全部经 [shellQuote] 转义：
     *  1. `export K='v'` —— 容器里没有 ProcessBuilder 的 environment，
     *     环境变量只能这样带进去；
     *  2. `bash '<script>' <args>` —— 显式点名 bash。容器里的默认 shell 是
     *     proot 的登录 bash，但脚本可能带 `#!/system/bin/sh` 之类容器内不存在的
     *     shebang，直接执行会失败；用 bash 显式跑就没有这个问题；
     *  3. 工作目录由 HiddenExec 的 workdir 负责（它会自己 cd 过去）。
     */
    private fun runInProot(
        context: Context?,
        host: CommandHost,
        timeoutSec: Int,
        script: File,
        args: List<String>,
        paramValues: List<Pair<String, String>>
    ): Result {
        if (context == null) {
            // 不静默回落到 sh：那会让作者以为 python/curl 可用，然后在
            // command not found 里排查半天。宁可明确报错。
            return Result(false, "该包声明 runtime=proot，但调用方没有传入上下文，无法启动容器。")
        }
        // 收成非空局部变量：下面要把它带进 buildString 的 lambda，
        // 靠参数的可空性做智能转换在闭包里读起来太绕。
        val ctx = context

        // 路径都要换成容器内路径：proot 只把外部存储绑到 /sdcard，
        // 宿主的 /storage/emulated/0/Android/data/... 在容器里不存在，
        // 直接传绝对路径会得到「No such file or directory」。
        val guestDir = containerPath(ctx, host.dir)
        val guestScript = containerPath(ctx, script)

        val command = buildString {
            for ((k, v) in envPairs(host, args, paramValues, guestDir)) {
                append("export ").append(k).append('=').append(shellQuote(v)).append('\n')
            }
            append("bash ").append(shellQuote(guestScript))
            for (a in args) {
                append(' ').append(shellQuote(a))
            }
            append('\n')
        }

        val r = HiddenExec.run(
            ctx,
            command,
            timeoutSec = timeoutSec.toLong(),
            // 工作目录也要是容器内路径：HiddenExec 把 workdir 拼成
            // `cd '<workdir>'` 交容器 bash 展开，宿主路径在那儿不存在。
            workdir = guestDir
        )

        val rawOut = r.output.trim()
        if (r.ok) return Result(true, clip(rawOut))

        val reason = r.error?.trim().orEmpty()
        if (looksLikeContainerDown(reason)) {
            // 容器没起来时不带「（无输出）」：那句会稀释真正要看的原因。
            return Result(false, CONTAINER_DOWN_HINT + reason)
        }

        // 脚本自己失败：原因和输出都可能有、也可能只有一个，别拼出空行。
        val detail = when {
            reason.isEmpty() -> clip(rawOut)
            rawOut.isEmpty() -> reason
            else -> "$reason\n${clip(rawOut)}"
        }
        // 不能用 android_sh 分支那句「已终止」：HiddenExec 超时只是放弃等待，
        // 容器里的进程还在跑（它自己的 error 里会说清楚）。照抄会让人以为杀干净了。
        if (r.timedOut) return Result(false, "执行超时（${timeoutSec}s）\n$detail")
        return Result(false, "退出码 ${r.exitCode}\n$detail")
    }

    /**
     * 判定「容器根本没起来」而不是「脚本自己失败了」。
     *
     * 只看关键字：HiddenExec 的失败文案是这几种之一（启动 shell 失败 /
     * 环境未就绪 / 连续失败进入冷却）。列举而非穷举，宁可漏判成普通失败，
     * 也不要把脚本的 stderr 里恰好出现这些词的输出误当成环境问题。
     */
    private fun looksLikeContainerDown(reason: String): Boolean {
        if (reason.isEmpty()) return false
        return reason.contains("启动 shell 失败") ||
            reason.contains("未就绪") ||
            reason.contains("冷却") ||
            reason.contains("熔断") ||
            reason.contains("not ready")
    }

    // ------------------------------------------------------------ 公共小工具

    /**
     * 要注入的环境变量。
     *
     * 两个分支共用同一份，避免「sh 里能读到 BF_CFG_*、容器里读不到」这种
     * 只在 proot 包上出现、极难复现的差异。
     *
     * 包配置用环境变量而不是写进脚本，是因为脚本会被复制/分享，而 Token
     * 不该跟着走；同时避免把值拼进命令行导致注入。
     */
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
        // 面板动作的表单字段：BF_PARAM_<name>，与 v1 tools/ToolPackageRunner 的注入名
        // 完全一致。v1 tool.json 迁移过来的那条 ui_action，脚本里写的就是这个名，
        // 换一套名字等于让老脚本在迁移后全部读不到参数。
        for ((rawKey, v) in paramValues) {
            // 与下面 BF_CFG_* 同一个理由：KEY 会被拼进 `export K='v'`，
            // 带空格或引号就能拼出另一条命令。清单侧校验过，但这里再挡一次。
            if (!isEnvKey(rawKey)) continue
            out.add("BF_PARAM_$rawKey" to v)
        }
        for ((k, v) in PackagePrefs.packageConfig(host.id)) {
            // KEY 会拼进 `export K='v'`：带空格或引号就会拼出另一条命令。
            // 清单侧已经校验过，这里再挡一次，因为 PackagePrefs 的存储
            // 不保证只由清单写入。
            if (!isEnvKey(k)) continue
            out.add("BF_CFG_$k" to v)
        }
        return out
    }

    /** 表单取值 → 注入序列。只做「按声明顺序排好」，合法性判断在 [envPairs] 里。 */
    private fun paramPairs(values: Map<String, String>): List<Pair<String, String>> {
        if (values.isEmpty()) return emptyList()
        return values.entries.map { it.key to it.value }
    }

    /** [A-Za-z0-9_]+ 且非空 */
    private fun isEnvKey(k: String): Boolean {
        if (k.isEmpty()) return false
        for (ch in k) {
            val ok = ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '_'
            if (!ok) return false
        }
        return true
    }

    /**
     * 宿主路径 → 容器内路径。
     *
     * 插件目录在外部私有存储，proot 只把 `/storage/emulated/0` 绑到 `/sdcard`
     * （隔离模式下 /sdcard 指向工作区，见 TerminalEnvironment.buildCommand）。
     * 容器里看不到宿主那条 `/storage/emulated/0/...` 之外的路径，所以凡是
     * 交给 HiddenExec 的脚本路径与工作目录都得走这个映射。
     *
     * 映射不出来就原样返回：宁可让容器自己报 No such file（失败信息里带着
     * 完整路径，用户能拿去找），也不要在这里编一个假路径。
     */
    private fun containerPath(context: Context, file: File): String {
        val path = file.absolutePath
        val ext = context.getExternalFilesDir(null)?.absolutePath
        if (ext != null && (path == ext || path.startsWith("$ext/"))) {
            val rel = path.removePrefix(ext).trimStart('/')
            return "/sdcard/Android/data/${context.packageName}/files/$rel"
        }
        val sd = "/storage/emulated/0"
        if (path == sd || path.startsWith("$sd/")) return "/sdcard" + path.removePrefix(sd)
        return path
    }

    /** 单引号包裹，内部单引号替换为 '\''，保证原样传给 shell。 */
    private fun shellQuote(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    /** 空输出给一句占位，超长截断，两个分支一致。 */
    private fun clip(raw: String): String = when {
        raw.isEmpty() -> "（无输出）"
        raw.length > MAX_OUTPUT -> raw.take(MAX_OUTPUT) + "\n…（已截断）"
        else -> raw
    }
}