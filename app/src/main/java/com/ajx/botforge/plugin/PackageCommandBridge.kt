package com.ajx.botforge.plugin

import com.ajx.botforge.pkg.PackageCommand
import com.ajx.botforge.pkg.PackageSpec
import com.ajx.botforge.pkg.Runtime
import java.io.File

/**
 * 一条指令的执行归属。
 *
 * 执行一条指令只需要四样东西：脚本在哪个目录、属于哪个包（决定注入的
 * `BF_PLUGIN_ID` 与读哪一套 `BF_CFG_*`）、按哪种运行环境跑，以及（只有 v1 才有）
 * 产出它的清单。
 *
 * ## 为什么不给 v2 包合成一份 PluginManifest
 *
 * [PluginManifest] 里带着 `api: Int`，那是 v1 的协议版本号，而 v2 包的协议版本是 2、
 * [PluginManifest.CURRENT_API] 是 1。合成时必须二选一：填 2 会让插件列表页把它标成
 * 「协议不兼容」，填 1 会让详情页对一个 v2 包显示「协议 v1」。两个都是在界面上写一句
 * 假话，而界面上的假话比字段缺失更难查——用户会照着那句假话去改清单。
 *
 * 所以这里只抽出执行真正需要的字段。v1 那条路径继续拿得到自己的清单（[manifest]），
 * 两边共用同一个 [PluginRunner] 与同一张指令索引，分流分支只有一处。
 */
class CommandHost(
    val id: String,
    val dir: File,
    val runtime: Runtime,
    /** v1 插件清单；v2 包为 null——它的完整声明留在 PackageSpec 里，不在这里复制 */
    val manifest: PluginManifest? = null
)

/**
 * v2 `manifest.json` 的 `commands` → 指令索引（[PluginRegistry]）的桥。
 *
 * ## 为什么需要这一层
 *
 * 读取层（[com.ajx.botforge.pkg.PackageManifestReader]）早就把 `commands` 读成了
 * [PackageCommand]，但索引里存的是 [PluginCommand]，执行器也只认后者。两者字段一一
 * 对应、类型不同，转换必须落在某一层。放在 plugin 而不是 pkg，是因为 pkg 刻意不依赖
 * 平台与框架类型（PackageSpec.kt 要能在 JVM 单测里跑），反向依赖会把那条线弄脏。
 *
 * ## 只做转换
 *
 * 不改清单、不改索引、不碰执行。冲突判定留在 [PluginRegistry]——只有那里知道谁先到。
 * 这样「一条 v2 指令以什么身份进索引」可以在这里被单测直接断言，不需要 Android 运行时。
 */
object PackageCommandBridge {

    /**
     * 把一条 v2 指令转成索引里的指令。
     *
     * 三处没有照抄字段，理由分别是：
     *
     *  - **指令名再归一一次**：索引键必须与 `PluginRegistry.find` 的解析
     *    （`lowercase().removePrefix("/")`）逐字一致，否则会出现「索引里有、却查不到」
     *    这种只在某个包上复现的怪事。读取层已经归一过一遍，但本函数也接受手写的
     *    [PackageCommand]（测试与将来的导入路径），两处规则不同就会慢慢漂移。
     *  - **超时用 [PackageCommand.timeoutSec]**：`timeout` 是清单原值（可能是 0 或 9999），
     *    而 [PluginRunner] 直接拿 `PluginCommand.timeout` 当进程超时。存原值意味着
     *    一个笔误能让一条 QQ 指令把机器人卡住近三个小时。v1 解析时也是这么钳的
     *    （`PluginManifest.parse` 里 `coerceIn(1, 120)`）。
     *  - **scope 原样带过**：不在这里补默认。默认值（只私聊）已经在读取层决定，
     *    再补一次就等于有两个默认值，改一处漏一处的时候没人能说清哪个生效。
     */
    fun toPluginCommand(cmd: PackageCommand): PluginCommand {
        val name = cmd.command.trim().removePrefix("/").trim().lowercase()
        return PluginCommand(
            command = name,
            description = cmd.description,
            usage = cmd.usage.ifBlank { "/$name" },
            entry = cmd.entry,
            timeout = cmd.timeoutSec,
            scope = cmd.scope,
            confirm = cmd.confirm
        )
    }

    /**
     * 包 → 执行归属。
     *
     * runtime 必须整包带过来：漏掉它（例如在调用点临时写死 [Runtime.ANDROID_SH]），
     * 声明了 proot 的包会静默地在系统 sh 里跑，表现是脚本里所有 pkg/apt 装出来的
     * 命令都 command not found。作者会去翻自己的脚本，而不是先怀疑分流没生效。
     */
    fun hostFor(spec: PackageSpec): CommandHost =
        CommandHost(id = spec.id, dir = spec.dir, runtime = spec.runtime)
}
