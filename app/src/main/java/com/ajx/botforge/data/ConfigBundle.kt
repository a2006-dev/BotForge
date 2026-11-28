package com.ajx.botforge.data

import com.ajx.botforge.ai.tool.PackagePrefs
import com.ajx.botforge.ai.tool.PackageRegistry
import com.ajx.botforge.ai.tool.ToolPermission
import org.json.JSONArray
import org.json.JSONObject

/**
 * 配置备份与分享包（§2.3.4 的数据层）。
 *
 * 只做两件事：把人设 / 模型 / 工具包偏好导出成一个 JSON 字符串，以及从
 * 这样的 JSON 字符串导入回来。文件选择器、分享 Intent、界面一律不在这里，
 * 免得数据层被 Context 绑死。
 *
 * ## 两条不能让步的规则
 *
 * 1. **导出必须脱敏。** 分享包会被发到群里、传到社区源，任何一次忘记擦 key
 *    都是真实事故。所以这里不是「默认明文、用户自己注意」，而是从结构上就不带：
 *    每个对象都用**白名单字段**逐个写出，而不是把内存里的 data class 序列化一遍。
 *    新增字段默认不进包，漏擦需要人主动加一行，而不是漏写一行就泄。
 *
 * 2. **导入只新增，不覆盖。** 目标里已有同 id 就跳过并记 warning。用户正在用的
 *    配置被别人的分享包悄悄换掉，比「导入失败」糟得多。
 *
 * ## 包里为什么没有 Bot
 *
 * [Config.Bot] 带 appId / appSecret，那是「这台机器上跑的那个机器人」的身份，
 * 换个人拿到也用不了，泄露了却是实打实的凭证外流。人设和工具组合才是可分享的
 * 东西，所以整类不导出，也就不存在「忘了擦 appSecret」这条路。
 *
 * ## 与 Context 的关系
 *
 * 本文件不出现 `android.content.Context`。它依赖的 [Config] / [PackagePrefs] /
 * [PackageRegistry] 都是 object，内部持有 `Config.init(ctx)` / `PackagePrefs.init(ctx)`
 * 时拿到的 SharedPreferences。也就是说：只要 App 进程起来过（`App.onCreate` 里
 * 已经 init 过），这里所有方法都能直接调用；JVM 单测里没 init 就会在访问 sp 时
 * 抛 UninitializedPropertyAccessException —— 这是 [Config] 既有的约束，不是本文件
 * 引入的，详见交付报告。
 */
object ConfigBundle {

    /** 包标识。导入时严格比对，防止把别的 App 的配置塞进来。 */
    const val FORMAT = "botforge.preset"

    /** 包版本。结构有不兼容变化时 +1，旧版本导入直接拒绝而不是猜。 */
    const val VERSION = 1

    /** 导出/导入的结果。失败时 [error] 有值，[json] 为空。 */
    data class Result(
        val ok: Boolean,
        val json: String = "",
        val error: String = "",
        val warnings: List<String> = emptyList(),
    )

    // ==================================================================== 导出

    /**
     * 导出脱敏后的配置模板。
     *
     * ## 为什么必须脱敏
     *
     * 分享包会被发到群里、传到社区源，任何一次忘记擦 key 都是真实事故。
     * 所以这里**不是**「默认导出明文、用户自己注意」，而是从结构上就不带：
     * apiKey / appSecret 一律替换成空串，baseUrl 保留（它是服务地址，不是凭证，
     * 而且换掉就没法复用）。
     *
     * 导入方拿到后自己填 key，这正是「模板」的意思。
     *
     * @param personaIds 为 null 导出全部人设；非 null 只导出这些 id（找不到的记 warning）
     */
    fun export(personaIds: List<String>? = null): Result {
        val warnings = mutableListOf<String>()
        return try {
            val personas = Config.loadPersonas()
            val models = Config.loadModels()

            val pArr = JSONArray()
            for (p in personas) {
                if (personaIds != null && !personaIds.contains(p.id)) continue
                pArr.put(personaJson(p))
            }
            if (personaIds != null) {
                // 先建 id 集合再比对：导出时点名要的 id 可能一个都不存在，
                // 这种「导出成功但内容为空」必须让调用方看见，不能静默返回空包。
                val existing = mutableSetOf<String>()
                for (p in personas) existing.add(p.id)
                for (id in personaIds) {
                    if (!existing.contains(id)) warnings.add("人设不存在，已跳过：$id")
                }
            }

            val mArr = JSONArray()
            for (m in models) {
                mArr.put(modelJson(m))
            }

            val root = JSONObject()
            root.put("format", FORMAT)
            root.put("version", VERSION)
            root.put("exportedAt", System.currentTimeMillis())
            root.put("personas", pArr)
            root.put("models", mArr)
            root.put("packages", packagesJson(warnings))

            if (pArr.length() == 0) warnings.add("没有可导出的人设")

            Result(true, root.toString(2), warnings = warnings)
        } catch (e: Exception) {
            // 序列化异常只可能来自数据本身（比如超出 JSON 精度的数值），
            // 这里如实回报，不吞成空包——空包被分享出去比报错更难查。
            Result(false, error = "导出失败：${e.javaClass.simpleName} ${e.message ?: ""}")
        }
    }

    /**
     * 人设 → JSON。
     *
     * 白名单逐个字段写。目前 [Config.Persona] 里没有任何凭证字段（逐字段核对过：
     * id / name / prompt / tone / address / memoryEnabled / memoryDepth /
     * temperature / maxTokens），所以没有要擦的；但这里仍然逐字段写而不是
     * `JSONObject(toString())`，是为了将来谁给人设加了 key 字段时，包结构
     * 不会自动跟着泄露。
     */
    private fun personaJson(p: Config.Persona): JSONObject = JSONObject()
        .put("id", p.id)
        .put("name", p.name)
        .put("prompt", p.prompt)
        .put("tone", p.tone)
        .put("address", p.address)
        .put("memoryEnabled", p.memoryEnabled)
        .put("memoryDepth", p.memoryDepth)
        .put("temperature", p.temperature.toDouble())
        .put("maxTokens", p.maxTokens)

    /**
     * 模型 → JSON。
     *
     * 保留：id / name / baseUrl / model / type / timeout / maxTokens，
     * 以及 pool 里每一条的 id / baseUrl / model / note —— 这些决定「能不能用、
     * 怎么用」，不是凭证，擦掉分享包就没意义了。
     *
     * 置空：apiKey（本体）、pool[].apiKey。池里的 key 和本体 key 在
     * [Config] 里分别存在 SecretStore 的不同槽位（`model_key_<id>` /
     * `pool_key_<id>_<entryId>`），所以两处都要擦，漏一处就等于全漏。
     */
    private fun modelJson(m: Config.Model): JSONObject {
        val pool = JSONArray()
        for (e in m.pool) {
            pool.put(
                JSONObject()
                    .put("id", e.id)
                    .put("baseUrl", e.baseUrl)
                    .put("apiKey", "")
                    .put("model", e.model)
                    .put("note", e.note)
            )
        }
        return JSONObject()
            .put("id", m.id)
            .put("name", m.name)
            .put("baseUrl", m.baseUrl)
            .put("apiKey", "")
            .put("model", m.model)
            .put("type", m.type)
            .put("timeout", m.timeout)
            .put("maxTokens", m.maxTokens)
            .put("pool", pool)
    }

    /**
     * 工具包偏好 → JSON。
     *
     * 只写「用户覆盖过的项」。全量写出没有意义：没覆盖的项导入方本地默认值
     * 就是对的，写出去反而会在对方那里变成一次显式覆盖（以后上游改默认值，
     * 他的机器上不生效）。
     *
     * 怎么判断「覆盖过」：[PackagePrefs] 只提供「取值」不提供「是否设置过」，
     * 所以用两条判据 ——
     *  - 包开关：读到的值与包默认值（ToolPackage.builtin）不同；
     *  - 工具权限：`toolPermission` 返回非 null（这个 API 本身就区分「没设过」）。
     * 前者是近似：用户手动设成和默认一样的值看不出来，但那种覆盖本来也不带信息。
     *
     * ALWAYS_ON 的包（core）整包跳过：它的开关恒为 true，导出去只会在导入方
     * 变成一条被忽略的无效设置。
     */
    private fun packagesJson(warnings: MutableList<String>): JSONArray {
        val arr = JSONArray()
        for (pkg in PackageRegistry.all()) {
            if (pkg.id in PackageRegistry.ALWAYS_ON) continue
            val defaultOn = pkg.builtin
            val enabled = PackagePrefs.packageEnabled(pkg.id, defaultOn)
            var overridden = enabled != defaultOn

            val tools = JSONObject()
            for (def in pkg.defs) {
                val raw = PackagePrefs.toolPermission(pkg.id, def.tool.name) ?: continue
                val perm = parsePerm(raw)
                if (perm == null) {
                    // 磁盘上有脏值（旧版本/手改 prefs）。不把它写进分享包，
                    // 否则等于把脏数据传播出去。
                    warnings.add("权限值无效，未导出：${pkg.id}/${def.tool.name} = $raw")
                    continue
                }
                tools.put(def.tool.name, perm.name)
                overridden = true
            }
            if (!overridden) continue

            arr.put(
                JSONObject()
                    .put("id", pkg.id)
                    .put("enabled", enabled)
                    .put("tools", tools)
            )
        }
        return arr
    }

    // ==================================================================== 导入

    /**
     * 导入配置模板。
     *
     * ## 冲突策略：只新增，不覆盖
     *
     * 按 id 判断：目标里已有同 id 就跳过并记 warning，绝不静默覆盖用户
     * 正在用的配置。用户想替换应当自己删掉旧的再导入——这比「导入后发现
     * 人设被换掉了」可接受得多。
     *
     * ## 为什么 id 要重写
     *
     * 同一个分享包被两个人导入时 id 必然相同。直接沿用会让第二个人的
     * 配置和第一个人的 id 撞上（未来做同步时就是事故）。所以导入时给
     * 每个新增项生成新 id，并在 warning 里说明「已重新编号」。
     *
     * 单项解析失败只跳过该项，不整体失败：一个包里 8 个人设坏了 1 个，
     * 剩下 7 个仍然值得导进来。
     *
     * ## 工具包偏好也按这个策略
     *
     * 包开关和单工具权限没有 id 可重写，但同样是「用户正在用的东西」：
     * 本地值仍等于默认值时才写，用户自己动过的一律保留并记 warning。
     * 权限尤其不能盖 —— 把一个 DENY 悄悄变成 ALLOW，等于分享包能改本机的
     * 安全边界。
     *
     * ## 为什么叫 importFrom 而不是 import
     *
     * `import` 是 Kotlin 的硬关键字，`fun import(...)` 直接编译不过；
     * 写成 ``fun `import`(...)`` 虽然合法，但调用方也必须写反引号，
     * 等于把坑推给 UI 层。所以这里用 importFrom，对外只有这一个名字。
     */
    fun importFrom(json: String): Result {
        val warnings = mutableListOf<String>()

        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            return Result(false, error = "不是合法的 JSON：${e.message ?: e.javaClass.simpleName}")
        }

        val fmt = root.optString("format")
        if (fmt != FORMAT) {
            return Result(false, error = "不是 BotForge 配置包（format=$fmt）")
        }
        val ver = root.optInt("version", -1)
        if (ver != VERSION) {
            return Result(false, error = "配置包版本不支持（version=$ver，当前支持 $VERSION）")
        }

        return try {
            writeInto(root, warnings)
            Result(true, warnings = warnings)
        } catch (e: Exception) {
            // 走到这里只有两种情况：存储层还没初始化（JVM 单测里没跑 Config.init），
            // 或 prefs 里的数据坏到读不出来。都不该把异常抛给界面 —— 抛出去
            // 就是一次崩溃，而调用方本来就有 error 字段可以展示。
            // 注意此时可能已经写进了部分人设/模型：没有事务可用，只能如实报错，
            // 让用户知道「这次导入没完整成功」，而不是假装成功。已经处理到的
            // warning 一并带回去，用户能看到走到哪一步断的。
            Result(false, error = "导入失败：${e.javaClass.simpleName} ${e.message ?: ""}", warnings = warnings)
        }
    }

    /**
     * 把已经校验过 format / version 的包写进本地配置。
     *
     * 单独拆出来只为一件事：让 [importFrom] 能把整段写入包在 try 里。
     * 校验失败的三种情况在 [importFrom] 里提前 return，不碰任何存储，
     * 所以那几条路径在 JVM 单测里可以直接跑。
     */
    private fun writeInto(root: JSONObject, warnings: MutableList<String>) {
        // 序号在同一毫秒内保证 id 唯一；跨调用靠 System.currentTimeMillis()。
        var seq = 0

        // ------------------------------------------------------------ 人设
        val personas = Config.loadPersonas()
        val personaIds = mutableSetOf<String>()
        for (p in personas) personaIds.add(p.id)
        var addedPersonas = 0
        val pArr = root.optJSONArray("personas")
        if (pArr != null) {
            for (i in 0 until pArr.length()) {
                val o = pArr.optJSONObject(i)
                if (o == null) {
                    warnings.add("人设第 ${i + 1} 项不是对象，已跳过")
                    continue
                }
                val srcId = o.optString("id")
                if (srcId.isNotEmpty() && personaIds.contains(srcId)) {
                    warnings.add("人设已存在同 id，已跳过：$srcId")
                    continue
                }
                val name = o.optString("name").trim()
                if (name.isEmpty()) {
                    warnings.add("人设第 ${i + 1} 项没有名字，已跳过")
                    continue
                }
                seq++
                val freshId = newId("persona", seq)
                personas.add(
                    Config.Persona(
                        id = freshId,
                        name = name,
                        prompt = o.optString("prompt"),
                        tone = o.optString("tone"),
                        address = o.optString("address", "你"),
                        memoryEnabled = o.optBoolean("memoryEnabled", true),
                        memoryDepth = o.optInt("memoryDepth", 20),
                        temperature = o.optDouble("temperature", 0.8).toFloat(),
                        maxTokens = o.optInt("maxTokens", 400)
                    )
                )
                personaIds.add(freshId)
                addedPersonas++
                warnings.add("人设已重新编号：${showId(srcId)} → $freshId")
            }
        }
        if (addedPersonas > 0) Config.savePersonas(personas)

        // ------------------------------------------------------------ 模型
        val models = Config.loadModels()
        val modelIds = mutableSetOf<String>()
        for (m in models) modelIds.add(m.id)
        var addedModels = 0
        val mArr = root.optJSONArray("models")
        if (mArr != null) {
            for (i in 0 until mArr.length()) {
                val o = mArr.optJSONObject(i)
                if (o == null) {
                    warnings.add("模型第 ${i + 1} 项不是对象，已跳过")
                    continue
                }
                val srcId = o.optString("id")
                if (srcId.isNotEmpty() && modelIds.contains(srcId)) {
                    warnings.add("模型已存在同 id，已跳过：$srcId")
                    continue
                }
                val name = o.optString("name").trim()
                if (name.isEmpty()) {
                    warnings.add("模型第 ${i + 1} 项没有名字，已跳过")
                    continue
                }
                seq++
                val freshId = newId("model", seq)
                models.add(
                    Config.Model(
                        id = freshId,
                        name = name,
                        baseUrl = o.optString("baseUrl"),
                        // 模板里这一项是空串；若有人手工填了 key，交给
                        // Config.saveModels 走保险箱，磁盘上仍然只有占位符。
                        apiKey = o.optString("apiKey"),
                        model = o.optString("model"),
                        type = o.optString("type", "openai"),
                        timeout = o.optInt("timeout", 120),
                        maxTokens = o.optInt("maxTokens", 400),
                        pool = readPool(o.optJSONArray("pool"))
                    )
                )
                modelIds.add(freshId)
                addedModels++
                warnings.add("模型已重新编号：${showId(srcId)} → $freshId")
            }
        }
        if (addedModels > 0) Config.saveModels(models)

        // -------------------------------------------------------- 工具包
        val pkgArr = root.optJSONArray("packages")
        if (pkgArr != null) {
            for (i in 0 until pkgArr.length()) {
                val o = pkgArr.optJSONObject(i)
                if (o == null) {
                    warnings.add("工具包第 ${i + 1} 项不是对象，已跳过")
                    continue
                }
                val pid = o.optString("id").trim()
                if (pid.isEmpty()) {
                    warnings.add("工具包第 ${i + 1} 项没有 id，已跳过")
                    continue
                }
                val pkg = PackageRegistry.find(pid)
                if (pkg == null) {
                    // 不硬写 prefs：本机没这个包时写进去也看不见，等以后装上
                    // 才突然生效，反而成了「莫名其妙被关掉」的来源。
                    warnings.add("本机未安装该工具包，已跳过：$pid")
                    continue
                }

                if (o.has("enabled")) {
                    if (pid in PackageRegistry.ALWAYS_ON) {
                        warnings.add("工具包不可关闭，已忽略开关：$pid")
                    } else {
                        val want = o.optBoolean("enabled", true)
                        val now = PackagePrefs.packageEnabled(pid, pkg.builtin)
                        // 「只新增，不覆盖」同样适用于包开关：本地值和默认值不同
                        // 就说明用户自己动过，尊重他的选择而不是被分享包翻转。
                        // 本地还是默认值时才写入，这才是「推荐组合」该有的作用范围。
                        if (now != pkg.builtin) {
                            warnings.add("工具包开关已被用户设置过，未覆盖：$pid")
                        } else if (now != want) {
                            PackageRegistry.setEnabled(pid, want)
                        }
                    }
                }

                val tools = o.optJSONObject("tools")
                if (tools != null) {
                    val keys = tools.keys()
                    while (keys.hasNext()) {
                        val toolName = keys.next()
                        val raw = tools.optString(toolName)
                        val perm = parsePerm(raw)
                        if (perm == null) {
                            warnings.add("权限值无效，已跳过：$pid/$toolName = $raw")
                            continue
                        }
                        var known = false
                        for (def in pkg.defs) {
                            if (def.tool.name == toolName) {
                                known = true
                                break
                            }
                        }
                        if (!known) {
                            warnings.add("该工具包没有这个工具，已跳过：$pid/$toolName")
                            continue
                        }
                        // 同上：本地已设过就不动。权限是安全边界，
                        // 被一个分享包悄悄从 DENY 改成 ALLOW 是最坏的一种覆盖。
                        if (PackagePrefs.toolPermission(pid, toolName) != null) {
                            warnings.add("工具权限已设置过，未覆盖：$pid/$toolName")
                            continue
                        }
                        PackageRegistry.setPermission(pid, toolName, perm)
                    }
                }
            }
        }

        if (addedPersonas == 0 && addedModels == 0 && warnings.isEmpty()) {
            warnings.add("配置包里没有人设和模型")
        }
    }

    /** 读 API 池。条目 id 留空时补一个稳定默认值，与 [Config] 自己的读法一致。 */
    private fun readPool(arr: JSONArray?): List<Config.PoolEntry> {
        if (arr == null) return emptyList()
        val out = mutableListOf<Config.PoolEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(
                Config.PoolEntry(
                    id = o.optString("id").ifBlank { "p$i" },
                    baseUrl = o.optString("baseUrl"),
                    apiKey = o.optString("apiKey"),
                    model = o.optString("model"),
                    note = o.optString("note")
                )
            )
        }
        return out
    }

    /** 严格解析权限字符串；非法值返回 null，由调用方记 warning。 */
    private fun parsePerm(raw: String?): ToolPermission? = when (raw) {
        "ALLOW" -> ToolPermission.ALLOW
        "ASK" -> ToolPermission.ASK
        "DENY" -> ToolPermission.DENY
        else -> null
    }

    /**
     * 生成导入用的新 id。
     *
     * 不用 [Config.newId]：它是「前缀 + 毫秒时间戳」，同一毫秒内连导 5 个人设
     * 会撞成同一个 id。这里补一个自增序号，包内唯一性就稳了。
     */
    private fun newId(prefix: String, seq: Int): String =
        prefix + "_" + System.currentTimeMillis().toString(36) + "_" + seq

    /** 包里的 id 可能是空串（手写的分享包）。warning 里显示成「(无 id)」而不是空白。 */
    private fun showId(raw: String): String = raw.ifEmpty { "(无 id)" }
}

// TXT_NEEDED: CFG_EXPORT_NO_PERSONA = "没有可导出的人设"
// TXT_NEEDED: CFG_EXPORT_PERSONA_MISSING = "人设不存在，已跳过：%s"
// TXT_NEEDED: CFG_EXPORT_FAILED = "导出失败：%s"
// TXT_NEEDED: CFG_IMPORT_BAD_JSON = "不是合法的 JSON：%s"
// TXT_NEEDED: CFG_IMPORT_FAILED = "导入失败：%s"
// TXT_NEEDED: CFG_IMPORT_BAD_FORMAT = "不是 BotForge 配置包（format=%s）"
// TXT_NEEDED: CFG_IMPORT_BAD_VERSION = "配置包版本不支持（version=%d，当前支持 %d）"
// TXT_NEEDED: CFG_IMPORT_ITEM_NOT_OBJECT = "%s第 %d 项不是对象，已跳过"
// TXT_NEEDED: CFG_IMPORT_PERSONA_EXISTS = "人设已存在同 id，已跳过：%s"
// TXT_NEEDED: CFG_IMPORT_MODEL_EXISTS = "模型已存在同 id，已跳过：%s"
// TXT_NEEDED: CFG_IMPORT_NO_NAME = "%s第 %d 项没有名字，已跳过"
// TXT_NEEDED: CFG_IMPORT_RENUMBERED = "%s已重新编号：%s → %s"
// TXT_NEEDED: CFG_IMPORT_PKG_NOT_INSTALLED = "本机未安装该工具包，已跳过：%s"
// TXT_NEEDED: CFG_IMPORT_PKG_ALWAYS_ON = "工具包不可关闭，已忽略开关：%s"
// TXT_NEEDED: CFG_IMPORT_PKG_SWITCH_SET = "工具包开关已被用户设置过，未覆盖：%s"
// TXT_NEEDED: CFG_IMPORT_PERM_SET = "工具权限已设置过，未覆盖：%s/%s"
// TXT_NEEDED: CFG_IMPORT_PKG_NO_ID = "工具包第 %d 项没有 id，已跳过"
// TXT_NEEDED: CFG_IMPORT_BAD_PERM = "权限值无效，已跳过：%s/%s = %s"
// TXT_NEEDED: CFG_IMPORT_BAD_PERM_EXPORT = "权限值无效，未导出：%s/%s = %s"
// TXT_NEEDED: CFG_IMPORT_TOOL_UNKNOWN = "该工具包没有这个工具，已跳过：%s/%s"
// TXT_NEEDED: CFG_IMPORT_EMPTY = "配置包里没有人设和模型"
// TXT_NEEDED: CFG_ID_PLACEHOLDER = "(无 id)"