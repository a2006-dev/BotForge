package com.ajx.botforge.term

import android.content.Context
import java.util.concurrent.atomic.AtomicBoolean

class TerminalSession(
    private val context: Context,
    private val onOutput: (String) -> Unit,
    private val onExit: (Int) -> Unit
) {

    @Volatile
    private var pty: Pty? = null

    private var reader: Thread? = null
    private val closed = AtomicBoolean(false)
    private var exitCode = -1

    val isFinished: Boolean get() = closed.get()

    fun start(command: String?): Boolean {
        if (!TerminalEnvironment.isReady(context)) return false
        return try {
            val argv = TerminalEnvironment.buildCommand(context, command)
            val env = TerminalEnvironment.buildPtyEnvironment(context)
            val workDir = context.filesDir

            val p = Pty.start(argv.toTypedArray(), env, workDir)
            pty = p

            runCatching { p.setWindowSize(40, 100) }

            startReader(p)
            true
        } catch (e: Throwable) {
            android.util.Log.e("BotForge/Term", "start() 失败", e)
            onOutput("\r\n启动失败: ${e.message ?: e.javaClass.simpleName}\r\n")
            close()
            false
        }
    }

    private fun startReader(p: Pty) {
        reader = Thread {
            val buf = ByteArray(8192)
            try {
                while (!closed.get()) {
                    val len = p.stdout.read(buf)
                    if (len <= 0) break
                    onOutput(String(buf, 0, len, Charsets.UTF_8))
                }
            } catch (e: Throwable) {
            }
            finish()
        }.apply {
            name = "bf-term-reader"
            isDaemon = true
            start()
        }
    }

    private fun finish() {
        if (!closed.compareAndSet(false, true)) return
        val p = pty
        exitCode = try {
            p?.waitFor() ?: -1
        } catch (e: Throwable) {
            -1
        }
        onOutput("\r\n[会话已结束，退出码 $exitCode]\r\n")
        onExit(exitCode)
    }

    fun write(text: String) {
        if (closed.get()) return
        val out = pty?.stdin ?: return
        try {
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
        } catch (e: Throwable) {
        }
    }

    fun sendControl(ch: Char) = write(ch.toString())

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { pty?.destroy() }
        runCatching { reader?.interrupt() }
        onExit(exitCode)
    }
}