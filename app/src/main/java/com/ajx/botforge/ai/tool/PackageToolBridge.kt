package com.ajx.botforge.ai.tool
import com.ajx.botforge.data.Logger
import com.ajx.botforge.pkg.PackageAiTool
import com.ajx.botforge.pkg.PackageManifestReader
import com.ajx.botforge.pkg.PackageSpec
import com.ajx.botforge.pkg.ReadResult
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit
private const val MAX_OUTPUT = 8000
private const val TIMEOUT_SEC = 30L
object PackageToolBridge {
    private val installedIds = LinkedHashSet<String>()
    @Synchronized
    fun syncFrom(root: File?): Int {
        if (root == null) {
            Logger.w("PkgTool", "插件根目录不可用，跳过扩展包 AI 工具注册")
            return 0
        }
        if (!root.isDirectory) {
            Logger.w("PkgTool", "插件根目录不存在或不是目录：${root.absolutePath}")
            return 0
        }
        val dirs = ArrayList<File>()
        val top = root.listFiles()
        if (top != null) {
            for (f in top) dirs.add(f)
        }
        val nested = File(root, "packages")
        if (nested.isDirectory) {
            val sub = nested.listFiles()
            if (sub != null) {
                for (f in sub) dirs.add(f)
            }
        }
        if (dirs.isEmpty()) return 0
        val scanned = LinkedHashSet<String>()
        var pkgCount = 0
        var toolCount = 0
        for (dir in dirs) {
            if (!dir.isDirectory) continue
            if (dir.name.startsWith(".")) continue
            val read = PackageManifestReader.read(dir)
            if (read !is ReadResult.Success) continue
            val spec = read.spec
            if (spec.aiTools.isEmpty()) continue
            if (spec.id in PackageRegistry.ALWAYS_ON ||
                PackageRegistry.find(spec.id)?.builtin == true
            ) {
                Logger.w("PkgTool", "扩展包 ${spec.id} 与内置包同名，已跳过")
                continue
            }
            val taken = takenToolNames(exceptPkgId = spec.id)
            val defs = ArrayList<ToolDef>(spec.aiTools.size)
            for (aiTool in spec.aiTools) {
                if (aiTool.name in taken) {
                    Logger.w("PkgTool", "扩展包 ${spec.id} 的工具 ${aiTool.name} 与已有工具重名，已跳过")
                    continue
                }
                val def = buildDef(spec, aiTool) ?: continue
                defs.add(def)
                taken.add(aiTool.name)
            }
            PackageRegistry.install(
                ToolPackage(
                    id = spec.id,
                    displayName = spec.name.ifBlank { spec.id },
                    description = spec.description.ifBlank { "扩展包 ${spec.id}" },
                    defs = defs,
                    builtin = false,
                    category = "扩展包"
                )
            )
            enableIfUnstated(spec.id)
            scanned.add(spec.id)
            pkgCount++
            toolCount += defs.size
        }
        for (oldId in installedIds) {
            if (oldId in scanned) continue
            PackageRegistry.install(
                ToolPackage(
                    id = oldId,
                    displayName = oldId,
                    description = "扩展包已移除，其工具已注销",
                    defs = emptyList(),
                    builtin = false
                )
            )
            Logger.i("PkgTool", "扩展包 $oldId 已不存在，注销其工具")
        }
        installedIds.clear()
        installedIds.addAll(scanned)
        Logger.i("PkgTool", "扩展包 AI 工具：$pkgCount 个包 / $toolCount 个工具")
        return pkgCount
    }
    private fun takenToolNames(exceptPkgId: String): MutableSet<String> {
        val out = HashSet<String>()
        val pkgs = PackageRegistry.all()
        for (pkg in pkgs) {
            if (pkg.id == exceptPkgId) continue
            for (def in pkg.defs) {
                out.add(def.tool.name)
            }
        }
        return out
    }
    private fun enableIfUnstated(pkgId: String) {
        val asOn = PackagePrefs.packageEnabled(pkgId, true)
        val asOff = PackagePrefs.packageEnabled(pkgId, false)
        if (asOn == asOff) return
        PackageRegistry.setEnabled(pkgId, true)
    }

    private fun buildDef(spec: PackageSpec, aiTool: PackageAiTool): ToolDef? {
        val schema = ArgsValidator.parseSchema(aiTool.parametersJson)
        if (schema == null) {
            Logger.w(
                "PkgTool",
                "扩展包 ${spec.id} 的工具 ${aiTool.name} 参数声明不是合法 JSON，已跳过该工具（不注册）"
            )
            return null
        }
        val problem = ArgsValidator.declarationProblem(schema)
        if (problem != null) {
            Logger.w(
                "PkgTool",
                "扩展包 ${spec.id} 的工具 ${aiTool.name} 参数声明不符合 ${ArgsValidator.SUBSET_ID}：$problem，已跳过该工具（不注册）"
            )
            return null
        }
        return ToolDef(
            tool = ScriptTool(
                name = aiTool.name,
                description = aiTool.description.ifBlank { aiTool.name },
                parameters = schema,
                script = File(spec.dir, aiTool.entry),
                workDir = spec.dir,
                packageId = spec.id
            ),
            permission = ToolPermission.parse(
                PackageAiTool.normalizePermission(aiTool.permission),
                ToolPermission.ASK
            ),
            note = "来自扩展包 ${spec.id}"
        )
    }
    private class ScriptTool(
        override val name: String,
        override val description: String,
        override val parameters: JSONObject,
        private val script: File,
        private val workDir: File,
        override val packageId: String
    ) : Tool {
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            if (!script.exists()) {
                return ToolResult.fail("入口脚本不存在：${script.name}（扩展包 $packageId）")
            }
            if (!script.isFile) {
                return ToolResult.fail("入口不是文件：${script.name}（扩展包 $packageId）")
            }
            var proc: Process? = null
            return try {
                val pb = ProcessBuilder("/system/bin/sh", script.absolutePath)
                pb.directory(workDir)
                pb.redirectErrorStream(false)
                val env = pb.environment()
                env["BF_TOOL_ARGS"] = args.toString()
                env["BF_TOOL_NAME"] = name
                env["BF_PACKAGE_ID"] = packageId
                env["BF_PACKAGE_DIR"] = workDir.absolutePath
                val p = pb.start()
                proc = p
                p.outputStream.close()   
                val out = StringBuilder()
                val err = StringBuilder()
                val outReader = drain(p.inputStream, out)
                val errReader = drain(p.errorStream, err)
                val finished = p.waitFor(TIMEOUT_SEC, TimeUnit.SECONDS)
                if (!finished) {
                    p.destroyForcibly()
                    outReader.join(500)
                    errReader.join(500)
                    return ToolResult.fail("执行超时（${TIMEOUT_SEC}s），已终止")
                }
                outReader.join(1000)
                errReader.join(1000)
                val code = p.exitValue()
                val stdout = trimTo(out)
                val stderr = trimTo(err)
                if (code == 0) {
                    ToolResult.ok(stdout.ifEmpty { "（无输出）" })
                } else {
                    ToolResult.fail(
                        "退出码 $code：${stderr.ifBlank { "（无错误输出）" }}",
                        stdout
                    )
                }
            } catch (e: Exception) {
                Logger.w("PkgTool", "执行扩展工具 $name 失败：${e.message}")
                ToolResult.fail("执行出错：${e.message ?: "未知原因"}")
            } finally {
                try {
                    proc?.destroy()
                } catch (_: Exception) {
                }
            }
        }
        private fun drain(input: InputStream, sink: StringBuilder): Thread {
            val t = Thread {
                try {
                    input.bufferedReader().use { br ->
                        val buf = CharArray(1024)
                        while (true) {
                            val n = br.read(buf)
                            if (n <= 0) break
                            if (sink.length < MAX_OUTPUT * 2) {
                                synchronized(sink) { sink.appendRange(buf, 0, n) }
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }
            t.isDaemon = true
            t.start()
            return t
        }
        private fun trimTo(sb: StringBuilder): String {
            val s = synchronized(sb) { sb.toString() }.trim()
            return if (s.length > MAX_OUTPUT) s.take(MAX_OUTPUT) + "\n…（已截断）" else s
        }
    }
}