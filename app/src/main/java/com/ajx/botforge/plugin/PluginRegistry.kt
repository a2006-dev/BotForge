package com.ajx.botforge.plugin

import android.content.Context
import com.ajx.botforge.ai.tool.PackagePrefs
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.pkg.PackageManifestReader
import com.ajx.botforge.pkg.PackageSpec
import com.ajx.botforge.pkg.ReadResult
import java.io.File
import org.json.JSONObject

object PluginRegistry {
    private var ctxRef: Context? = null
    private var pluginDir: File? = null

    private val plugins = mutableListOf<PluginManifest>()
    private val commandIndex = mutableMapOf<String, PluginCommand>()
    private val cmdOwner = mutableMapOf<String, CommandHost>()
    private val hookIndex = mutableMapOf<String, MutableList<HookEntry>>()
    private val v2Groups = mutableListOf<CommandGroup>()
    private val v2Specs = mutableMapOf<String, PackageSpec>()
    private val loadedIds = mutableSetOf<String>()

    @Volatile
    private var loaded = false

    fun init(ctx: Context) {
        ctxRef = ctx.applicationContext
        pluginDir = resolvePluginDir(ctx.applicationContext)
        pluginDir?.mkdirs()
        ensureExamples()
        runCatching { migrateLegacyLayout(pluginDir) }
            .onFailure { Logger.w("Plugin", "目录迁移失败（不影响加载）：${it.message}") }
    }

    private fun resolvePluginDir(ctx: Context): File {
        val dir = File(ctx.filesDir, "plugins")
        dir.mkdirs()
        runCatching { migrateFromExternal(ctx, dir) }
            .onFailure { Logger.w("Plugin", "迁移旧插件目录失败：${it.message}") }
        return dir
    }

    fun containerDir(): String {
        val pkg = ctxRef?.packageName ?: "com.ajx.botforge"
        return "/data/data/$pkg/files/plugins"
    }

    private fun migrateFromExternal(ctx: Context, dest: File) {
        val old = ctx.getExternalFilesDir("plugins") ?: return
        if (!old.isDirectory) return
        val children = old.listFiles() ?: return
        var moved = 0
        for (f in children) {
            if (!f.isDirectory) continue
            if (f.name.startsWith(".")) continue
            if (f.name == "packages") {
                val sub = f.listFiles() ?: continue
                val destPkg = File(dest, "packages")
                destPkg.mkdirs()
                for (s in sub) {
                    if (!s.isDirectory || s.name.startsWith(".")) continue
                    val target = File(destPkg, s.name)
                    if (target.exists()) continue
                    if (copyDir(s, target)) moved++
                }
                continue
            }
            val target = File(dest, f.name)
            if (target.exists()) continue
            if (copyDir(f, target)) moved++
        }
        if (moved > 0) Logger.i("Plugin", "已从旧目录迁移 $moved 个插件到 ${dest.absolutePath}")
    }

    private fun copyDir(src: File, dest: File): Boolean = runCatching {
        dest.mkdirs()
        val items = src.listFiles() ?: return@runCatching false
        for (f in items) {
            val t = File(dest, f.name)
            if (f.isDirectory) copyDir(f, t) else f.copyTo(t, overwrite = true)
        }
        true
    }.getOrDefault(false)

    fun rootDir(): File? = pluginDir

    @Synchronized
    fun reload() {
        plugins.clear()
        commandIndex.clear()
        cmdOwner.clear()
        hookIndex.clear()
        v2Groups.clear()
        v2Specs.clear()
        loadedIds.clear()
        loaded = false

        val root = pluginDir ?: return
        scanDir(root)
        val packages = File(root, "packages")
        if (packages.isDirectory) {
            scanDir(packages)
        }
        loaded = true
        Logger.i(
            "Plugin",
            "已加载 ${plugins.size} 个插件、${v2Specs.size} 个 v2 包，${commandIndex.size} 条指令"
        )
        runCatching { autoSubscribeMemberEvents() }
            .onFailure { Logger.w("Plugin", "自动订阅入群事件失败：${it.message}") }
    }

    /**
     * 装了声明 group.member.add 的插件，就把机器人的入群事件订阅打开。
     * 这一步不该让用户自己去机器人编辑页找开关：不开 intents 里就没有 1<<24，
     * 服务器根本不会推 GROUP_MEMBER_ADD，插件装好了也一声不响。
     */
    private fun autoSubscribeMemberEvents() {
        if (hookIndex[PluginHooks.EVENT_GROUP_MEMBER_ADD].isNullOrEmpty()) return
        val bots = Config.loadBots()
        val need = bots.filter { !it.memberEventEnabled }
        if (need.isEmpty()) return
        Config.saveBots(
            bots.map { if (it.memberEventEnabled) it else it.copy(memberEventEnabled = true) }
        )
        Logger.i("Plugin", "有插件需要入群事件，已为 ${need.size} 个机器人自动打开订阅")
        // 已经连上的机器人要重连一次，鉴权包才会带上新的 intents。
        runCatching { com.ajx.botforge.qq.BotManager.reloadStored() }
            .onFailure { Logger.w("Plugin", "重连机器人失败（下次重连会生效）：${it.message}") }
    }

    private fun scanDir(parent: File) {
        val dirs = parent.listFiles { f -> f.isDirectory && !f.name.startsWith(".") } ?: return
        for (d in dirs.sortedBy { it.name }) {
            val mf = File(d, "plugin.json")
            if (!mf.isFile) {
                val v2 = File(d, PackageManifestReader.MANIFEST_JSON).isFile ||
                    File(d, PackageManifestReader.TOOL_JSON).isFile
                if (v2) {
                    scanV2Dir(d)
                } else if (d.listFiles().isNullOrEmpty()) {
                    Logger.w("Plugin", "跳过 ${d.name}：目录是空的，包没解开")
                } else {
                    Logger.w(
                        "Plugin",
                        "跳过 ${d.name}：没有 plugin.json，也没有 manifest.json 或 tool.json，" +
                            "认不出这是什么格式的包"
                    )
                }
                continue
            }
            val manifest = try {
                PluginManifest.parse(JSONObject(mf.readText()), d)
            } catch (e: Exception) {
                Logger.w("Plugin", "解析失败 ${d.name}: ${e.message}")
                null
            }
            if (manifest == null) {
                Logger.w("Plugin", "跳过 ${d.name}：manifest 格式错误")
                continue
            }
            if (loadedIds.contains(manifest.id)) {
                Logger.w("Plugin", "跳过 ${d.name}：插件 ${manifest.id} 已加载")
                continue
            }
            if (manifest.api > PluginManifest.CURRENT_API) {
                Logger.w("Plugin", "跳过 ${manifest.id}：要求协议 v${manifest.api}，当前 v${PluginManifest.CURRENT_API}")
                continue
            }
            plugins.add(manifest)
            loadedIds.add(manifest.id)
            if (manifest.events.isNotEmpty()) {
                val hookHost = CommandHost(manifest.id, manifest.dir, manifest.runtime, manifest)
                for (e in manifest.events) {
                    hookIndex.getOrPut(e.event) { mutableListOf() }.add(HookEntry(hookHost, e))
                }
            }
            for (c in manifest.commands) {
                if (commandIndex.containsKey(c.command)) {
                    Logger.w("Plugin", "指令冲突 /${c.command}：${manifest.id} 被忽略")
                    continue
                }
                commandIndex[c.command] = c
                cmdOwner[c.command] = CommandHost(manifest.id, manifest.dir, manifest.runtime, manifest)
            }
        }
    }

    private fun scanV2Dir(d: File) {
        val read = PackageManifestReader.read(d)
        if (read !is ReadResult.Success) {
            Logger.w("Plugin", "跳过 ${d.name}：${(read as? ReadResult.Failure)?.reason ?: "清单解析失败"}")
            return
        }
        val spec = read.spec
        if (spec.commands.isEmpty() && spec.uiActions.isEmpty()) return

        if (loadedIds.contains(spec.id)) {
            Logger.w("Plugin", "跳过 ${d.name}：插件 ${spec.id} 已加载")
            return
        }

        val host = PackageCommandBridge.hostFor(spec)
        val indexed = ArrayList<PluginCommand>(spec.commands.size)
        for (c in spec.commands) {
            val cmd = PackageCommandBridge.toPluginCommand(c)
            if (commandIndex.containsKey(cmd.command)) {
                Logger.w("Plugin", "指令冲突 /${cmd.command}：${spec.id} 被忽略")
                continue
            }
            commandIndex[cmd.command] = cmd
            cmdOwner[cmd.command] = host
            indexed.add(cmd)
        }
        if (indexed.isEmpty() && spec.uiActions.isEmpty()) return

        loadedIds.add(spec.id)
        v2Specs[spec.id] = spec
        if (indexed.isEmpty()) return
        v2Groups.add(
            CommandGroup(
                id = spec.id,
                name = spec.name.ifBlank { spec.id },
                version = spec.version,
                commands = indexed,
                description = spec.description
            )
        )
    }

    fun all(): List<PluginManifest> {
        if (!loaded) reload()
        return plugins.toList()
    }

    fun groups(): List<CommandGroup> {
        if (!loaded) reload()
        val out = ArrayList<CommandGroup>(plugins.size + v2Groups.size)
        for (p in plugins) {
            if (!enabled(p.id)) continue
            out.add(CommandGroup(p.id, p.name, p.version, p.commands, p.description))
        }
        for (g in v2Groups) {
            if (!enabled(g.id)) continue
            out.add(g)
        }
        return out
    }

    fun enabled(id: String): Boolean = PackagePrefs.pluginEnabled(id)

    fun setEnabled(id: String, on: Boolean) {
        PackagePrefs.setPluginEnabled(id, on)
    }

    fun hooks(event: String): List<HookEntry> {
        if (!loaded) reload()
        val list = hookIndex[event.lowercase()] ?: return emptyList()
        return list.filter { enabled(it.host.id) }
    }

    fun find(command: String): PluginCommand? {
        if (!loaded) reload()
        val key = command.lowercase().removePrefix("/")
        val cmd = commandIndex[key] ?: return null
        val owner = cmdOwner[key]?.id
        if (owner != null && !enabled(owner)) return null
        return cmd
    }

    fun hostOf(cmd: PluginCommand): CommandHost? = cmdOwner[cmd.command]

    fun findHostOf(command: String): String {
        if (!loaded) reload()
        return cmdOwner[command.lowercase().removePrefix("/")]?.id.orEmpty()
    }

    fun commandNames(): List<String> = groups().flatMap { g -> g.commands.map { it.command } }

    fun specOf(id: String): PackageSpec? {
        if (!loaded) reload()
        return v2Specs[id]
    }

    fun v2Packages(): List<PackageSpec> {
        if (!loaded) reload()
        return v2Specs.values.sortedBy { it.id }
    }

    private fun migrateLegacyLayout(root: File?) {
        if (root == null || !root.isDirectory) return
        val dest = File(root, "packages")
        val items = root.listFiles() ?: return
        var moved = 0
        var skipped = 0
        for (f in items) {
            if (!f.isDirectory) continue
            if (f.name.startsWith(".")) continue
            if (f.name == "packages") continue
            if (!File(f, "plugin.json").isFile) continue
            val target = File(dest, f.name)
            if (target.exists()) {
                skipped++
                Logger.w("Plugin", "迁移跳过 ${f.name}：目标已存在，请手动确认保留哪一份")
                continue
            }
            if (!dest.exists() && !dest.mkdirs()) {
                Logger.w("Plugin", "迁移中止：无法创建 ${dest.absolutePath}")
                return
            }
            if (!copyTree(f, target)) {
                Logger.w("Plugin", "迁移失败 ${f.name}：复制未完成，原目录保留")
                runCatching { target.deleteRecursively() }
                continue
            }
            if (f.deleteRecursively()) {
                moved++
            } else {
                Logger.w("Plugin", "迁移已复制 ${f.name}，但旧目录删除失败，请手动清理")
            }
        }
        if (moved > 0 || skipped > 0) {
            Logger.i("Plugin", "目录迁移完成：搬移 $moved 个，跳过 $skipped 个")
        }
    }

    private fun copyTree(src: File, dst: File): Boolean {
        if (!dst.exists() && !dst.mkdirs()) return false
        val kids = src.listFiles() ?: return true
        for (k in kids) {
            val to = File(dst, k.name)
            if (k.isDirectory) {
                if (!copyTree(k, to)) return false
            } else {
                val ok = runCatching {
                    k.inputStream().use { i -> to.outputStream().use { o -> i.copyTo(o) } }
                    true
                }.getOrDefault(false)
                if (!ok) return false
            }
        }
        return true
    }

    private fun ensureExamples() {
        val root = pluginDir ?: return
        val flag = File(root, ".examples_released_v1")
        if (flag.exists()) return
        try {
            writeExampleSysinfo(root)
            writeExampleHello(root)
            flag.writeText("ok")
            Logger.i("Plugin", "示例插件已释放到 ${root.absolutePath}")
        } catch (e: Exception) {
            Logger.w("Plugin", "释放示例插件失败：${e.message}")
        }
    }

    private fun writeExampleHello(root: File) {
        val dir = File(root, "hello")
        dir.mkdirs()
        File(dir, "plugin.json").writeText(
            """
            {
              "id": "com.ajx.botforge.hello",
              "name": "打招呼",
              "version": "1.0.0",
              "api": 1,
              "author": "BotForge",
              "description": "示例插件：演示如何接收参数并回复",
              "commands": [
                {
                  "command": "hello",
                  "description": "回一句问候",
                  "usage": "/hello [名字]",
                  "entry": "main.sh",
                  "timeout": 10,
                  "scope": ["c2c"]
                }
              ]
            }
            """.trimIndent()
        )
        File(dir, "main.sh").writeText(
            """
            #!/system/bin/sh
            # 参数通过 $1 $2 ... 传入
            NAME="${'$'}{1:-世界}"
            echo "你好，${'$'}NAME！"
            echo "这条消息由插件 $(basename ${'$'}BF_PLUGIN_DIR) 在你手机上跑出来的。"
            """.trimIndent()
        )
    }

    private fun writeExampleSysinfo(root: File) {
        val dir = File(root, "sysinfo")
        dir.mkdirs()
        File(dir, "plugin.json").writeText(
            """
            {
              "id": "com.ajx.botforge.sysinfo",
              "name": "设备信息",
              "version": "1.0.0",
              "api": 1,
              "author": "BotForge",
              "description": "示例插件：读取手机电量、内存、存储信息",
              "commands": [
                {
                  "command": "sysinfo",
                  "description": "查看手机状态",
                  "usage": "/sysinfo",
                  "entry": "main.sh",
                  "timeout": 15,
                  "scope": ["c2c"]
                }
              ]
            }
            """.trimIndent()
        )
        File(dir, "main.sh").writeText(
            """
            #!/system/bin/sh
            echo "=== 电量 ==="
            LV=$(dumpsys battery 2>/dev/null | grep -m1 '^  level: ' | grep -oE '[0-9]+')
            ST=$(dumpsys battery 2>/dev/null | grep -m1 '^  status: ' | grep -oE '[0-9]+')
            case "${'$'}ST" in
              2) STDESC="充电中" ;;
              3) STDESC="放电中" ;;
              5) STDESC="已充满" ;;
              *) STDESC="状态 ${'$'}ST" ;;
            esac
            echo "电量 ${'$'}{LV:--}%  (${'$'}STDESC)"

            echo
            echo "=== 内存 ==="
            free -h 2>/dev/null | head -2

            echo
            echo "=== 存储 ==="
            df -h /data 2>/dev/null | tail -1 | awk '{print "已用 " $3 " / 共 " $2 "  (剩余 " $4 ")"}'
            """.trimIndent()
        )
    }
}
