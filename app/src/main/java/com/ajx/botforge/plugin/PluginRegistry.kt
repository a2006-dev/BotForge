package com.ajx.botforge.plugin

import android.content.Context
import com.ajx.botforge.data.Logger
import com.ajx.botforge.pkg.PackageManifestReader
import com.ajx.botforge.pkg.PackageSpec
import com.ajx.botforge.pkg.ReadResult
import java.io.File
import org.json.JSONObject

/**
 * 插件注册中心
 *
 * 职责：
 *  - 扫描插件目录，加载所有合法包清单（plugin.json）
 *  - 维护 指令名 → 插件 的映射，处理冲突
 *  - 首次启动释放内置示例插件
 *
 * 说明：这里解析并持有的是运行时使用的 [PluginManifest]，它与 pkg 包里的
 * PackageSpec 是两套独立的数据结构（PluginRunner / PluginGuard / UI 都依赖
 * PluginManifest）。二者的指令共用下面同一张索引：v2 `manifest.json` 声明的
 * commands 经 [PackageCommandBridge] 转成 [PluginCommand] 后进来，与 v1 指令
 * 处在同一个命名空间，冲突规则共用一套（先到先得）。执行归属不塞进
 * [PluginManifest]——v2 包没有那份清单，硬凑一份会在协议版本号上写假话，
 * 见 [CommandHost] 的说明。
 *
 * 扫描范围：
 *  - plugins/<插件目录>/
 *  - plugins/packages/<插件目录>/（不存在时静默跳过）
 * 点目录（如 .backup_xxx / .staging_xxx）一律不当作插件加载。
 * 一个目录里 plugin.json 与 manifest.json 都在时按 plugin.json 读——这与读取层
 * 「manifest.json 优先」不同，是刻意保留的：v1 的加载结果不能因为多了一个文件
 * 而变化，否则同一个包在升级 App 后会换一套入口。
 *
 * 插件目录：/sdcard/Android/data/com.ajx.botforge/files/plugins/<插件目录>/
 * 用外部私有目录，用户可以用任意文件管理器直接丢插件进去。
 */
object PluginRegistry {

    private var ctxRef: Context? = null
    private var pluginDir: File? = null

    private val plugins = mutableListOf<PluginManifest>()
    /** 指令名(小写) → 指令定义 */
    private val commandIndex = mutableMapOf<String, PluginCommand>()
    /**
     * 指令 → 执行归属，供执行器反查目录与运行环境。
     *
     * 存 [CommandHost] 而不是 [PluginManifest]：v2 包没有这份清单，硬造一份会在
     * 协议版本号上写假话（见 [CommandHost] 的说明）。
     */
    private val cmdOwner = mutableMapOf<String, CommandHost>()
    /**
     * v2 包及其已入索引的指令，只用于 /help 与 /plugins 的展示。
     *
     * 单独放一份是因为 [plugins] 的类型是 [PluginManifest]，而 v2 包没有、也不该有
     * 这份对象。展示需要包名与版本号，索引里只有指令本身，所以这里存组合。
     */
    private val v2Groups = mutableListOf<CommandGroup>()
    /**
     * v2 包清单，按 id 索引。
     *
     * `commands` 已经在 [commandIndex] 里，但执行一条**面板动作**需要的是
     * runtime、entry、params 与超时，这些只存在 [PackageSpec] 里；而且纯
     * `ui_actions` 包（没有 commands）根本不会进 [v2Groups]。所以这里单独存一份，
     * 供详情页取动作清单与执行归属。
     *
     * 存 spec 而不是 [CommandHost]：host 只够跑脚本，详情页还要 label、params
     * 与 permissions 才能把动作表单画出来。
     */
    private val v2Specs = mutableMapOf<String, PackageSpec>()
    /**
     * 已加载的包 id（v1 与 v2 共用）。
     *
     * 原来靠 `plugins.any { it.id == ... }` 判重，只覆盖 v1。现在 v2 包不进
     * [plugins]，那个判据就漏了它们：根目录与 packages/ 各放一份同名 v2 包会
     * 两个都被注册，指令先到先得看不出来，但 `reload` 之后哪一份生效取决于目录名排序。
     */
    private val loadedIds = mutableSetOf<String>()

    @Volatile
    private var loaded = false

    fun init(ctx: Context) {
        ctxRef = ctx.applicationContext
        // 优先外部私有目录（用户好操作），不可用时退回内部目录
        val ext = ctx.getExternalFilesDir("plugins")
        pluginDir = if (ext != null) ext else File(ctx.filesDir, "plugins")
        pluginDir?.mkdirs()
        ensureExamples()
        // M2：老目录 plugins/<id>/ 自动迁到 plugins/packages/<id>/。
        // 放在 ensureExamples 之后，因为示例插件也是写进根目录的，
        // 迁移要连它们一起搬；放在 reload 之前，因为 reload 扫两处，
        // 但搬完之后日志里就只剩一处来源，排障时不会看到同名插件出现两次。
        runCatching { migrateLegacyLayout(pluginDir) }
            .onFailure { Logger.w("Plugin", "目录迁移失败（不影响加载）: ${it.message}") }
    }

    /** 插件根目录 */
    fun rootDir(): File? = pluginDir

    /** 重新扫描（用户丢新插件后可调用） */
    @Synchronized
    fun reload() {
        plugins.clear()
        commandIndex.clear()
        cmdOwner.clear()
        v2Groups.clear()
        v2Specs.clear()
        loadedIds.clear()
        loaded = false

        val root = pluginDir ?: return
        // 根目录下的插件（迁移后只应有残留，如删源失败或用户手动丢进来的）
        scanDir(root)
        // M2：packages/ 是迁移后的主目录；根目录仅作兼容残留继续扫描，
        // 同名 id 先到先得（根目录在前，因此残留副本优先，便于用户自行清理）
        val packages = File(root, "packages")
        if (packages.isDirectory) {
            scanDir(packages)
        }
        loaded = true
        Logger.i(
            "Plugin",
            "已加载 ${plugins.size} 个插件、${v2Specs.size} 个 v2 包，${commandIndex.size} 条指令"
        )
    }

    /**
     * 扫描 parent 下的插件子目录并注册。
     * 跳过点目录（.backup_xxx / .staging_xxx 之类不能当插件加载），
     * 同一个 id 只加载一次（先到先得）。
     *
     * 两种清单的分派：有 plugin.json 就走 v1 路径（一字不改）；没有的话再看
     * manifest.json，有才走 v2。两份都没有时仍旧打原来那句日志——垃圾目录的
     * 提示不该因为这次改动换一种说法，否则老用户按旧日志搜不到自己的问题。
     */
    private fun scanDir(parent: File) {
        val dirs = parent.listFiles { f -> f.isDirectory && !f.name.startsWith(".") } ?: return
        for (d in dirs.sortedBy { it.name }) {
            val mf = File(d, "plugin.json")
            if (!mf.isFile) {
                if (File(d, PackageManifestReader.MANIFEST_JSON).isFile) {
                    scanV2Dir(d)
                } else {
                    Logger.w("Plugin", "跳过 ${d.name}：缺少 plugin.json")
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
            for (c in manifest.commands) {
                if (commandIndex.containsKey(c.command)) {
                    // 先到先得，冲突的后来者被忽略
                    Logger.w("Plugin", "指令冲突 /${c.command}：${manifest.id} 被忽略")
                    continue
                }
                commandIndex[c.command] = c
                cmdOwner[c.command] = CommandHost(manifest.id, manifest.dir, manifest.runtime, manifest)
            }
        }
    }

    /**
     * 扫描一个 v2 包目录（只有 `manifest.json` 的目录）。
     *
     * `commands` 进指令索引；`ui_actions` 不建索引（它没有指令名、没有 QQ 触发
     * 场景），但包本身要记进 [v2Specs]，否则详情页无从知道这个包有哪几条面板动作。
     * `ai_tools` 由 [com.ajx.botforge.ai.tool.PackageToolBridge] 注册进另一张表，
     * 这里不管。
     *
     * 只有 `ai_tools` 的包仍然直接返回：它没有可执行的包级入口，日志里留一句
     * 毫无意义的「跳过」不如安静。但带 `ui_actions` 的包必须留下。
     *
     * 读取失败不抛出：坏包只影响它自己。失败原因照读取层给的中文原因记一条，
     * 这是用户唯一能看到「为什么我的 v2 包没反应」的地方。
     */
    private fun scanV2Dir(d: File) {
        val read = PackageManifestReader.read(d)
        if (read !is ReadResult.Success) {
            Logger.w("Plugin", "跳过 ${d.name}：${(read as? ReadResult.Failure)?.reason ?: "清单解析失败"}")
            return
        }
        val spec = read.spec
        if (spec.commands.isEmpty() && spec.uiActions.isEmpty()) return

        // 与 v1 共用 loadedIds：同一个 id 只能有一份在跑，否则两条路径会各执行一次。
        if (loadedIds.contains(spec.id)) {
            Logger.w("Plugin", "跳过 ${d.name}：插件 ${spec.id} 已加载")
            return
        }

        val host = PackageCommandBridge.hostFor(spec)
        val indexed = ArrayList<PluginCommand>(spec.commands.size)
        for (c in spec.commands) {
            val cmd = PackageCommandBridge.toPluginCommand(c)
            if (commandIndex.containsKey(cmd.command)) {
                // 与 v1 同一套规则、同一套日志措辞：冲突不分来源，先到先得
                Logger.w("Plugin", "指令冲突 /${cmd.command}：${spec.id} 被忽略")
                continue
            }
            commandIndex[cmd.command] = cmd
            cmdOwner[cmd.command] = host
            indexed.add(cmd)
        }
        // 一条指令都没进来（全被占了）、而且没有面板动作时，仍然保持旧行为：
        // 不记这个包。此时它对任何入口都不可执行，留在 loadedIds 里还会挡住
        // 后面同 id 的另一份副本——那是「指令能不能触发」的行为变化，不在本次范围。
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

    /** 所有已加载插件（只有 v1 清单；v2 包见 [groups]） */
    fun all(): List<PluginManifest> {
        if (!loaded) reload()
        return plugins.toList()
    }

    /**
     * 所有可执行指令的分组，v1 插件在前、v2 包在后。
     *
     * `/help` 与 `/plugins` 要列的是「有哪些指令能用」，而 v2 包没有
     * [PluginManifest] 可列。让展示也走一张统一的表，才不会出现
     * 「v2 指令能触发但 /help 里没有」这种用户没法自查的状态。
     */
    fun groups(): List<CommandGroup> {
        if (!loaded) reload()
        val out = ArrayList<CommandGroup>(plugins.size + v2Groups.size)
        for (p in plugins) {
            out.add(CommandGroup(p.id, p.name, p.version, p.commands, p.description))
        }
        out.addAll(v2Groups)
        return out
    }

    /** 按指令名查 */
    fun find(command: String): PluginCommand? {
        if (!loaded) reload()
        return commandIndex[command.lowercase().removePrefix("/")]
    }

    /**
     * 执行器反查指令的归属（目录、运行环境、v1 清单）。
     *
     * 不再叫 `manifestOf`：v2 指令没有 [PluginManifest]，叫这个名字会让调用方
     * 以为「查不到就是没加载」，而实际只是这份包没有 v1 清单。
     */
    fun hostOf(cmd: PluginCommand): CommandHost? = cmdOwner[cmd.command]

    /** 当前可用指令名列表，用于 /help */
    fun commandNames(): List<String> = commandIndex.keys.toList()

    /**
     * 一个 v2 包的完整声明；v1 插件或未加载的 id 返回 null。
     *
     * 面板动作的执行与展示都要它：runtime、entry、params、超时、权限全在
     * [PackageSpec] 里，而 [all] 只给 v1 清单、[groups] 只有指令，两者都答不了
     * 「这个包有哪几条面板动作」。
     */
    fun specOf(id: String): PackageSpec? {
        if (!loaded) reload()
        return v2Specs[id]
    }

    /**
     * 已加载的 v2 包声明，按 id 排序。
     *
     * 给扩展中心列包用：v2 包不进 [all]（那里是 [PluginManifest]），也不一定
     * 进 [groups]（纯面板动作包没有指令）。不为它们提供一条列举入口，用户装了
     * 纯 `ui_actions` 的包之后在界面上找不到它。
     */
    fun v2Packages(): List<PackageSpec> {
        if (!loaded) reload()
        return v2Specs.values.sortedBy { it.id }
    }

    // ------------------------------------------------------------ 目录迁移
    /**
     * 把老布局 plugins/<id>/ 迁到新布局 plugins/packages/<id>/。
     *
     * ## 为什么用「复制 + 删源」而不是 rename
     *
     * 老目录在外部私有存储（/storage/emulated/0/Android/data/.../files/plugins），
     * 那是 FUSE，跨目录 rename 在某些机型上会返回 false（EXDEV 或权限），
     * 而失败时源目录还在、目标只建了一半，比不迁更糟。
     * 复制成功之后再删源，任何一步失败都保留原样，最多是白搬一次。
     *
     * ## 幂等
     *
     * 迁移完成后 `plugins/packages/` 里已经有同名目录，下次启动时
     * 「目标已存在 → 跳过」分支直接生效，不会重复搬。
     * 根目录下如果还有残留（用户又手动丢进来的），下次启动会再搬一次，这是期望行为。
     *
     * ## 同名冲突
     *
     * 目标已存在时不覆盖、不合并，只记一条 warning。
     * 合并两份 plugin.json 是不可能做对的事（哪份的 entry 才对？），
     * 静默挑一份又会让用户以为搬成功了。留给用户自己删。
     *
     * @param root plugins 根目录
     */
    private fun migrateLegacyLayout(root: File?) {
        if (root == null || !root.isDirectory) return
        val dest = File(root, "packages")
        // 根目录下的每一项，跳过 packages 本身、点目录、非目录
        val items = root.listFiles() ?: return
        var moved = 0
        var skipped = 0
        for (f in items) {
            if (!f.isDirectory) continue
            if (f.name.startsWith(".")) continue
            if (f.name == "packages") continue
            // 只有带 plugin.json 的才算插件目录，别把用户随手放的目录搬走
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
                // 复制成功但删源失败：两份都在，reload 会因同 id 只加载一份（先到先得），
                // 不会崩，但用户会看到重复目录，所以必须留日志。
                Logger.w("Plugin", "迁移已复制 ${f.name}，但旧目录删除失败，请手动清理")
            }
        }
        if (moved > 0 || skipped > 0) {
            Logger.i("Plugin", "目录迁移完成：搬移 $moved 个，跳过 $skipped 个")
        }
    }

    /** 递归复制目录。任一文件失败即整体返回 false（调用方负责清理半成品）。 */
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

    // ------------------------------------------------------------ 示例插件
    /** 首次启动释放示例插件，已存在则不覆盖（用户可能改过） */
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
            Logger.w("Plugin", "释放示例插件失败: ${e.message}")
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