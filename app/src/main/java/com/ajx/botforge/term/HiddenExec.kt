package com.ajx.botforge.term

import android.content.Context
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

object HiddenExec {

    private const val READY_MARKER = Envelope.READY_MARKER

    private const val READY_TIMEOUT_MS = 180_000L

    private const val MAX_CONSECUTIVE_FAILURES = 3

    private const val COOLDOWN_MS = 60_000L

    @Volatile private var consecutiveFailures = 0
    @Volatile private var lastFailureReason: String? = null
    @Volatile private var cooldownUntil = 0L

    fun isCoolingDown(): Boolean = System.currentTimeMillis() < cooldownUntil

    fun failureState(): String? =
        if (!isCoolingDown()) null
        else "连续失败 $consecutiveFailures 次，冷却剩余 " +
            "${(cooldownUntil - System.currentTimeMillis()) / 1000} 秒。上次原因：$lastFailureReason"

    fun resetFailureState() {
        consecutiveFailures = 0
        lastFailureReason = null
        cooldownUntil = 0L
    }

    @Volatile
    private var shell: Shell? = null

    private class Shell(
        val key: String,
        val process: Process,
        val writer: java.io.BufferedWriter,
        val reader: Thread,
        val chunks: java.util.concurrent.LinkedBlockingQueue<String>,
        @Volatile var closed: Boolean = false
    )

    data class Result(
        val ok: Boolean,
        val output: String,
        val exitCode: Int,
        val timedOut: Boolean = false,
        val error: String? = null
    )

    @Synchronized
    fun close() {
        val s = shell ?: return
        shell = null
        s.closed = true
        runCatching { s.writer.close() }
        runCatching { s.process.destroy() }
        runCatching { s.reader.interrupt() }
    }

    fun run(
        context: Context,
        command: String,
        timeoutSec: Long = 120L,
        workdir: String? = null
    ): Result {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) {
            return Result(false, "", -1, error = "命令为空")
        }

        val body = Envelope.withWorkdir(trimmed, workdir)

        val s = try {
            ensureShell(context)
        } catch (e: Throwable) {
            return Result(false, "", -1, error = "启动 shell 失败: " + (e.message ?: e.javaClass.simpleName))
        }

        val token = UUID.randomUUID().toString().replace("-", "")
        val envelope = Envelope.build(body, token)

        return try {
            s.writer.write(envelope)
            s.writer.flush()
        } catch (e: Throwable) {
            close()
            return Result(false, "", -1, error = "写入命令失败: " + (e.message ?: e.javaClass.simpleName))
        }.let {
            collect(s, token, timeoutSec)
        }
    }

    @Synchronized
    private fun ensureShell(context: Context): Shell {
        val key = "proot-bash-v1"
        shell?.let { existing ->
            if (existing.key == key && !existing.closed && existing.process.isAlive) {
                return existing
            }
            close()
        }
        if (isCoolingDown()) {
            throw IllegalStateException(
                "Linux 环境连续启动失败 $consecutiveFailures 次，已进入冷却。" +
                    (lastFailureReason?.let { "\n上次失败原因：$it" } ?: "")
            )
        }
        val created = try {
            createShell(context, key)
        } catch (e: Throwable) {
            shell = null
            lastFailureReason = e.message ?: e.javaClass.simpleName
            consecutiveFailures += 1
            if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                cooldownUntil = System.currentTimeMillis() + COOLDOWN_MS
            }
            throw e
        }
        consecutiveFailures = 0
        lastFailureReason = null
        cooldownUntil = 0L
        shell = created
        return created
    }

    private fun createShell(context: Context, key: String): Shell {
        if (!TerminalEnvironment.ensureReady(context)) {
            throw IllegalStateException(
                "Linux 环境未就绪：" + (TerminalEnvironment.lastError() ?: "rootfs 解包失败")
            )
        }
        val argv = TerminalEnvironment.buildHiddenExecCommand(context, READY_MARKER)
        val env = TerminalEnvironment.buildPtyEnvironment(context)

        val pb = ProcessBuilder(argv)
        pb.directory(context.filesDir)
        pb.redirectErrorStream(true)
        pb.environment().clear()
        pb.environment().putAll(env)
        val proc = pb.start()

        val chunks = java.util.concurrent.LinkedBlockingQueue<String>()
        val reader = Thread {
            try {
                val input = proc.inputStream
                val buffer = ByteArray(4096)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    if (n > 0) chunks.offer(String(buffer, 0, n, Charsets.UTF_8))
                }
            } catch (_: Throwable) {
            } finally {
                chunks.offer("\u0000EOF\u0000")
            }
        }
        reader.isDaemon = true
        reader.name = "bf-hidden-exec-reader"
        reader.start()

        val writer = proc.outputStream.bufferedWriter(Charsets.UTF_8)
        val s = Shell(key, proc, writer, reader, chunks)

        val ready = awaitReady(s)
        if (!ready.ok) {
            s.closed = true
            runCatching { s.writer.close() }
            runCatching { s.process.destroyForcibly() }
            runCatching { s.reader.interrupt() }
            throw IllegalStateException(ready.error ?: "shell 未能就绪")
        }
        return s
    }

    private fun awaitReady(s: Shell): Result {
        val deadline = System.currentTimeMillis() + READY_TIMEOUT_MS
        val sb = StringBuilder()
        while (System.currentTimeMillis() < deadline) {
            val chunk = s.chunks.poll(200, TimeUnit.MILLISECONDS)
            if (chunk == null) {
                if (!s.process.isAlive) {
                    return Result(
                        false, "", -1,
                        error = "shell 在就绪前退出。输出尾部：\n" + tail(sb.toString())
                    )
                }
                continue
            }
            if (chunk.startsWith("\u0000EOF")) {
                return Result(
                    false, "", -1,
                    error = "shell 输出流结束（就绪前退出）。输出尾部：\n" + tail(sb.toString())
                )
            }
            sb.append(chunk)
            if (sb.indexOf(READY_MARKER) >= 0) {
                return Result(true, "", 0)
            }
        }
        return Result(
            false, "", -1,
            error = "等待 shell 就绪超时。输出尾部：\n" + tail(sb.toString())
        )
    }

    private fun collect(s: Shell, token: String, timeoutSec: Long): Result {
        val endPrefix = Envelope.END_PREFIX + token + ":"
        val deadline = System.currentTimeMillis() + timeoutSec * 1000L
        val sb = StringBuilder()
        var sawEof = false

        while (System.currentTimeMillis() < deadline) {
            val chunk = s.chunks.poll(200, TimeUnit.MILLISECONDS)
            if (chunk == null) {
                if (!s.process.isAlive) break
                continue
            }
            if (chunk.startsWith("\u0000EOF")) {
                sawEof = true
                break
            }
            if (sb.length < Envelope.MAX_OUTPUT_CHARS * 2) sb.append(chunk)
            if (sb.indexOf(endPrefix) >= 0) break
        }

        val parsed = Envelope.parse(sb.toString(), token)
        if (!parsed.finished) {
            val alive = s.process.isAlive
            if (!alive || sawEof) close()
            return Result(
                ok = false,
                output = parsed.output,
                exitCode = -1,
                timedOut = alive,
                error = if (alive) "命令超时（${timeoutSec}s），已放弃等待；shell 仍在运行"
                else "命令执行中 shell 意外退出"
            )
        }
        val code = parsed.exitCode ?: -1
        return Result(code == 0, parsed.output, code)
    }

    private fun tail(s: String): String {
        val t = s.takeLast(1500).trim()
        return if (t.isEmpty()) "（无输出）" else t
    }
}