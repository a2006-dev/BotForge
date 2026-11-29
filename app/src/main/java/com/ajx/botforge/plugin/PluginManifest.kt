package com.ajx.botforge.plugin

import com.ajx.botforge.pkg.Runtime
import com.ajx.botforge.pkg.isValidConfigKey
import org.json.JSONObject
import java.io.File

/**
 * 插件清单（plugin.json）
 *
 * 设计原则：插件与主程序只通过这份 JSON + 目录结构交互，绝不暴露 Kotlin 内部对象。
 * 这样主程序可以随意重构，插件不受影响。
 *
 * ## v1 的可选字段
 *
 * [license]、[homepage]、[permissions] 三个字段在协议 v1 里都是可选的：
 * 早期包根本没有这三项，读出来就是空串 / 空列表。缺字段不等于包坏了，
 * 详情页按「作者未声明」展示即可，不能因此拒包（parse 只对 id / commands
 * 这类必需项做硬性校验）。
 */
data class PluginManifest(
    /** 反向域名风格唯一标识，如 com.example.hello */
    val id: String,
    val name: String,
    val version: String,
    /** 协议版本。主程序据此决定是否兼容，不兼容的插件直接跳过而不是崩溃 */
    val api: Int,
    val author: String,
    val description: String,
    val commands: List<PluginCommand>,
    /**
     * 作者声明的配置字段，供设置页自动生成表单。
     *
     * 空列表 = 这个包没有可配置项（设置页整段不渲染）。给默认值是为了让
     * 「只关心指令」的构造点（目前只有 parse，以及将来可能的测试）不必写
     * 一个 config = emptyList() 的噪音参数。
     */
    val config: List<PluginConfigField> = emptyList(),
    /**
     * 许可证标识（如 MIT / Apache-2.0），v1 可选。
     *
     * 空串表示作者没写。详情页显示「未声明」而不是猜一个默认许可证——
     * 猜错等于给出错误的法律信息。
     */
    val license: String = "",
    /** 主页 / 仓库地址，v1 可选。空串表示作者没写 */
    val homepage: String = "",
    /**
     * 作者声明的权限标签，v1 可选。
     *
     * 只存原始字符串，不在这里解析成枚举：清单是外部数据，解析与着色属于
     * 展示层（详情页用 pkg/PackageSpec.kt 的 PermissionTag 解释它）。
     * 认不出的标签也原样留着，让用户看到「这个包声明了某个我们不认识的东西」。
     */
    val permissions: List<String> = emptyList(),
    /**
     * 这个包要在哪种环境里跑，执行器按它分流（见 [PluginRunner.run]）。
     *
     * 给默认值 [Runtime.ANDROID_SH] 有两个原因：一是 v1 清单里本来没有这一栏，
     * 不写就得按老行为跑；二是让只关心指令的构造点不必多写一个参数。
     * JSON 里的写法则宽容解析（[Runtime.parse]），拼错回落默认而不是拒包。
     */
    val runtime: Runtime = Runtime.ANDROID_SH,
    /** 插件所在目录，运行时填充，不来自 JSON */
    val dir: File
) {
    companion object {
        /** 主程序当前支持的协议版本 */
        const val CURRENT_API = 1

        /**
         * 从 plugin.json 解析。
         * 任何字段缺失或格式错误都返回 null——坏插件不能影响主程序。
         */
        fun parse(json: JSONObject, dir: File): PluginManifest? {
            return try {
                val id = json.optString("id").trim()
                val api = json.optInt("api", 0)
                if (id.isEmpty()) return null
                val cmdsArr = json.optJSONArray("commands") ?: return null
                val cmds = mutableListOf<PluginCommand>()
                for (i in 0 until cmdsArr.length()) {
                    val c = cmdsArr.getJSONObject(i)
                    val cmd = c.optString("command").trim().removePrefix("/")
                    if (cmd.isEmpty()) continue
                    cmds.add(
                        PluginCommand(
                            command = cmd.lowercase(),
                            description = c.optString("description", ""),
                            usage = c.optString("usage", "/$cmd"),
                            entry = c.optString("entry", "main.sh"),
                            timeout = c.optInt("timeout", 15).coerceIn(1, 120),
                            scope = parseScope(c),
                            confirm = c.optBoolean("confirm", false)
                        )
                    )
                }
                val cfgArr = json.optJSONArray("config")
                val cfg = mutableListOf<PluginConfigField>()
                if (cfgArr != null) {
                    for (i in 0 until cfgArr.length()) {
                        val o = cfgArr.optJSONObject(i) ?: continue
                        val key = o.optString("name").trim()
                        // name 会变成环境变量名的一部分，只允许字母数字下划线，
                        // 否则 BF_CFG_ 后面接一个空格或等号，脚本根本读不到。
                        //
                        // 判据与 v2 读取层共用 pkg.isValidConfigKey，不在这里另写一份。
                        // 原来这里用 `it.isLetterOrDigit()`，它对中文和全角字符返回 true：
                        // 「密钥」这种 name 能过解析、存进表单，然后在 PluginRunner
                        // 注入时被 isEnvKey 按 ASCII 挡掉——用户填了值、脚本读不到，
                        // 界面上却一切正常。两个清单用同一个函数，才不会一边收一边丢。
                        if (!isValidConfigKey(key)) continue
                        val opts = mutableListOf<String>()
                        val optArr = o.optJSONArray("options")
                        if (optArr != null) {
                            for (j in 0 until optArr.length()) {
                                val s = optArr.optString(j)
                                if (s.isNotEmpty()) opts.add(s)
                            }
                        }
                        cfg.add(
                            PluginConfigField(
                                name = key,
                                label = o.optString("label", key),
                                type = o.optString("type", PluginConfigField.TYPE_TEXT),
                                default = o.optString("default", ""),
                                required = o.optBoolean("required", false),
                                hint = o.optString("hint", ""),
                                options = opts
                            )
                        )
                    }
                }
                if (cmds.isEmpty()) return null
                PluginManifest(
                    id = id,
                    name = json.optString("name", id),
                    version = json.optString("version", "0.0.0"),
                    api = api,
                    author = json.optString("author", ""),
                    description = json.optString("description", ""),
                    commands = cmds,
                    config = cfg,
                    license = json.optString("license", "").trim(),
                    homepage = json.optString("homepage", "").trim(),
                    permissions = parsePermissions(json),
                    // 声明 runtime 才有意义：执行器按这个字段分流（见 PluginRunner）。
                    // 缺省即 android_sh，与加这个字段之前的行为一致。
                    runtime = Runtime.parse(json.optString("runtime", "")),
                    dir = dir
                )
            } catch (e: Exception) {
                null
            }
        }

        /**
         * 读 permissions 数组。
         *
         * 两种写法都要吃：早期包直接写字符串 `["network"]`，
         * 后来的包写成对象 `[{"tag":"network","reason":"…"}]`（v2 的
         * PackagePermission 形态）。这里只取标签本身，reason 不进 v1 清单——
         * v1 的详情页没有地方放它，留着只会是个永远为空的字段。
         *
         * 认不出的元素直接跳过，不报错、不整包拒绝：权限是加法，
         * 少一条最多是少显示一行，而整包拒收会让用户连包都装不上。
         */
        private fun parsePermissions(json: JSONObject): List<String> {
            val arr = json.optJSONArray("permissions") ?: return emptyList()
            val out = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.opt(i)
                val raw = when (item) {
                    is String -> item
                    is JSONObject -> item.optString("tag", "")
                    else -> ""
                }
                val tag = raw.trim()
                if (tag.isNotEmpty()) out.add(tag)
            }
            return out
        }

        /** scope 支持数组或字符串；默认只允许私聊 */
        private fun parseScope(c: JSONObject): List<String> {
            val arr = c.optJSONArray("scope")
            if (arr != null) {
                val out = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i).lowercase()
                    if (s.isNotEmpty()) out.add(s)
                }
                if (out.isNotEmpty()) return out
            }
            val single = c.optString("scope", "").lowercase()
            if (single == "both") return listOf("c2c", "group")
            if (single == "group") return listOf("group")
            if (single == "c2c") return listOf("c2c")
            return listOf("c2c")   // 默认只私聊，安全优先
        }
    }
}

/** 单条指令定义 */
data class PluginCommand(
    /** 不带斜杠的指令名，小写 */
    val command: String,
    val description: String,
    val usage: String,
    /** 入口脚本，相对插件目录 */
    val entry: String,
    /** 超时秒数 */
    val timeout: Int,
    /** 允许触发的场景：c2c / group */
    val scope: List<String>,
    /** 是否需要在 QQ 里二次确认 */
    val confirm: Boolean
) {
    fun allows(scene: String): Boolean = scope.contains(scene)
}

/**
 * 一组可执行指令及其来源包，只用于展示（/help、/plugins）。
 *
 * 为什么要单独一个类型：/help 要列「有哪些指令能用」，来源既可能是 v1 插件
 * （有 [PluginManifest]）也可能是 v2 包（只有 `manifest.json`，没有那份清单对象）。
 * 让展示层认一个统一的分组，才不会出现「v2 指令能触发、/help 里却看不到」——
 * 那种状态下用户没有任何办法自己确认指令是不是装上了。
 */
data class CommandGroup(
    val id: String,
    val name: String,
    val version: String,
    val commands: List<PluginCommand>,
    /** 包自述，/help 不显示，只给 list_plugins 这类模型工具用 */
    val description: String = ""
)

/**
 * 插件声明的一项配置字段。
 *
 * 字段与 pkg/PackageSpec.kt 的 PackageParam 一一对齐（name/label/type/
 * default/required/hint/options），两套清单用同一套表单渲染逻辑，
 * 迁移到 v2 时不缺字段。
 *
 * 这里只做**声明**：具体值存在 PackagePrefs 的 KV 里，运行时以
 * BF_CFG_<name> 环境变量注入（见 PluginRunner）。值不进 plugin.json，
 * 因为 plugin.json 是公开分发的，Token 写进去就等于发到群里。
 */
data class PluginConfigField(
    /** 环境变量名后缀，会被注入成 BF_CFG_<name>。大小写原样保留 */
    val name: String,
    /** 表单标签 */
    val label: String = "",
    /** text / number / boolean / select */
    val type: String = TYPE_TEXT,
    /** 默认值。空串表示无默认 */
    val default: String = "",
    val required: Boolean = false,
    /** 输入框下方的说明 */
    val hint: String = "",
    /** type=select 时的候选值 */
    val options: List<String> = emptyList()
) {
    companion object {
        const val TYPE_TEXT = "text"
        const val TYPE_NUMBER = "number"
        const val TYPE_BOOLEAN = "boolean"
        const val TYPE_SELECT = "select"
    }
}