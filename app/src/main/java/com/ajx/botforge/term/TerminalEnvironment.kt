package com.ajx.botforge.term

import android.content.Context
import android.system.Os
import com.ajx.botforge.data.Logger
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

object TerminalEnvironment {

    const val TERMUX_PREFIX = "/data/data/com.termux/files/usr"
    const val TERMUX_HOME = "$TERMUX_PREFIX/home"
    const val ASSET_ROOTFS = "rootfs/termux-rootfs.tar"
    private const val MARKER = ".bf_ready"
    private const val ROOTFS_VERSION = "termux-bootstrap-2026.11.15"
    private const val ASSET_LOADER = "bin/libbfloader.so"

    sealed class State {
        data object Idle : State()
        data class Unpacking(val percent: Int, val detail: String) : State()
        data object Ready : State()
        data class Failed(val message: String) : State()
    }

    @Volatile
    var state: State = State.Idle
        private set

    fun libDir(context: Context): File = File(context.applicationInfo.nativeLibraryDir)

    fun runLibDir(context: Context): File = File(context.filesDir, "lib").apply { mkdirs() }

    fun ensureRunLibs(context: Context): Boolean {
        runCatching { ensureProot(context).setExecutable(true, false) }
        runCatching { ensureLoader(context).setExecutable(true, false) }
        val src = libDir(context)
        val dst = runLibDir(context)
        val mapping = mapOf(
            "libtalloc.so.2" to "libtalloc.so",
            "libandroid-shmem.so" to "libandroid-shmem.so"
        )
        var ok = true
        mapping.forEach { (soname, real) ->
            val out = File(dst, soname)
            if (out.exists() && out.length() > 0) return@forEach
            val from = File(src, real)
            if (!from.exists()) {
                ok = false
                return@forEach
            }
            runCatching { from.copyTo(out, overwrite = true) }.onFailure { ok = false }
        }
        return ok
    }

    fun prootPath(context: Context): File = ensureProot(context)

    fun ensureProot(context: Context): File {
        val src = File(context.applicationInfo.nativeLibraryDir, "libbfproot.so")
        runCatching { src.setExecutable(true, false) }
        return src
    }


    private fun linkIntoBin(context: Context, libName: String, alias: String): File {
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        val src = File(nativeDir, libName)
        val link = File(runLibDir(context), alias)
        runCatching { link.parentFile?.mkdirs() }

        if (!src.exists() || src.length() <= 0L) return src
        runCatching { src.setExecutable(true, false) }

        val st = runCatching { android.system.Os.lstat(link.absolutePath) }.getOrNull()
        val isLink = st != null && android.system.OsConstants.S_ISLNK(st.st_mode)
        if (st != null) {
            val cur = if (isLink) {
                runCatching { android.system.Os.readlink(link.absolutePath) }.getOrNull()
            } else null
            val stale = cur != src.absolutePath
            if (stale) runCatching { link.delete() }
        }

        if (isLink && runCatching { android.system.Os.readlink(link.absolutePath) }.getOrNull() == src.absolutePath) {
            return link
        }
        runCatching {
            java.nio.file.Files.createSymbolicLink(link.toPath(), src.toPath())
        }

        return src
    }
    fun rootfsDir(context: Context): File = File(context.filesDir, "rootfs")

    fun tmpDir(context: Context): File = File(context.filesDir, "tmp").apply {
        if (!exists()) mkdirs()
        if (!canWrite()) {
            runCatching { deleteRecursively() }
            mkdirs()
        }
    }

    fun userWantsContainer(): Boolean =
        com.ajx.botforge.data.Config.termMode == 1

    fun userHasChosen(): Boolean = com.ajx.botforge.data.Config.termChosen

    fun lastError(): String? = (state as? State.Failed)?.message

    fun hasBinaries(context: Context): Boolean {
        val dir = libDir(context)
        return File(dir, "libbfproot.so").exists() &&
            File(dir, "libtalloc.so").exists() &&
            ensureLoader(context).exists()
    }

    fun isReady(context: Context): Boolean {
        ensureRunLibs(context)
        runCatching { fixBootstrapFallback(rootfsDir(context)) }
        val marker = File(rootfsDir(context), MARKER)
        if (!marker.exists()) return false
        val verOk = runCatching { marker.readText().trim() == ROOTFS_VERSION }.getOrDefault(false)
        if (!verOk) return false
        return hasCoreFiles(rootfsDir(context))
    }

    @Synchronized
    fun ensureReady(context: Context, onProgress: (Int, String) -> Unit = { _, _ -> }): Boolean {
        if (isReady(context)) {
            state = State.Ready
            return true
        }
        val dest = rootfsDir(context)
        return try {
            if (!hasBinaries(context)) {
                state = State.Failed("原生组件缺失")
                return false
            }
            if (!ensureRunLibs(context)) {
                state = State.Failed("运行库准备失败")
                return false
            }
            runCatching {
                val legacy = context.getExternalFilesDir(null)?.let { File(it, "rootfs") }
                if (legacy != null && legacy.exists() && legacy.absolutePath != dest.absolutePath) {
                    legacy.deleteRecursively()
                }
            }
            if (dest.exists() && !File(dest, MARKER).exists()) dest.deleteRecursively()
            dest.mkdirs()

            val totalBytes = runCatching {
                context.assets.open(ASSET_ROOTFS).use { it.available().toLong() }
            }.getOrDefault(0L)
            var unpacked = 0L
            var count = 0
            var linkFallbacks = 0
            var linkCopiesFailed = 0

            state = State.Unpacking(0, "")
            onProgress(0, "")

            context.assets.open(ASSET_ROOTFS).use { raw ->
                GZIPInputStream(raw, 64 * 1024).use { gz ->
                    val tar = TarReader(gz)
                    var entry = tar.nextEntry()
                    while (entry != null) {
                        val e = entry ?: break
                        val name = e.name
                        if (name.isNotEmpty() && !name.contains("..")) {
                            val out = File(dest, name)
                            when {
                                e.isDirectory -> out.mkdirs()

                                e.isSymlink -> {
                                    out.parentFile?.mkdirs()
                                    val created = runCatching {
                                        File(out.absolutePath).delete()
                                        Os.symlink(e.linkName, out.absolutePath)
                                        true
                                    }.getOrDefault(false)
                                    if (!created) {
                                        linkFallbacks++
                                        val target = resolveLinkTarget(dest, name, e.linkName)
                                        if (target != null && target.isFile) {
                                            runCatching {
                                                target.copyTo(out, overwrite = true)
                                                out.setExecutable(true, false)
                                            }.onFailure { linkCopiesFailed++ }
                                        } else {
                                            linkCopiesFailed++
                                        }
                                    }
                                }

                                e.isFile -> {
                                    out.parentFile?.mkdirs()
                                    FileOutputStream(out).use { fos ->
                                        unpacked += tar.copyBody(fos)
                                    }
                                    if (name.startsWith("bin/") || name.startsWith("sbin/") ||
                                        name.startsWith("usr/bin/") || name.startsWith("usr/sbin/")
                                    ) {
                                        out.setExecutable(true, false)
                                    }
                                }

                                else -> tar.copyBody(java.io.OutputStream.nullOutputStream())
                            }
                        } else {
                            tar.copyBody(java.io.OutputStream.nullOutputStream())
                        }
                        count++
                        if (count % 20 == 0 || count < 20) {
                            val pct = if (totalBytes > 0) {
                                ((unpacked * 100) / totalBytes).toInt().coerceIn(0, 99)
                            } else {
                                (count * 100 / 600).coerceIn(0, 99)
                            }
                            state = State.Unpacking(pct, name)
                            onProgress(pct, name)
                        }
                        entry = tar.nextEntry()
                    }
                }
            }
            val expectEnv = File(dest, "bin/env")
            val expectSh = File(dest, "bin/sh")
            val expectBash = File(dest, "bin/bash")
            val expectProot = File(dest, "bin/proot")
            val binCount = File(dest, "bin").list()?.size ?: 0
            val envOk = linkOk(expectEnv)
            val shOk = linkOk(expectSh)
            val bashOk = expectBash.length() > 100_000L
            val prootOk = expectProot.length() > 100_000L
            if (!envOk || !shOk || !bashOk || !prootOk || binCount < 50
            ) {
                state = State.Failed(
                    "rootfs 解包不完整（bin=$binCount " +
                        "env=$envOk sh=$shOk bash=$bashOk proot=$prootOk " +
                        "links=$count 软链接失败=$linkFallbacks 复制失败=$linkCopiesFailed）"
                )
                return false
            }
            runCatching {
                val stageDir = File(dest, "etc/termux/termux-bootstrap/second-stage")
                val lock = File(stageDir, "termux-bootstrap-second-stage.sh.lock")
                if (!lock.exists()) {
                    stageDir.mkdirs()
                    runCatching {
                        java.nio.file.Files.createSymbolicLink(
                            lock.toPath(),
                            File(stageDir, "termux-bootstrap-second-stage.sh").toPath()
                        )
                    }.onFailure {
                        runCatching { lock.writeText("") }
                    }
                }
                File(dest, "etc/profile.d/01-termux-bootstrap-second-stage-fallback.sh").delete()
            }

            listOf(expectEnv, expectSh, expectBash, expectProot).forEach { f ->
                if (f.exists() && !f.canExecute()) runCatching { f.setExecutable(true, false) }
            }

            File(dest, MARKER).writeText(ROOTFS_VERSION)
            state = State.Ready
            onProgress(100, "")
            true
        } catch (e: Throwable) {
            state = State.Failed(e.message ?: e.javaClass.simpleName)
            false
        }
    }

    private fun resolveLinkTarget(dest: File, name: String, linkName: String?): File? {
        if (linkName.isNullOrBlank()) return null
        val raw = linkName.trim()
        val path = if (raw.startsWith("/")) {
            raw
        } else {
            val parent = name.substringBeforeLast('/', "")
            if (parent.isEmpty()) raw else "$parent/$raw"
        }
        val parts = ArrayDeque<String>()
        for (seg in path.split('/')) {
            when (seg) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(seg)
            }
        }
        if (parts.isEmpty()) return null
        return File(dest, parts.joinToString("/"))
    }

    fun linkOk(f: File): Boolean {
        val viaLstat = runCatching {
            android.system.Os.lstat(f.absolutePath)
            true
        }.getOrDefault(false)
        if (viaLstat) return true
        return runCatching { f.parentFile?.list()?.contains(f.name) == true }
            .getOrDefault(false) || f.exists()
    }

    private fun hasCoreFiles(root: File): Boolean {
        val env = File(root, "bin/env")
        val sh = File(root, "bin/sh")
        val bash = File(root, "bin/bash")
        val proot = File(root, "bin/proot")
        return linkOk(env) && linkOk(sh) &&
            bash.length() > 100_000L && proot.length() > 100_000L
    }

    fun loaderPath(context: Context): File = File(libDir(context), "libbfloader.so")

    fun ensureLoader(context: Context): File {
        val src = File(context.applicationInfo.nativeLibraryDir, "libbfloader.so")
        runCatching { src.setExecutable(true, false) }
        return src
    }

    fun dumpDiagnostics(context: Context): String {
        val sb = StringBuilder()
        fun line(k: String, v: Any?) { sb.append(k).append(" = ").append(v).append('\n') }
        val lib = libDir(context)
        val runLib = runLibDir(context)
        val root = rootfsDir(context)
        val ld = loaderPath(context)

        line("time", System.currentTimeMillis())
        line("ROOTFS_VERSION", ROOTFS_VERSION)
        line("nativeLibraryDir", lib.absolutePath)
        line("filesDir", context.filesDir.absolutePath)
        line("rootfsDir", root.absolutePath)
        line("rootfsExists", root.exists())
        line("markerExists", File(root, MARKER).exists())
        line("markerContent", runCatching { File(root, MARKER).readText() }.getOrNull())
        line("binEnvExists", File(root, "bin/env").exists())
        line("binShExists", File(root, "bin/sh").exists())
        line("binBashExists", File(root, "bin/bash").exists())
        line("binProotExists", File(root, "bin/proot").exists())
        line("binBashLength", File(root, "bin/bash").length())
        line("binProotLength", File(root, "bin/proot").length())
        line("libTallocExists", File(root, "lib/libtalloc.so.2").exists())
        line("libAndroidShmemExists", File(root, "lib/libandroid-shmem.so").exists())
        line("prootLoaderExists", File(root, "libexec/proot/loader").exists())
        line("binCount", runCatching { File(root, "bin").list()?.size ?: -1 }.getOrDefault(-2))
        val envF = File(root, "bin/env")
        line("binEnvLength", if (envF.exists()) envF.length() else -1L)

        line("filesExecProbe", runCatching {
            val probe = File(context.filesDir, "probe_exec.sh")
            probe.writeText("#!/system/bin/sh\necho PROBE_OK\n")
            probe.setExecutable(true, false)
            val pb = ProcessBuilder("/system/bin/sh", probe.absolutePath)
            pb.redirectErrorStream(true)
            pb.environment().clear()
            pb.environment()["PATH"] = "/system/bin:/vendor/bin"
            val pr = pb.start()
            val txt = pr.inputStream.bufferedReader().readText().trim()
            pr.waitFor()
            "$txt/${probe.canExecute()}"
        }.getOrElse { "ERR:" + it.javaClass.simpleName })
        line("prootLinkProbe", runCatching {
            val pb = ProcessBuilder(
                File(context.applicationInfo.nativeLibraryDir, "libbfproot.so").absolutePath,
                "--version"
            )
            pb.redirectErrorStream(true)
            pb.environment().clear()
            pb.environment()["LD_LIBRARY_PATH"] =
                context.applicationInfo.nativeLibraryDir
            val pr = pb.start()
            val txt = pr.inputStream.bufferedReader().readText().trim()
            pr.waitFor()
            txt.lines().take(3).joinToString(" | ")
        }.getOrElse { "ERR:" + it.javaClass.simpleName })
        line("ensureProotPath", runCatching { ensureProot(context).absolutePath }.getOrElse { "ERR:" + it.message })
        line("ensureLoaderPath", runCatching { ensureLoader(context).absolutePath }.getOrElse { "ERR:" + it.message })
        line("runLibDirList", runCatching {
            runLibDir(context).list()?.joinToString(",") ?: "null"
        }.getOrElse { "ERR:" + it.message })
        line("copyProbe", runCatching {
            val t = File(runLibDir(context), "copyprobe.bin")
            File(lib, "libtalloc.so").copyTo(t, overwrite = true)
            "${t.exists()}/${t.length()}"
        }.getOrElse { "ERR:" + it.javaClass.simpleName + ":" + it.message })
        line("prootExists", File(lib, "libbfproot.so").exists())
        line("prootLength", File(lib, "libbfproot.so").length())
        line("tallocExists", File(lib, "libtalloc.so").exists())
        line("runLibTallocExists", File(runLib, "libtalloc.so.2").exists())
        line("loaderExists", ld.exists())
        line("loaderLength", ld.length())
        line("loaderCanExec", ld.canExecute())
        line("hasBinaries", hasBinaries(context))
        line("isReady", runCatching { isReady(context) }.getOrDefault(false))

        val argv = buildCommand(context, "echo BF_OK; id; uname -a")
        line("argv", argv.joinToString(" "))
        val envDump = StringBuilder()
        runCatching {
            val pb = ProcessBuilder(argv)
            pb.directory(context.filesDir)
            pb.redirectErrorStream(true)
            pb.environment().clear()
            applyProotEnv(pb.environment(), context)
            envDump.append("LD_LIBRARY_PATH=").append(pb.environment()["LD_LIBRARY_PATH"]).append('\n')
            envDump.append("PROOT_TMP_DIR=").append(pb.environment()["PROOT_TMP_DIR"]).append('\n')
            envDump.append("PROOT_LOADER=").append(pb.environment()["PROOT_LOADER"]).append('\n')
            val proc = pb.start()
            proc.outputStream.close()
            val out = StringBuilder()
            val t = Thread {
                runCatching {
                    proc.inputStream.bufferedReader().use { br ->
                        br.lineSequence().forEach { out.append(it).append('\n') }
                    }
                }
            }
            t.isDaemon = true
            t.start()
            val done = proc.waitFor(30, java.util.concurrent.TimeUnit.SECONDS)
            if (!done) proc.destroyForcibly()
            t.join(1000)
            line("prootTimedOut", !done)
            line("prootExitCode", if (done) proc.exitValue() else -1)
            line("prootOutput", (synchronized(out) { out.toString() }).trim())
        }.onFailure { e ->
            line("prootException", e.javaClass.name + ": " + e.message)
            line("prootStack", e.stackTrace.take(6).joinToString(" | ") { it.toString() })
        }
        sb.append("=== env ===\n").append(envDump)

        val text = sb.toString()
        runCatching { File(context.filesDir, "term_diag.txt").writeText(text) }
        runCatching {
            val pub = File("/storage/emulated/0/Download/bf_terminal_diag.txt")
            pub.writeText(text)
        }.onFailure { line("publicWriteError", it.message) }
        return text
    }

    fun applyProotEnv(env: MutableMap<String, String?>, context: Context) {
        ensureRunLibs(context)
        ensureProot(context)
        ensureLoader(context)
        env["LD_LIBRARY_PATH"] = listOf(
            runLibDir(context).absolutePath,
            libDir(context).absolutePath
        ).joinToString(":")
        val tmp = tmpDir(context)
        runCatching { tmp.mkdirs() }
        env["PROOT_TMP_DIR"] = tmp.absolutePath
        env["PROOT_LOADER"] = ensureLoader(context).absolutePath
        env["PATH"] = "/system/bin:/system/xbin:/vendor/bin:/sbin:/bin"
        env["PROOT_NO_SECCOMP"] = "1"
        env["HOME"] = context.filesDir.absolutePath
        env["TMPDIR"] = tmp.absolutePath
        env["TERM"] = "dumb"
    }

    fun buildPtyEnvironment(context: Context): Map<String, String> {
        val rootfs = rootfsDir(context)
        val lib = libDir(context)
        val runLib = runLibDir(context)
        val tmp = tmpDir(context)
        val env = LinkedHashMap<String, String>()

        env["PROOT_LOADER"] = File(lib, "libbfloader.so").absolutePath
        env["PROOT_TMP_DIR"] = tmp.absolutePath
        env["PROOT_NO_SECCOMP"] = "1"
        val tallocAlias = File(runLib, "libtalloc.so.2")
        val tallocSrc = File(lib, "libtalloc.so")
        if (!tallocAlias.exists() || tallocAlias.length() <= 0L) {
            runCatching { tallocSrc.copyTo(tallocAlias, overwrite = true) }
        }
        val shmemAlias = File(runLib, "libandroid-shmem.so")
        val shmemSrc = File(lib, "libandroid-shmem.so")
        if (!shmemAlias.exists() || shmemAlias.length() <= 0L) {
            runCatching { shmemSrc.copyTo(shmemAlias, overwrite = true) }
        }
        env["LD_LIBRARY_PATH"] = "${runLib.absolutePath}:${lib.absolutePath}"
        val preloads = mutableListOf<String>()
        if (!tallocAlias.exists() || tallocAlias.length() <= 0L) {
            if (tallocSrc.exists()) preloads += tallocSrc.absolutePath
        }
        if (preloads.isNotEmpty()) env["LD_PRELOAD"] = preloads.joinToString(" ")


        env["PATH"] = "/system/bin:/system/xbin:/vendor/bin:/sbin:/bin"
        env["HOME"] = context.filesDir.absolutePath
        env["TMPDIR"] = tmp.absolutePath
        env["TERM"] = "xterm-256color"

        env["BF_ROOTFS"] = rootfs.absolutePath
        return env
    }

    private fun fixBootstrapFallback(dest: File) {
        val stageDir = File(dest, "etc/termux/termux-bootstrap/second-stage")
        val lock = File(stageDir, "termux-bootstrap-second-stage.sh.lock")
        if (!lock.exists()) {
            stageDir.mkdirs()
            runCatching {
                java.nio.file.Files.createSymbolicLink(
                    lock.toPath(),
                    File(stageDir, "termux-bootstrap-second-stage.sh").toPath()
                )
            }.onFailure { runCatching { lock.writeText("") } }
        }
        File(dest, "etc/profile.d/01-termux-bootstrap-second-stage-fallback.sh").delete()
    }

    fun buildHiddenExecCommand(context: Context, readyMarker: String): List<String> {
        val base = buildCommand(context, null)

        val script = buildString {
            append("export PREFIX=").append(TERMUX_PREFIX).append(';')
            append("export PATH=").append(TERMUX_PREFIX).append("/bin:")
                .append(TERMUX_PREFIX).append("/bin/applets:/system/bin;")
            append("export LD_LIBRARY_PATH=").append(TERMUX_PREFIX).append("/lib;")
            append("export HOME=").append(TERMUX_HOME).append(';')
            append("export TMPDIR=").append(TERMUX_PREFIX).append("/tmp;")
            append("export TERM=dumb;")
            append("export LANG=C.UTF-8;")
            append("export PROOT_NO_SECCOMP=1;")
            append("mkdir -p \"\$HOME\" \"\$TMPDIR\" \"")
                .append(TERMUX_PREFIX).append("/var/tmp\" 2>/dev/null;")
            append("cd \"\$HOME\" 2>/dev/null || cd /;")
            append("printf '%s\\n' '").append(readyMarker).append("';")
            append("unset HISTFILE;")
            append("PROMPT_COMMAND='';")
            append("exec bash --noprofile --norc -i")
        }

        return spliceShellScript(base, "$TERMUX_PREFIX/bin/bash", script)
    }

    internal fun spliceShellScript(base: List<String>, bash: String, script: String): List<String> {
        val cut = base.indexOfLast { it == "-c" }
        require(cut >= 1 && base[cut - 1] == bash) {
            "argv 末尾不是 `$bash -c <script>`，无法替换"
        }
        return base.subList(0, cut - 1) + listOf(bash, "-c", script)
    }

    fun buildCommand(context: Context, command: String?): List<String> {
        val pkg = context.packageName
        val rootfs = rootfsDir(context)
        val tmp = tmpDir(context)
        val dataDir = context.applicationInfo.dataDir
        val lib = libDir(context)

        val argv = mutableListOf<String>()
        argv += prootPath(context).absolutePath
        argv += listOf("-r", rootfs.absolutePath, "--kill-on-exit")

        fun bind(src: String, dst: String? = null) {
            val f = File(src)
            val reachable = runCatching { f.exists() || f.canRead() }.getOrDefault(false)
            if (!reachable) return
            if (dst == null || dst == src) {
                argv += listOf("-b", src)
            } else {
                argv += listOf("-b", "$src:$dst")
            }
        }

        bind("/system")
        bind("/apex")
        bind("/vendor")
        File(rootfs, "home").mkdirs()
        runCatching { File(rootfs, "etc/motd").takeIf { !it.exists() }?.writeText("") }

        val linkerCfg = File(rootfs, "linkerconfig").apply { mkdirs() }
        val ldConfig = File(linkerCfg, "ld.config.txt")
        if (!ldConfig.exists() || ldConfig.length() == 0L) {
            runCatching { ldConfig.writeText("[section foo]\n") }
        }

        bind("/dev")
        bind("/proc")
        bind("/sys")
        bind(tmp.absolutePath, "/dev/shm")

        // 应用私有 files 目录挂进容器：插件、桥接脚本都在这里，模型要能直接看到
        val filesGuest = "/data/data/$pkg/files"
        File(rootfs, filesGuest.removePrefix("/")).mkdirs()
        bind(context.filesDir.absolutePath, filesGuest)

        val cfg = com.ajx.botforge.data.Config
        if (!cfg.storageIsolation) {
            bind("/storage/emulated/0", "/sdcard")
            bind("/storage/emulated/0")
        } else {
            val wsHost = File(context.filesDir, "workspace").apply { mkdirs() }
            val wsGuest = cfg.storageWorkspacePath.trim().ifEmpty { "/workspace" }
            bind(wsHost.absolutePath, wsGuest)
            bind(wsHost.absolutePath, "/sdcard")

            val share = cfg.storageReadonlyShare.trim()
            if (share.isNotEmpty()) {
                val shareDir = File(share)
                val shareOk = runCatching {
                    shareDir.isDirectory && shareDir.canRead()
                }.getOrDefault(false)
                if (shareOk) {
                    bind(share, share)
                    Logger.i(
                        "Term",
                        "存储隔离：共享目录已挂载（可写，路径受限，非只读）$share"
                    )
                } else {
                    Logger.w("Term", "存储隔离：共享目录不存在或不可读，跳过 $share")
                }
            }
            Logger.i("Term", "存储隔离：$wsGuest ← ${wsHost.absolutePath}，/sdcard 指向同一目录")
        }

        bind(rootfs.absolutePath, TERMUX_PREFIX)

        argv += listOf("-w", TERMUX_HOME)
        argv += listOf("$TERMUX_PREFIX/bin/bash", "-c")

        val script = buildString {
            append("export PREFIX=").append(TERMUX_PREFIX).append(';')
            append("export PATH=").append(TERMUX_PREFIX).append("/bin;")
            append("export LD_LIBRARY_PATH=").append(TERMUX_PREFIX).append("/lib;")
            append("export HOME=").append(TERMUX_HOME).append(';')
            append("export TMPDIR=").append(TERMUX_PREFIX).append("/tmp;")
            append("export TERM=xterm-256color;")
            append("export LANG=C.UTF-8;")
            append("export PROOT_NO_SECCOMP=1;")
            append("mkdir -p \"\$HOME\" \"\$TMPDIR\" \"")
                .append(TERMUX_PREFIX).append("/var/tmp\" 2>/dev/null;")
            append("cd \"\$HOME\" 2>/dev/null || cd /;")
            if (command != null) {
                append("exec bash -lc ").append(shellQuote(command))
            } else {
                append("exec script -q -c 'exec bash -il' /dev/null")
            }
        }
        argv += script
        return argv
    }

    fun storageModeSummary(context: Context): String {
        val cfg = com.ajx.botforge.data.Config
        val isolated = runCatching { cfg.storageIsolation }.getOrDefault(false)
        if (!isolated) {
            return "全盘访问：/storage/emulated/0\n" +
                "/sdcard 与 /storage/emulated/0 都是整个外部存储，可读写"
        }
        val wsGuest = runCatching { cfg.storageWorkspacePath }.getOrDefault("/workspace")
            .trim().ifEmpty { "/workspace" }
        val wsHost = File(context.filesDir, "workspace").apply { mkdirs() }.absolutePath
        val share = runCatching { cfg.storageReadonlyShare }.getOrDefault("").trim()
        val shareLine = if (share.isNotEmpty() && File(share).isDirectory) {
            "；共享 $share（可写，proot 不支持只读绑定）"
        } else {
            "；无共享目录"
        }
        return "隔离工作区：$wsGuest ← $wsHost\n" +
            "/sdcard 指向同一目录$shareLine"
    }

    private fun shellQuote(s: String): String = "'" + s.replace("'", "'\\''") + "'"


    fun exec(context: Context, command: String, timeoutSec: Long = 60): ExecResult {
        if (!isReady(context)) return ExecResult(-1, "", "环境未初始化")
        val argv = buildCommand(context, command)
        return try {
            val pb = ProcessBuilder(argv)
            pb.directory(context.filesDir)
            pb.redirectErrorStream(true)
            pb.environment().clear()
            applyProotEnv(pb.environment(), context)
            val proc = pb.start()
            val output = StringBuilder()
            BufferedReader(InputStreamReader(proc.inputStream)).forEachLine {
                output.appendLine(it)
            }
            if (!proc.waitFor(timeoutSec, TimeUnit.SECONDS)) {
                proc.destroyForcibly()
                ExecResult(-1, output.toString(), "执行超时")
            } else {
                ExecResult(proc.exitValue(), output.toString(), null)
            }
        } catch (e: Throwable) {
            ExecResult(-1, "", e.message ?: e.javaClass.simpleName)
        }
    }

    data class ExecResult(val code: Int, val output: String, val error: String?) {
        val ok: Boolean get() = code == 0
    }
}