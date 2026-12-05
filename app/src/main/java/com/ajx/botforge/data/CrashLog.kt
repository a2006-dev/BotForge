package com.ajx.botforge.data

import android.content.Context
import android.os.Build
import com.ajx.botforge.App
import com.ajx.botforge.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 崩溃记录。
 *
 * ColorOS 等 ROM 上闪退如果只靠 adb logcat 才能看到，就永远无法从用户侧定位。
 * 这里把未捕获异常的完整堆栈连同设备信息落到磁盘，下次启动时写进运行日志，
 * 用户可以在「运行日志」页直接导出。
 */
object CrashLog {

    private const val DIR = "crash"
    private const val KEEP = 5

    private val fmt = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US)

    private fun dir(ctx: Context): File = File(ctx.filesDir, DIR).apply { mkdirs() }

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(app, thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun write(ctx: Context, thread: Thread, error: Throwable) {
        val body = buildString {
            append("时间: ").append(fmt.format(Date())).append('\n')
            append("版本: ").append(BuildConfig.VERSION_NAME)
                .append(" (").append(BuildConfig.VERSION_CODE).append(")\n")
            append("机型: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
            append("系统: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
            append("ROM: ").append(Build.DISPLAY ?: "").append('\n')
            append("线程: ").append(thread.name).append('\n')
            append('\n')
            append(error.stackTraceToString())
        }
        val f = File(dir(ctx), "crash-${fmt.format(Date())}.log")
        f.writeText(body)
        dir(ctx).listFiles()?.filter { it.name.startsWith("crash-") }
            ?.sortedByDescending { it.name }?.drop(KEEP)?.forEach { runCatching { it.delete() } }
    }

    /** 记录一条不会造成崩溃的典型异常（前台服务被拒等），方便回看现场。 */
    fun note(where: String, error: Throwable) {
        val ctx = runCatching { App.instance }.getOrNull() ?: return
        val body = buildString {
            append("时间: ").append(fmt.format(Date())).append('\n')
            append("版本: ").append(BuildConfig.VERSION_NAME)
                .append(" (").append(BuildConfig.VERSION_CODE).append(")\n")
            append("机型: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
            append("系统: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
            append("位置: ").append(where).append('\n\n')
            append(error.stackTraceToString())
        }
        runCatching {
            val f = File(dir(ctx), "crash-${fmt.format(Date())}.log")
            f.writeText(body)
            dir(ctx).listFiles()?.filter { it.name.startsWith("crash-") }
                ?.sortedByDescending { it.name }?.drop(KEEP)?.forEach { runCatching { it.delete() } }
        }
    }

    fun files(ctx: Context): List<File> =
        dir(ctx).listFiles()?.filter { it.name.startsWith("crash-") }
            ?.sortedByDescending { it.name } ?: emptyList()

    fun allContent(ctx: Context): String {
        val sb = StringBuilder()
        files(ctx).forEach { f ->
            sb.append("══════ 崩溃 ").append(f.name).append(" ══════\n")
            sb.append(runCatching { f.readText() }.getOrDefault("(读取失败)\n"))
            sb.append('\n')
        }
        return sb.toString()
    }

    /** 启动时把最近一次崩溃写进运行日志，不需要专门找文件。 */
    fun reportLastAtStartup(ctx: Context) {
        val last = files(ctx).firstOrNull() ?: return
        val text = runCatching { last.readText() }.getOrNull() ?: return
        val head = text.lineSequence().take(40).joinToString("\n")
        Logger.e("Crash", "上次崩溃已记录（${last.name}）：\n$head")
    }
}
