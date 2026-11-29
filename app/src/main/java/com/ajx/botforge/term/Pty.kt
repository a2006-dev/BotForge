package com.ajx.botforge.term

import android.util.Log
import java.io.File
import java.io.FileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class Pty private constructor(
    val pid: Int,
    val masterFd: Int,
    private val masterFileDescriptor: FileDescriptor
) {
    val stdout: InputStream = FileInputStream(masterFileDescriptor)

    val stdin: OutputStream = FileOutputStream(masterFileDescriptor)

    fun waitFor(): Int = waitForPid(pid)

    fun setWindowSize(rows: Int, cols: Int): Boolean =
        setPtyWindowSize(masterFd, rows, cols) == 0

    fun destroy() {
        runCatching { android.os.Process.sendSignal(pid, 1) }
        runCatching { android.os.Process.sendSignal(pid, 9) }
        runCatching { stdout.close() }
        runCatching { stdin.close() }
    }

    companion object {
        private const val TAG = "BfPty"

        init {
            System.loadLibrary("bfpty")
        }

        @Throws(IOException::class)
        fun start(
            command: Array<String>,
            environment: Map<String, String>,
            workingDir: File
        ): Pty {
            val envArray = environment.map { "${it.key}=${it.value}" }.toTypedArray()
            val info = createSubprocess(command, envArray, workingDir.absolutePath)
                ?: throw IOException("forkpty 失败，详见 logcat 的 BfPty 标签")

            val pid = info[0]
            val fd = info[1]
            if (pid <= 0 || fd < 0) {
                throw IOException("forkpty 返回异常值: pid=$pid fd=$fd")
            }

            Log.d(TAG, "PTY 已建立: pid=$pid fd=$fd cmd=${command.firstOrNull()}")
            return Pty(pid, fd, reflectFileDescriptor(fd))
        }

        private fun reflectFileDescriptor(fd: Int): FileDescriptor {
            val descriptor = FileDescriptor()
            try {
                val field = FileDescriptor::class.java.getDeclaredField("descriptor")
                field.isAccessible = true
                field.set(descriptor, fd)
            } catch (e: Throwable) {
                throw IOException("无法把 fd $fd 转成 FileDescriptor", e)
            }
            return descriptor
        }

        @JvmStatic
        private external fun createSubprocess(
            cmdArray: Array<String>,
            envArray: Array<String>,
            workingDir: String
        ): IntArray?

        @JvmStatic
        private external fun waitForPid(pid: Int): Int

        @JvmStatic
        private external fun setPtyWindowSize(fd: Int, rows: Int, cols: Int): Int
    }
}