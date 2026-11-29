package com.ajx.botforge.term

import android.content.Context
import com.ajx.botforge.data.Logger
import java.io.File
import java.util.concurrent.TimeUnit

object LinuxShell {

    private const val DEFAULT_TIMEOUT_SEC = 120L

    private const val MAX_OUTPUT = 6000

    data class Result(
        val code: Int,
        val output: String,
        val error: String?,
        val degraded: Boolean
    )

    fun run(
        context: Context,
        command: String,
        workingDir: String? = null,
        timeoutSec: Long = DEFAULT_TIMEOUT_SEC
    ): Result {
        if (command.isBlank()) return Result(-1, "", "命令为空", false)

        if (!TerminalEnvironment.userWantsContainer()) {
            val why = if (TerminalEnvironment.userHasChosen())
                "用户已跳过 Linux 容器配置"
            else
                "用户尚未配置 Linux 容器（可在 设置 → 终端环境 里选择安装）"
            Logger.i("LinuxShell", why)
            return runAndroidSh(command, timeoutSec, why)
        }
        var ready = runCatching { TerminalEnvironment.isReady(context) }.getOrDefault(false)
        if (!ready) {
            ready = runCatching {
                Logger.i("LinuxShell", "环境未就绪，开始解包 rootfs 到 " + TerminalEnvironment.rootfsDir(context).absolutePath)
                TerminalEnvironment.ensureReady(context)
            }.getOrDefault(false)
        }
        if (!ready) {
            Logger.w("LinuxShell", "Linux 环境未就绪，退化到 Android sh")
            return runAndroidSh(command, timeoutSec, "Linux 容器初始化失败")
        }

        val cd = workingDir?.trim()?.takeIf { it.isNotEmpty() && it.startsWith("/") }
        val full = if (cd != null) "cd '$cd' 2>/dev/null || cd /root; $command" else command

        val argv = try {
            TerminalEnvironment.buildCommand(context, full)
        } catch (e: Throwable) {
            Logger.w("LinuxShell", "buildCommand 失败: " + e.message)
            return Result(-1, "", e.message ?: e.javaClass.simpleName, false)
        }

        return try {
            val pb = ProcessBuilder(argv)
            pb.directory(context.filesDir)
            pb.redirectErrorStream(true)
            pb.environment().clear()
            TerminalEnvironment.applyProotEnv(pb.environment(), context)

            val proc = pb.start()
            proc.outputStream.close()

            val sb = StringBuilder()
            val reader = Thread {
                try {
                    proc.inputStream.bufferedReader().use { br ->
                        val buf = CharArray(4096)
                        while (true) {
                            val n = br.read(buf)
                            if (n <= 0) break
                            synchronized(sb) {
                                if (sb.length < MAX_OUTPUT * 2) sb.appendRange(buf, 0, n)
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
            }.apply {
                name = "bf-linuxshell-reader"
                isDaemon = true
                start()
            }

            val finished = proc.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                reader.join(500)
                val partial = synchronized(sb) { sb.toString() }.trim()
                return Result(
                    -1,
                    clip(partial),
                    "执行超时（" + timeoutSec + "s），进程已终止。若是 apt install 这类耗时命令，" +
                        "重试时把 timeout 调大，或改用 nohup 后台跑。",
                    false
                )
            }
            reader.join(1500)
            val out = synchronized(sb) { sb.toString() }.trim()
            Result(proc.exitValue(), clip(out), null, false)
        } catch (e: Throwable) {
            Logger.w("LinuxShell", "执行异常: " + e.javaClass.simpleName + " " + e.message)
            Result(-1, "", e.message ?: e.javaClass.simpleName, false)
        }
    }

    fun diagnose(context: Context): String {
        val sb = StringBuilder()
        val root = TerminalEnvironment.rootfsDir(context)
        val lib = TerminalEnvironment.libDir(context)
        val runLib = TerminalEnvironment.runLibDir(context)

        sb.append("=== 原生库目录 ===\n").append(lib.absolutePath).append("\n")
        listOf("libbfproot.so", "libtalloc.so", "libandroid-shmem.so").forEach { n ->
            val f = File(lib, n)
            sb.append(if (f.exists()) "  OK  " else "  MISS ")
                .append(n).append("  ").append(if (f.exists()) "${f.length()}B" else "-")
                .append("\n")
        }

        sb.append("\n=== 运行期库 ===\n").append(runLib.absolutePath).append("\n")
        listOf("libtalloc.so.2", "libandroid-shmem.so").forEach { n ->
            val f = File(runLib, n)
            sb.append(if (f.exists()) "  OK  " else "  MISS ")
                .append(n).append("  ").append(if (f.exists()) "${f.length()}B" else "-")
                .append("\n")
        }

        sb.append("\n=== rootfs ===\n").append(root.absolutePath).append("\n")
        sb.append("  存在: ").append(root.exists()).append("\n")
        sb.append("  MARKER: ").append(
            runCatching { File(root, ".bf_ready").readText().trim() }.getOrNull() ?: "（无）"
        ).append("\n")
        listOf("usr/bin/env", "bin/sh", "bin/busybox").forEach { p ->
            val f = File(root, p)
            sb.append(if (f.exists()) "  OK  " else "  MISS ")
                .append("/").append(p)
            if (f.exists()) {
                sb.append("  ").append(f.length()).append("B")
                if (java.nio.file.Files.isSymbolicLink(f.toPath())) {
                    sb.append("  -> ").append(
                        runCatching {
                            java.nio.file.Files.readSymbolicLink(f.toPath()).toString()
                        }.getOrNull() ?: "?"
                    )
                }
            }
            sb.append("\n")
        }

        sb.append("\n=== 试跑 ===\n")
        val argv = runCatching { TerminalEnvironment.buildCommand(context, "echo BF_OK") }
            .getOrElse {
                sb.append("buildCommand 抛异常: ").append(it.message).append("\n")
                return@diagnose sb.toString()
            }
        val r = runRaw(context, argv)
        sb.append("退出码: ").append(r.code).append("\n")
        sb.append("输出: ").append(r.output.ifBlank { "（空）" }).append("\n")
        r.error?.let { sb.append("错误: ").append(it).append("\n") }
        return sb.toString()
    }

    private fun runRaw(context: Context, argv: List<String>): Result {
        return try {
            val pb = ProcessBuilder(argv)
            pb.directory(context.filesDir)
            pb.redirectErrorStream(true)
            pb.environment().clear()
            TerminalEnvironment.applyProotEnv(pb.environment(), context)
            val proc = pb.start()
            proc.outputStream.close()
            val out = proc.inputStream.bufferedReader().readText().trim()
            val ok = proc.waitFor(20, TimeUnit.SECONDS)
            if (!ok) {
                proc.destroyForcibly()
                return Result(-1, out.take(3000), "超时", false)
            }
            Result(proc.exitValue(), out.take(3000), null, false)
        } catch (e: Throwable) {
            Result(-1, "", e.javaClass.simpleName + ": " + e.message, false)
        }
    }

    private fun runAndroidSh(
        command: String,
        timeoutSec: Long,
        reason: String? = null
    ): Result {
        return try {
            val pb = ProcessBuilder("/system/bin/sh", "-c", command)
            pb.redirectErrorStream(true)
            val proc = pb.start()
            proc.outputStream.close()
            val sb = StringBuilder()
            val reader = Thread {
                try {
                    proc.inputStream.bufferedReader().use { br ->
                        val buf = CharArray(4096)
                        while (true) {
                            val n = br.read(buf)
                            if (n <= 0) break
                            synchronized(sb) {
                                if (sb.length < MAX_OUTPUT * 2) sb.appendRange(buf, 0, n)
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
            }.apply {
                name = "bf-androidsh-reader"
                isDaemon = true
                start()
            }
            val t = minOf(timeoutSec, 30L)
            val finished = proc.waitFor(t, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                reader.join(500)
                return Result(
                    -1,
                    clip(synchronized(sb) { sb.toString() }.trim()),
                    reason ?: ("执行超时（" + t + "s）"),
                    true
                )
            }
            reader.join(1000)
            Result(
                proc.exitValue(),
                clip(synchronized(sb) { sb.toString() }.trim()),
                reason,
                true
            )
        } catch (e: Throwable) {
            Result(-1, "", reason ?: ("执行出错：" + e.message), true)
        }
    }

    private fun clip(s: String): String =
        if (s.length <= MAX_OUTPUT) s else s.take(MAX_OUTPUT) + "\n…（输出过长，已截断）"

    fun available(context: Context): Boolean =
        runCatching { TerminalEnvironment.isReady(context) }.getOrDefault(false)

    fun rootPath(context: Context): File = TerminalEnvironment.rootfsDir(context)
}
