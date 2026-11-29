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

/** 单次执行的输出上限。工具输出会进模型上下文，不能无限灌。 */
private const val MAX_OUTPUT = 8000

/** 脚本超时。比插件指令宽松：AI 工具常做网络或批量文件操作。 */
private const val TIMEOUT_SEC = 30L

/** 参数声明解析失败时的兜底 schema：空对象参数，模型仍可调用。 */
private const val EMPTY_SCHEMA = "{\"type\":\"object\",\"properties\":{}}"

/**
 * 扩展包 `ai_tools` → [PackageRegistry] 的桥。
 *
 * ## 为什么需要这一层
 *
 * 解析层（[PackageManifestReader]）早就把 `ai_tools` 读成了 [PackageAiTool]，
 * 但那是「包作者声明了什么」，模型调用需要的是 [Tool]。两者之间没有自动关系：
 * `PackageSpec` 刻意不依赖 org.json（为了让 JVM 单测能跑），[Tool] 却必须交出
 * [JSONObject] 参数 schema。这个转换只能发生在能碰 JSON 的一层。
 *
 * 之前缺的就是这一步，后果很硬：包能装、能列、`capabilities` 里还显示「AI工具」，
 * 但模型看不见、也调不动。这类缺口最难发现——没有任何报错，表现和
 * 「模型不会用工具」完全一样。
 *
 * ## 边界
 *
 * - 只读不写：不修改包目录，不碰 [PackageSpec] 与 [PackageManifestReader]。
 * - 幂等：重复调用不会堆积，见 [syncFrom]。
 * - 失败不抛：单个坏包只影响它自己，不能把整个启动流程带崩。
 */
object PackageToolBridge {

    /**
     * 上次注册过的包 id。
     *
     * 只用来识别「这次扫描里已经不存在的包」，把它的工具摘掉。
     * [PackageRegistry] 没有 remove，摘除靠覆盖成空 defs 的包实现。
     */
    private val installedIds = LinkedHashSet<String>()

    /**
     * 扫描 [root] 下的包目录，把每个带 `ai_tools` 的包注册进 [PackageRegistry]。
     *
     * @param root 插件根目录，通常是 `PluginRegistry.rootDir()`，可能为 null
     * @return 本次注册的包数，仅用于日志
     *
     * 幂等性：同 id 的包 [PackageRegistry.install] 是覆盖写，所以重复调用只会
     * 刷新定义；本次不再出现的旧 id 会被覆盖成空工具包，工具随之从
     * [PackageRegistry.activeTools] 里消失。
     */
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

        // 扫描范围必须与 PluginRegistry.reload 一致，否则会出现「插件列表里有这个包、
        // 但它的 AI 工具没注册」的半截状态。reload 扫两处：根目录，以及 packages/
        // 子目录（M2 的兼容位置，不存在时静默跳过）。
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

        // 用 for 而不是 forEach：循环里要 continue，forEach 的 return@forEach
        // 只跳过当前 lambda，语义容易被误读成「跳出整个循环」。
        for (dir in dirs) {
            if (!dir.isDirectory) continue
            // 点目录是备份/暂存区（.backup_xxx / .staging_xxx），不是包。
            if (dir.name.startsWith(".")) continue

            val read = PackageManifestReader.read(dir)
            // 目录里没有清单是常态（用户随手丢的文件），静默跳过，
            // 不把每个无关目录都打成警告刷屏。
            if (read !is ReadResult.Success) continue

            val spec = read.spec
            if (spec.aiTools.isEmpty()) continue

            // 内置包与 ALWAYS_ON 不能被社区包顶掉：install 按 id 覆盖，同名会连
            // defs 一起换掉，等于「装个同名包」就能抽掉 core 的全部工具。
            if (spec.id in PackageRegistry.ALWAYS_ON ||
                PackageRegistry.find(spec.id)?.builtin == true
            ) {
                Logger.w("PkgTool", "扩展包 ${spec.id} 与内置包同名，已跳过")
                continue
            }

            // 工具名必须全局唯一：AgentLoop 把 tools 直接塞进 OpenAI 的 tools 数组，
            // 重名会让服务端 400，模型连一个工具都拿不到。社区包声明 run_command
            // 这类内置名是完全可能的，所以在这里让位给已有包，而不是让它炸掉整张表。
            val taken = takenToolNames(exceptPkgId = spec.id)
            val defs = ArrayList<ToolDef>(spec.aiTools.size)
            for (aiTool in spec.aiTools) {
                if (aiTool.name in taken) {
                    Logger.w("PkgTool", "扩展包 ${spec.id} 的工具 ${aiTool.name} 与已有工具重名，已跳过")
                    continue
                }
                defs.add(buildDef(spec, aiTool))
                taken.add(aiTool.name)
            }

            PackageRegistry.install(
                ToolPackage(
                    id = spec.id,
                    displayName = spec.name.ifBlank { spec.id },
                    description = spec.description.ifBlank { "扩展包 ${spec.id}" },
                    defs = defs,
                    // 社区包：用户可以整包关掉，也可以单工具改权限。
                    builtin = false,
                    category = "扩展包"
                )
            )
            enableIfUnstated(spec.id)
            scanned.add(spec.id)
            pkgCount++
            toolCount += defs.size
        }

        // 上次注册过、这次已不存在（目录被删/改名/清单不再声明 ai_tools）的包：
        // 覆盖成空工具包。包壳会留在注册表里（没有 remove API），但工具已摘除，
        // 模型看不到也调不动——这是这里唯一需要保证的事。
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

    /**
     * 收集已被其它包占用的工具名。
     *
     * @param exceptPkgId 重新扫描同一个包时要排除它自己，否则它上次注册的工具
     *   会把这次的新声明判成重名，包就再也刷不新了。
     */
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

    /**
     * 社区包默认启用，但只在用户从未表态时。
     *
     * 为什么必须显式做：`PackageRegistry.isEnabled` 里 `val default = pkg.builtin`，
     * 对 `builtin = false` 的包默认值是**关闭**。照 builtin=false 原样注册，
     * 工具确实进了注册表，但 `activeTools()` 会把整包跳过——模型仍然看不见，
     * 这次注入等于白做。而 `builtin = true` 又会让用户关不掉，与「社区包可关」冲突。
     *
     * 为什么不能无条件 `setEnabled(id, true)`：那会把用户在设置页明确关掉的包
     * 在下次启动时重新打开，等于用户管不了。
     *
     * 探测「用户是否表态过」：`PackagePrefs.packageEnabled(id, default)` 在 key
     * 不存在时直接返回 default，所以拿 true / false 各问一次——两次相同说明 key
     * 已存在（用户表过态），两次不同说明从未写过。这个探测只读，不改任何状态。
     */
    private fun enableIfUnstated(pkgId: String) {
        val asOn = PackagePrefs.packageEnabled(pkgId, true)
        val asOff = PackagePrefs.packageEnabled(pkgId, false)
        if (asOn == asOff) return
        PackageRegistry.setEnabled(pkgId, true)
    }

    // ------------------------------------------------------------ 单个工具

    /**
     * 把一个 [PackageAiTool] 声明变成 [ToolDef]。
     *
     * 权限走两次归一：先 [PackageAiTool.normalizePermission] 把清单里的手写值
     * （`"ask"`、`" Ask "`、拼错的 `"denny"`）收成三档字符串，再交给
     * [ToolPermission.parse]。fallback 用 ASK 而不是 ALLOW——认不出时宁可少一个
     * 工具能用，也不能多一个工具擅自跑。
     */
    private fun buildDef(spec: PackageSpec, aiTool: PackageAiTool): ToolDef {
        // 包在 try/catch 里：parametersJson 是清单原文，作者写坏一个括号就会抛。
        // 抛出去等于整个包注册失败，代价过大；退化成空 schema 至少让工具能调。
        val parsed = try {
            JSONObject(aiTool.parametersJson)
        } catch (e: Exception) {
            Logger.w("PkgTool", "扩展包 ${spec.id} 的工具 ${aiTool.name} 参数声明无效：${e.message}")
            null
        }

        val schema = parsed ?: JSONObject(EMPTY_SCHEMA)
        // 声明坏了这件事必须让模型看见，否则它会按「没有参数」瞎调，
        // 而作者以为自己写了 schema。
        val description = if (parsed == null) {
            aiTool.description.ifBlank { aiTool.name } +
                "（该工具的 parameters 声明不是合法 JSON，已按无参数处理）"
        } else {
            aiTool.description
        }

        return ToolDef(
            tool = ScriptTool(
                name = aiTool.name,
                description = description,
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

    /**
     * 用包目录里的脚本实现一个 [Tool]。
     *
     * 执行方式对齐 `plugin/PluginRunner`：`/system/bin/sh` + 脚本绝对路径，
     * 工作目录限定在包自己的目录。参数走环境变量而不是命令行——参数是 JSON，
     * 塞进 argv 会被空格和引号撕碎，还要额外做转义。
     */
    private class ScriptTool(
        override val name: String,
        override val description: String,
        override val parameters: JSONObject,
        private val script: File,
        private val workDir: File,
        private val packageId: String
    ) : Tool {

        override fun run(args: JSONObject): ToolResult {
            // 脚本缺失是「包坏了」，不是「程序出错」：如实回失败，让模型停手而不是重试。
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
                // stdout / stderr 分开：失败时要把 stderr 单独交回去，
                // 混在一起就分不清「脚本报错」和「脚本的正常输出」。
                pb.redirectErrorStream(false)
                val env = pb.environment()
                env["BF_TOOL_ARGS"] = args.toString()
                env["BF_TOOL_NAME"] = name
                env["BF_PACKAGE_ID"] = packageId
                env["BF_PACKAGE_DIR"] = workDir.absolutePath

                // 先落到局部 val 再赋给 proc：proc 是可空 var，还要在 finally 里兜底
                // 销毁，用非空局部变量可以避开对可空 var 智能转换的不确定性。
                val p = pb.start()
                proc = p
                p.outputStream.close()   // 工具不需要 stdin

                val out = StringBuilder()
                val err = StringBuilder()
                // 必须先起读线程再 waitFor：管道缓冲区（约 64K）写满后子进程会卡在
                // write 上，waitFor 永远不返回，表现就是「工具无故超时」。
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
                    // content 带上 stdout：脚本常在失败前已经打印了有用信息。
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

        /** 起守护线程把流读进 [sink]，返回该线程供 join。 */
        private fun drain(input: InputStream, sink: StringBuilder): Thread {
            val t = Thread {
                try {
                    input.bufferedReader().use { br ->
                        val buf = CharArray(1024)
                        while (true) {
                            val n = br.read(buf)
                            if (n <= 0) break
                            // 留两倍余量，最终由 trimTo 截到 MAX_OUTPUT。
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