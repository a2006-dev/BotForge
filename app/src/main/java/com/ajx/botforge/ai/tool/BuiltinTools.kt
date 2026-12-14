package com.ajx.botforge.ai.tool
import com.ajx.botforge.App
import com.ajx.botforge.term.HiddenExec
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.HostFiles
import com.ajx.botforge.data.Logger
import com.ajx.botforge.term.LinuxShell
import com.ajx.botforge.term.TerminalEnvironment
import com.ajx.botforge.term.WorkspaceGuard
import com.ajx.botforge.plugin.PluginBridge
import com.ajx.botforge.plugin.PluginCommand
import com.ajx.botforge.plugin.PluginRegistry
import com.ajx.botforge.plugin.PluginRunner
import com.ajx.botforge.qq.MediaOutbox
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
object BuiltinTools {
    private const val MAX_OUT = 2000
    fun all(): List<Tool> {
        ensureRegistered()
        return PackageRegistry.activeTools()
    }
    @Volatile
    private var registered = false
    @Synchronized
    fun ensureRegistered() {
        if (registered) return
        PackageRegistry.installAll(BuiltinPackages.all())
        registered = true
        val (pkgs, tools) = PackageRegistry.stats()
        com.ajx.botforge.data.Logger.i("Pkg", "已注册 $pkgs 个可用包，$tools 个工具")
    }
    object RunCommandTool : Tool {
        override val name = "run_command"
        override val description =
            "在手机的 Termux 用户空间（proot 容器，非 root，apt/pkg 包管理）里" +
                "执行一条或多行 shell 命令，返回标准输出与标准错误合并后的文本。" +
                "支持管道、重定向、&&、for 循环、heredoc；装软件用 pkg install / apt install（Termux 的 deb 仓库，需要联网），" +
                "预装的是 bash / coreutils / curl，python3、git、gcc 不在预装里。" +
                "多条命令可直接换行写在一起，会按顺序执行。" +
                "宿主存储挂在 /sdcard，家目录是容器内的 /data/data/com.termux/files/home。" +
                "每条命令都有独立退出码；安装类慢命令可把 timeout 调到 300。" +
                "不要用它做破坏性操作（rm -rf /、改系统分区）。"
        override val parameters: JSONObject = JSONObject()
            .put("type", "object")
            .put(
                "properties",
                JSONObject()
                    .put(
                        "cmd",
                        JSONObject()
                            .put("type", "string")
                            .put("description", "要执行的 shell 命令，例如 ls -la /sdcard 或 curl -I https://example.com")
                    )
                    .put(
                        "workdir",
                        JSONObject()
                            .put("type", "string")
                            .put("description", "容器内的工作目录，绝对路径，可省略，默认容器家目录 /data/data/com.termux/files/home")
                    )
                    .put(
                        "timeout",
                        JSONObject()
                            .put("type", "integer")
                            .put("description", "超时秒数，默认 120，最长 300")
                    )
            )
            .put("required", JSONArray().put("cmd"))
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            val cmd = args.optString("cmd").trim()
            if (cmd.isEmpty()) return ToolResult.fail("cmd 不能为空")
            val workdir = args.optString("workdir").takeIf { it.isNotBlank() }
            val timeout = args.optInt("timeout", 120).coerceIn(5, 300).toLong()
            var execCmd = cmd
            var execWorkdir = workdir
            if (Config.workspaceIsolation) {
                val wrapped = WorkspaceGuard.normalize(cmd, Config.workspaceRoot)
                    ?: return ToolResult.fail(
                        "命令被 /workspace 隔离模式拒绝：包含工作区（${Config.workspaceRoot}）" +
                            "之外的路径、越界的 cd，或无法判定的目录切换。请改在工作区内操作。",
                        "隔离模式是字符串级防护，不是沙箱；被拒绝不代表命令一定有害，" +
                            "只是无法在文本层面确认它留在工作区内。"
                    )
                execCmd = wrapped
                execWorkdir = null
            }
            val r = HiddenExec.run(App.instance, execCmd, timeout, execWorkdir)
            r.error?.let { err ->
                return ToolResult.fail("错误：$err", r.output, r.exitCode)
            }
            if (r.timedOut) {
                return ToolResult.fail("命令超时（${timeout}s），已终止", r.output, r.exitCode)
            }
            if (r.exitCode != 0) {
                val body = r.output.ifEmpty { "（无输出）" }
                return ToolResult.fail("命令退出码 ${r.exitCode}", body, r.exitCode)
            }
            return ToolResult.ok(
                if (r.output.isEmpty()) "（无输出，退出码 ${r.exitCode}）" else r.output,
                r.exitCode
            )
        }
    }
    object DiagnoseTerminalTool : Tool {
        override val name = "diagnose_terminal"
        override val description =
            "诊断 Linux 容器为什么无法执行命令。会把环境状态与一次真实 proot 试跑的" +
                "退出码/输出写入 /sdcard/Download/bf_terminal_diag.txt。" +
                "当 run_command 报 execve 权限错误、找不到命令、或怀疑容器没起来时调用它。"
        override val parameters: JSONObject = JSONObject()
            .put("type", "object")
            .put("properties", JSONObject())
            .put("required", JSONArray())
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            return try {
                val text = TerminalEnvironment.dumpDiagnostics(App.instance)
                ToolResult.ok(
                    "自检完成，已写入 /sdcard/Download/bf_terminal_diag.txt\n\n" +
                        text.take(1800)
                )
            } catch (e: Throwable) {
                ToolResult.fail(
                    "自检失败：" + e.javaClass.simpleName + " " + (e.message ?: "")
                )
            }
        }
    }
    object WebSearchTool : Tool {
        override val name = "web_search"
        override val description =
            "用手机上的浏览器真实联网搜一下，返回搜索结果页的正文与链接。" +
                "问最新消息、价格、版本、赛事、新闻这类需要现查的东西时用它，不要凭记忆回答。" +
                "搜不到会照实说，不会编造。"
        override val parameters: JSONObject = JSONObject()
            .put("type", "object")
            .put(
                "properties",
                JSONObject()
                    .put(
                        "query",
                        JSONObject()
                            .put("type", "string")
                            .put("description", "搜索关键词，像人在搜索框里打的那样，别太长")
                    )
            )
            .put("required", JSONArray().put("query"))
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            val q = args.optString("query").trim()
            if (q.isEmpty()) return ToolResult.fail("query 不能为空")
            Logger.i("Search", "工具检索：$q")
            val page = com.ajx.botforge.ai.WebSearch.search(q)
                ?: return ToolResult.fail("没搜到可用结果（页面没打开或被拦了），换个关键词或稍后再试")
            val body = page.content.take(MAX_OUT * 3)
            val links = page.links.take(12).joinToString("\n") { "- " + it.first.take(40) + "\n  " + it.second }
            val out = buildString {
                append("关键词：").append(q).append('\n')
                if (page.title.isNotBlank()) append("页面标题：").append(page.title).append('\n')
                append("----\n").append(body)
                if (links.isNotBlank()) append("\n----\n链接：\n").append(links)
            }
            return ToolResult.ok(out.ifBlank { "（页面是空的）" })
        }
    }
    object ReadFileTool : Tool {
        override val name = "read_file"
        override val description =
            "读取手机上某个文本文件的内容。路径写宿主路径（/sdcard/Download/x.txt）。" +
                "超过 8000 字符会截断。"
        override val parameters: JSONObject = JSONObject()
            .put("type", "object")
            .put(
                "properties",
                JSONObject()
                    .put(
                        "path",
                        JSONObject()
                            .put("type", "string")
                            .put("description", "文件绝对路径")
                    )
                    .put(
                        "max_chars",
                        JSONObject()
                            .put("type", "integer")
                            .put("description", "最多返回多少个字符，默认 8000")
                    )
            )
            .put("required", JSONArray().put("path"))
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            val path = args.optString("path").trim()
            if (path.isEmpty()) return ToolResult.fail("path 不能为空")
            val max = args.optInt("max_chars", 8000).coerceIn(200, 40000)
            val f = File(path)
            if (f.isDirectory) {
                return ToolResult.fail("$path 是目录，请用 run_command 的 ls")
            }
            val entry = HostFiles.find(path) ?: return ToolResult.fail(fileMissing(path))
            if (entry.size > 2L * 1024 * 1024) {
                return ToolResult.fail(
                    "文件太大（" + (entry.size / 1024) + " KB），请用 run_command 配合 head/sed 分段读。"
                )
            }
            val text = entry.readBytes()?.toString(Charsets.UTF_8)
                ?: return ToolResult.fail("读取失败：系统没让读这个文件")
            return ToolResult.ok(
                if (text.length <= max) text
                else text.take(max) + "\n…（已截断，原文 ${text.length} 字符）"
            )
        }
    }
    object WriteFileTool : Tool {
        override val name = "write_file"
        override val description =
            "把文本写入本应用有权访问的文件，父目录不存在时自动创建。" +
                "路径必须是绝对宿主路径，例如 /sdcard/Download/note.txt。" +
                "append 为 false（默认值）时整份覆盖：目标已存在则先被清空，原内容不可恢复；" +
                "append 为 true 时追加到末尾并保留原内容。写入前会检查目标是否存在，" +
                "返回结果给出实际写入的绝对路径、写入前后字节数以及本次是否覆盖了已有文件。"
        override val parameters: JSONObject = JSONObject()
            .put("type", "object")
            .put(
                "properties",
                JSONObject()
                    .put(
                        "path",
                        JSONObject()
                            .put("type", "string")
                            .put("description", "目标文件绝对路径")
                    )
                    .put(
                        "content",
                        JSONObject()
                            .put("type", "string")
                            .put("description", "要写入的完整文本")
                    )
                    .put(
                        "append",
                        JSONObject()
                            .put("type", "boolean")
                            .put("description", "true 为追加，默认 false 覆盖")
                    )
            )
            .put("required", JSONArray().put("path").put("content"))
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            val path = args.optString("path").trim()
            if (path.isEmpty()) return ToolResult.fail("path 不能为空")
            val content = args.optString("content")
            val append = args.optBoolean("append", false)
            return try {
                val f = File(path)
                f.parentFile?.mkdirs()
                val existed = f.exists() && f.isFile
                val before = if (existed) f.length() else 0L
                if (append) f.appendText(content) else f.writeText(content)
                val after = f.length()
                val mode = when {
                    append -> "已追加"
                    existed -> "已覆盖"
                    else -> "已新建"
                }
                ToolResult.ok(
                    "$mode：${f.absolutePath}（写入前 $before 字节 → 写入后 $after 字节，" +
                        "目标原状态：${if (existed) "已存在，原内容已被替换" else "不存在"}）"
                )
            } catch (e: Exception) {
                ToolResult.fail(
                    "写入失败：${e.message}（若是 /sdcard 路径，需已授予存储权限）"
                )
            }
        }
    }
    object SendToUserTool : Tool {
        override val name = "send_to_user"
        override val description =
            "把手机上的一个文件发给当前对话的用户。支持图片（png/jpg/jpeg/gif/webp）" +
                "与常见文档（pdf/txt/csv/zip/log/md/json）。" +
                "这是异步的：文件会在本轮回复之后才发出，发送成败不会即时返回给你，" +
                "所以不要在回复里向用户断言「已经发出去了」。需要给用户看截图、图表、导出的文件时用它。" +
                "不要用它发送密钥、密码、私密照片等敏感内容。"
        override val parameters: JSONObject = JSONObject()
            .put("type", "object")
            .put(
                "properties",
                JSONObject()
                    .put(
                        "path",
                        JSONObject()
                            .put("type", "string")
                            .put(
                                "description",
                                "手机上文件的绝对路径，例如 /sdcard/DCIM/Screenshots/a.png"
                            )
                    )
                    .put(
                        "caption",
                        JSONObject()
                            .put("type", "string")
                            .put("description", "可选，给用户看的一句话说明")
                    )
            )
            .put("required", JSONArray().put("path"))
        private const val MAX_IMAGE_BYTES = 10L * 1024 * 1024
        private const val MAX_FILE_BYTES = 20L * 1024 * 1024
        private val IMAGE_EXTS = listOf("png", "jpg", "jpeg", "gif", "webp")
        private val FILE_EXTS = listOf("pdf", "txt", "csv", "zip", "log", "md", "json")
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            val path = args.optString("path").trim()
            if (path.isEmpty()) return ToolResult.fail("path 不能为空")
            val caption = args.optString("caption").trim()
            val f = File(path)
            if (f.isDirectory) return ToolResult.fail("$path 不是普通文件（可能是目录）")
            val ext = f.extension.lowercase()
            val kind = when {
                IMAGE_EXTS.contains(ext) -> MediaOutbox.Kind.IMAGE
                FILE_EXTS.contains(ext) -> MediaOutbox.Kind.FILE
                else -> return ToolResult.fail(
                    "不支持的文件类型：${if (ext.isEmpty()) "（无扩展名）" else ".$ext"}。" +
                        "图片支持 ${IMAGE_EXTS.joinToString("/")}，" +
                        "文档支持 ${FILE_EXTS.joinToString("/")}。"
                )
            }
            val entry = HostFiles.find(path) ?: return ToolResult.fail(fileMissing(path))
            val limit = if (kind == MediaOutbox.Kind.IMAGE) MAX_IMAGE_BYTES else MAX_FILE_BYTES
            if (entry.size > limit) {
                return ToolResult.fail(
                    "文件太大：${entry.size / 1024} KB，上限 ${limit / 1024 / 1024} MB" +
                        "（QQ 上传有配额）。可以先用 run_command 压缩或截断再发。"
                )
            }
            return try {
                val bytes = entry.readBytes()
                    ?: return ToolResult.fail("读取失败：系统没让读 $path")
                val saved = MediaOutbox.submit(bytes, entry.name, kind, note = caption)
                    ?: return ToolResult.fail("写入待发队列失败，请查看应用日志")
                val kindText = if (kind == MediaOutbox.Kind.IMAGE) "图片" else "文件"
                ToolResult.ok(
                    "已排队：$saved（${bytes.size} 字节，$kindText）。" +
                        "它会在本轮回复之后发给用户；" +
                        "发送失败时用户看不到这个文件，你也不会收到通知。" +
                        "回复里请说「发给你了」之类留有余地的话，不要断言一定送达。"
                )
            } catch (e: Exception) {
                ToolResult.fail("读取或登记文件失败：${e.message}")
            }
        }
    }
    object ListPluginsTool : Tool {
        override val name = "list_plugins"
        override val description = "列出手机上已安装的 BotForge 插件及其可用指令。"
        override val parameters: JSONObject = noParams()
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            val list = PluginRegistry.groups()
            if (list.isEmpty()) return ToolResult.ok("当前没有安装任何插件。")
            val sb = StringBuilder("已安装 ${list.size} 个插件：\n")
            for (p in list) {
                sb.append("\n- ${p.name} v${p.version} (${p.id})\n")
                sb.append("  ${p.description}\n")
                for (c in p.commands) {
                    sb.append(" 指令：${c.usage} — ${c.description}\n")
                }
            }
            return ToolResult.ok(sb.toString().trim())
        }
    }
    private fun fileMissing(path: String): String =
        "找不到这个文件：$path。" +
            "要么路径不对，要么它在应用无权读的位置（Android 11 起应用只能读自己的目录，" +
            "别人的 /sdcard 文件要经过媒体库，加密或非媒体后缀的文件可能根本查不到）。" +
            "可以先用 run_command 的 ls 确认它在不在。"

    private fun bridgeOf(ctx: AuditContext, argText: String): PluginBridge.Ctx? {
        if (ctx.scene != "group" && ctx.scene != "c2c") return null
        val bot = Config.loadBots().firstOrNull { it.id == ctx.botId } ?: return null
        val app = runCatching { com.ajx.botforge.App.instance }.getOrNull() ?: return null
        return PluginBridge.Ctx(
            bot = bot,
            scene = ctx.scene,
            groupOpenId = ctx.groupOpenId,
            userOpenId = ctx.userOpenId.orEmpty(),
            messageId = "",
            text = argText,
            appContext = app
        )
    }

    object RunPluginTool : Tool {
        override val name = "run_plugin"
        override val description =
            "执行一个已安装插件的指令。指令名用插件清单里出现过的那一个，不要自己编。" +
                "用户用自然语言说要做某件事，只要插件清单里有对得上的指令，就直接用它，" +
                "不要让用户改发斜杠命令，也不要先问要不要执行。" +
                "同一件事有多种说法时按目的选，不按字面选。"
        override val parameters: JSONObject = JSONObject()
            .put("type", "object")
            .put(
                "properties",
                JSONObject()
                    .put(
                        "command",
                        JSONObject()
                            .put("type", "string")
                            .put("description", "指令名，不带斜杠，例如 sysinfo")
                    )
                    .put(
                        "args",
                        JSONObject()
                            .put("type", "string")
                            .put("description", "传给指令的参数，空格分隔，可为空")
                    )
            )
            .put("required", JSONArray().put("command"))
        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            val name = args.optString("command").trim().removePrefix("/")
            if (name.isEmpty()) return ToolResult.fail("command 不能为空")
            val cmd: PluginCommand = PluginRegistry.find(name)
                ?: return ToolResult.fail("没有名为 $name 的指令", "可先调用 list_plugins 查看。")
            if (cmd.confirm) {
                return ToolResult.fail(
                    "指令 $name 在插件里声明了需要确认，这条路不执行它。" +
                        "把这条指令的作用和影响如实告诉用户，让用户明确同意后再由你决定是否走确认流程；" +
                        "不要谎称已经执行。"
                )
            }
            if (ctx.scene != "internal") {
                val deny = com.ajx.botforge.plugin.PluginGuard.gate(
                    ctx.scene, ctx.userOpenId.orEmpty(), ctx.groupOpenId
                )
                if (deny != null) return ToolResult.fail(deny)
            }
            if (ctx.scene == "group") {
                val bot = Config.loadBots().firstOrNull { it.id == ctx.botId }
                if (bot != null) {
                    val ev = com.ajx.botforge.qq.BotClient.Event(
                        scene = "group",
                        groupOpenId = ctx.groupOpenId,
                        userOpenId = ctx.userOpenId.orEmpty(),
                        messageId = "",
                        content = args.optString("args").trim(),
                        raw = JSONObject(),
                        images = emptyList()
                    )
                    val hit = PluginRegistry.findHostOf(name)
                    if (!com.ajx.botforge.qq.ContextBuilder.pluginAllowed(
                            bot, ev, name, hit
                        )
                    ) {
                        return ToolResult.fail(
                            "这个群没有开放「$name」这条插件指令。想用的话去 群管理 → 本群 → 允许的插件 里加上。"
                        )
                    }
                }
            }
            val scene = if (ctx.scene == "group") "group" else "c2c"
            if (!cmd.allows(scene)) {
                return ToolResult.fail(
                    "指令 $name 只允许在" + (if (scene == "group") "私聊" else "群聊") +
                        "里执行，当前场景不允许。如实告诉用户在哪个场景才可用。"
                )
            }
            val argList = args.optString("args").trim()
                .split(Regex("\\s+")).filter { it.isNotEmpty() }
            val argText = args.optString("args").trim()
            val r = PluginRunner.run(cmd, argList, App.instance, bridgeOf(ctx, argText))
            if (!r.ok) return ToolResult.fail(r.output)
            if (r.output.isEmpty()) return ToolResult.ok("（无输出）")
            return ToolResult.ok(
                if (r.output.length > MAX_OUT) r.output.take(MAX_OUT) + "\n…（已截断）" else r.output
            )
        }
    }
}
