package com.ajx.botforge.plugin

import android.content.Context
import com.ajx.botforge.data.Logger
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
 * PluginManifest），因此这里不引入 PackageSpec 那套类型。唯一的例外是
 * pkg.Runtime ——清单里的 runtime 字段与 v2 共用同一个解析枚举，
 * 执行层按它决定走 sh 还是容器。
 *
 * 扫描范围：
 *  - plugins/<插件目录>/
 *  - plugins/packages/<插件目录>/（不存在时静默跳过）
 * 点目录（如 .backup_xxx / .staging_xxx）一律不当作插件加载。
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
    /** 指令 → 所属插件，供执行器反查目录 */
    private val cmdOwner = mutableMapOf<String, PluginManifest>()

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
        Logger.i("Plugin", "已加载 ${plugins.size} 个插件，${commandIndex.size} 条指令")
    }

    /**
     * 扫描 parent 下的插件子目录并注册。
     * 跳过点目录（.backup_xxx / .staging_xxx 之类不能当插件加载），
     * 同一个 id 只加载一次（先到先得）。
     */
    private fun scanDir(parent: File) {
        val dirs = parent.listFiles { f -> f.isDirectory && !f.name.startsWith(".") } ?: return
        for (d in dirs.sortedBy { it.name }) {
            val mf = File(d, "plugin.json")
            if (!mf.isFile) {
                Logger.w("Plugin", "跳过 ${d.name}：缺少 plugin.json")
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
            if (plugins.any { it.id == manifest.id }) {
                Logger.w("Plugin", "跳过 ${d.name}：插件 ${manifest.id} 已加载")
                continue
            }
            if (manifest.api > PluginManifest.CURRENT_API) {
                Logger.w("Plugin", "跳过 ${manifest.id}：要求协议 v${manifest.api}，当前 v${PluginManifest.CURRENT_API}")
                continue
            }
            plugins.add(manifest)
            for (c in manifest.commands) {
                if (commandIndex.containsKey(c.command)) {
                    // 先到先得，冲突的后来者被忽略
                    Logger.w("Plugin", "指令冲突 /${c.command}：${manifest.id} 被忽略")
                    continue
                }
                commandIndex[c.command] = c
                cmdOwner[c.command] = manifest
            }
        }
    }

    /** 所有已加载插件 */
    fun all(): List<PluginManifest> {
        if (!loaded) reload()
        return plugins.toList()
    }

    /** 按指令名查 */
    fun find(command: String): PluginCommand? {
        if (!loaded) reload()
        return commandIndex[command.lowercase().removePrefix("/")]
    }

    /** 执行器反查插件目录 */
    fun manifestOf(cmd: PluginCommand): PluginManifest? = cmdOwner[cmd.command]

    /** 当前可用指令名列表，用于 /help */
    fun commandNames(): List<String> = commandIndex.keys.toList()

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