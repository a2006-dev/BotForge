package com.ajx.botforge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.ajx.botforge.ai.tool.PackagePrefs
import com.ajx.botforge.plugin.BfpackImporter
import com.ajx.botforge.plugin.PluginConfigField
import com.ajx.botforge.plugin.PluginRegistry
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.InfoRow
import com.ajx.botforge.ui.components.LoadingState
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.RiskConfirmSheet
import com.ajx.botforge.ui.components.RiskConfirmSpec
import com.ajx.botforge.ui.components.RiskLevel
import com.ajx.botforge.ui.components.RowDivider
import com.ajx.botforge.ui.components.RowGroup
import com.ajx.botforge.ui.components.SecondaryButton
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.SnackBar
import com.ajx.botforge.ui.components.StatusBadge
import com.ajx.botforge.ui.components.StatusTone
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.InputShape
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 单个扩展的详情页（只读）。
 *
 * ## 这一页回答什么
 *
 * 一个问题：「这个扩展到底是什么东西，它会响应哪些指令。」
 *
 * 扩展中心（[ExtensionHubScreen]）只给一行摘要：名字 + 版本 + 指令数。
 * 那一行足够判断「要不要点进来」，但不足以判断「能不能放心留着」——
 * 真正决定风险的是指令清单：哪条指令会跑哪个脚本、跑多久、在私聊还是群里能触发、
 * 要不要二次确认。这些字段全在 plugin.json 里，本页只是把它们原样摊开。
 *
 * ## 为什么只读
 *
 * 扩展的安装与替换走扩展包导入（[PluginScreen]），改内容要动文件系统里的
 * plugin.json。本页不提供任何开关，因此可以随时打开当作说明书看，零误触。
 *
 * ## 数据与线程
 *
 * 唯一数据源是 [PluginRegistry.all]，背后是插件目录读盘（含首次触发的 reload），
 * 所以整段读取放在 [Dispatchers.IO]，主线程只接一份纯数据快照。
 * 组合期不碰盘，指令再多也不会掉帧。
 *
 * ## 找不到插件
 *
 * pluginId 来自上一个页面，正常情况下必然存在。找不到只有两种原因：
 * 目录在跳转之间被删了，或 plugin.json 被改坏导致 parse 失败被跳过。
 * 两种都不需要用户去区分，所以只陈述事实并把 id 打出来，方便对照目录名排查。
 */
@Composable
fun ExtensionDetailScreen(
    pluginId: String,
    onBack: () -> Unit
) {
    val c = botColors
    var loading by remember { mutableStateOf(true) }
    var detail by remember { mutableStateOf<ExtDetail?>(null) }

    // 卸载相关：riskSpec 非空即弹 L3 确认面板；busy 期间锁住入口避免重复点；
    // uninstalled 为 true 时整页切成「已卸载」空态（目录已删，详情已无意义）。
    var riskSpec by remember { mutableStateOf<RiskConfirmSpec?>(null) }
    var busy by remember { mutableStateOf(false) }
    var uninstalled by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Pair<String, StatusTone>?>(null) }
    val scope = rememberCoroutineScope()

    // 只在 pluginId 变化时重读一次。不做跨页同步：用户改完文件回来时
    // 重新进本页即可拿到最新事实。
    LaunchedEffect(pluginId) {
        loading = true
        uninstalled = false
        detail = withContext(Dispatchers.IO) { loadDetail(pluginId) }
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg0)
    ) {
        // 加载中与不存在时都没有名字可用，此时标题退回固定文案，
        // 否则会出现「标题为空 + 副标题为空」的秃顶栏。
        val shown = detail
        PageTopBar(
            title = shown?.name ?: "扩展详情",
            subtitle = if (shown != null) "v" + shown.version else null,
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md)
        ) {
            Spacer(Modifier.height(Spacing.md))

            // 卸载失败的原文直接铺在页面顶部：卸载是低频操作，
            // 失败原因（权限、目录不存在）需要被读到，不能一闪而过。
            val shownNotice = notice
            if (shownNotice != null) {
                SnackBar(message = shownNotice.first, tone = shownNotice.second)
                Spacer(Modifier.height(Spacing.sm))
            }

            if (loading) {
                // 首帧一定在读插件目录，先给加载态，避免闪一个「插件不存在」再跳成详情。
                LoadingState(message = "正在读取插件清单…")
            } else if (uninstalled) {
                // 目录已删，原详情里的指令与配置都成了过去式，
                // 继续显示会让用户以为包还在。整页换成终态，返回由用户自己点。
                EmptyState(
                    title = "已卸载",
                    description = "「" + pluginId + "」的插件目录与本机配置项已删除。",
                    icon = "✓",
                    action = {
                        SecondaryButton(text = "返回扩展列表", onClick = onBack)
                    }
                )
            } else if (shown == null) {
                EmptyState(
                    title = "插件不存在",
                    description = "没有找到 id 为「" + pluginId + "」的插件。" +
                        "它可能已被删除，或 plugin.json 格式有误导致加载时被跳过。",
                    icon = "⚙"
                )
            } else {
                BasicInfoCard(detail = shown)

                CommandSection(commands = shown.commands)

                // 配置表单排在指令之后：先让用户看清这个包会做什么，
                // 再让他决定往里填什么。没有可配置项时 ConfigSection 自己整段消失。
                ConfigSection(pluginId = shown.id, fields = shown.config)

                // 卸载是破坏性操作，单独放在页面最底部、与只读信息隔开。
                // 不做成右上角图标：那个位置容易被误触，而删包不可撤销。
                SectionHeader(text = "危险操作")
                RowGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !busy) { riskSpec = uninstallSpec(shown) }
                            .padding(horizontal = Spacing.md, vertical = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "卸载这个扩展", color = c.danger, fontSize = FontSize.body)
                            Text(
                                text = "删除插件目录及其全部配置项。不可撤销。",
                                color = c.textLow,
                                fontSize = FontSize.caption
                            )
                        }
                        Text(
                            text = if (busy) "处理中" else "卸载",
                            color = if (busy) c.textLow else c.danger,
                            fontSize = FontSize.caption
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.xxl))
            }
        }
    }

    // L3 风险确认：confirmWord 是包 id，用户必须完整输入一遍才能点确认。
    val spec = riskSpec
    if (spec != null) {
        RiskConfirmSheet(
            spec = spec,
            onConfirm = {
                riskSpec = null
                val target = detail
                if (target != null) {
                    scope.launch {
                        busy = true
                        var reason: String? = null
                        try {
                            withContext(Dispatchers.IO) {
                                val root = PluginRegistry.rootDir()
                                if (root == null) {
                                    reason = "插件目录不可用。"
                                } else {
                                    // 包可能被 migrateLegacyLayout 搬到 packages/ 下了，
                                    // 两处都试：先根目录，再 packages/。直接拼 manifest.dir 不行，
                                    // 那是加载时的路径，可能在迁移前就固定了。
                                    var r = BfpackImporter.uninstall(root, target.id)
                                    if (r != null && r.startsWith("没有找到")) {
                                        val pkgs = File(root, "packages")
                                        if (pkgs.isDirectory) {
                                            r = BfpackImporter.uninstall(pkgs, target.id)
                                        }
                                    }
                                    reason = r
                                }
                            }
                        } catch (e: Exception) {
                            reason = "卸载失败：" + (e.message ?: e.javaClass.simpleName)
                        }
                        busy = false
                        // 先取成 val：reason 被内层 lambda 改写，直接读会丢掉非空判断。
                        val failure = reason
                        if (failure == null) {
                            // 目录删了才清配置：反过来会在删除失败时把配置白丢。
                            PackagePrefs.clearPackage(target.id)
                            withContext(Dispatchers.IO) { PluginRegistry.reload() }
                            // 不立刻 onBack()：删包是不可撤销操作，用户需要一个
                            // 「确实删掉了」的落点。这里把整页切成已卸载空态，
                            // 由用户自己点返回，避免页面瞬间消失像是没执行。
                            // 成功不再额外塞 SnackBar：空态已经写清 id 与结果，
                            // 两条提示叠在一起只是重复。但要清掉上一次的失败原文，
                            // 否则「先失败再重试成功」会把旧错误留在页顶。
                            notice = null
                            uninstalled = true
                        } else {
                            notice = failure to StatusTone.Danger
                        }
                    }
                }
            },
            onDismiss = { riskSpec = null }
        )
    }
}

/**
 * 卸载的 L3 确认面板入参。
 *
 * facts 里必须带目录路径：用户常常同时装了同名的改版包，
 * 只写 id 无法确认删的是哪一个。
 */
private fun uninstallSpec(detail: ExtDetail): RiskConfirmSpec {
    val facts = ArrayList<String>()
    facts.add("目录 " + detail.dirPath)
    facts.add("指令 " + detail.commands.size + " 条将一并失效")
    facts.add("本机保存的 " + detail.config.size + " 项配置（含 Token）会被清空")
    facts.add("重装后需要重新填写配置与授权")
    return RiskConfirmSpec(
        level = RiskLevel.L3,
        action = "卸载扩展 " + detail.id,
        consequence = "删除 " + detail.dirPath + " 及其全部配置项，不可撤销。",
        confirmWord = detail.id,
        facts = facts
    )
}

/** 基本信息卡：清单里除指令之外的每一项，按 plugin.json 的顺序陈述。 */
@Composable
private fun BasicInfoCard(detail: ExtDetail) {
    SectionHeader(text = "基本信息")

    // 键值行交给 [InfoRow]，外层用 RowGroup 画分组底与行间细线。
    // InfoRow 自身没有横向内边距（它默认被放在有内边距的容器里），
    // 所以这里补一层 padding，否则文字会贴到卡片边框上。
    RowGroup {
        FactRow(label = "标识", value = detail.id, mono = true)
        RowDivider()
        FactRow(label = "版本", value = detail.version)
        RowDivider()
        FactRow(label = "协议", value = "v" + detail.api)
        RowDivider()
        FactRow(label = "作者", value = detail.author.ifBlank { "（未填写）" })
        RowDivider()
        FactRow(label = "说明", value = detail.description.ifBlank { "（未填写）" })
        RowDivider()
        // 路径用等宽字体并允许换行：用户经常要拿它去文件管理器里找目录，
        // 截断或改字距都会让对照变困难。
        FactRow(label = "目录", value = detail.dirPath, mono = true)
    }
}

/** 一条只读键值行：补上横向内边距后转交 [InfoRow]。 */
@Composable
private fun FactRow(label: String, value: String, mono: Boolean = false) {
    Box(modifier = Modifier.padding(horizontal = Spacing.md)) {
        InfoRow(label = label, value = value, mono = mono)
    }
}

/** 指令清单：每条指令一张「卡片内小节」，分隔线由外层 RowGroup 统一画。 */
@Composable
private fun CommandSection(commands: List<ExtCommand>) {
    val c = botColors

    SectionHeader(text = "指令清单")
    Text(
        text = String.format(Locale.US, "共 %d 条指令", commands.size),
        modifier = Modifier.padding(horizontal = Spacing.xs),
        color = c.textMid,
        fontSize = FontSize.small
    )
    Spacer(Modifier.height(Spacing.sm))

    RowGroup {
        // 用 for 而不是集合的迭代函数：循环体里直接调 Composable。
        for (index in commands.indices) {
            if (index > 0) RowDivider()
            CommandItem(command = commands[index])
        }
    }
}

/**
 * 单条指令：指令名 + 作用域/确认标记 + 说明 + 入口与超时。
 *
 * 指令名用等宽字体：它是要被照着敲进聊天框的东西，字形必须和正文区分开。
 */
@Composable
private fun CommandItem(command: ExtCommand) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "/" + command.command,
                modifier = Modifier.weight(1f),
                color = c.textHigh,
                fontSize = FontSize.body,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace
            )
            // 需确认放在作用域左边：它是安全相关的标记，应该先被读到。
            if (command.confirm) {
                StatusBadge(text = "需确认", tone = StatusTone.Warning)
                Spacer(Modifier.width(Spacing.xs))
            }
            StatusBadge(text = command.scopeText, tone = StatusTone.Info)
        }

        if (command.description.isNotBlank()) {
            Spacer(Modifier.height(Spacing.xxs))
            Text(
                text = command.description,
                color = c.textMid,
                fontSize = FontSize.small,
                lineHeight = LineHeight.normal
            )
        }

        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = String.format(
                Locale.US,
                "入口 %s · 超时 %ds",
                command.entry,
                command.timeout
            ),
            color = c.textLow,
            fontSize = FontSize.caption,
            lineHeight = LineHeight.normal
        )
    }
}

/**
 * 配置项表单：把 plugin.json 里作者声明的 config 渲染成可编辑控件。
 *
 * ## 值存在哪里
 *
 * 只存在本机 SharedPreferences（[PackagePrefs] 的 `pkg_cfg_<pkgId>__<name>`），
 * 运行时由 PluginRunner 注入成 `BF_CFG_<name>` 环境变量交给脚本。
 * plugin.json 里永远不写值——它会被整包分发出去，Token 写进去就等于公开发布。
 * 这段说明必须在界面上，否则用户会以为「保存」是把值写回了插件目录。
 *
 * ## 为什么不是只读
 *
 * 详情页其余部分都是只读陈述事实；配置项是唯一需要用户输入的地方。
 * 它是「使用这个包的前置步骤」，不是「修改这个包」——写的是本机 KV，不是文件。
 *
 * fields 为空时整段不渲染：没有可配置项却摆一个空区块，只会让人以为加载失败。
 */
@Composable
private fun ConfigSection(pluginId: String, fields: List<ExtConfigField>) {
    // 整段由 fields 是否为空决定存在与否，不靠外层判断：
    // 调用点只需无脑调一次，空列表时这里什么都不发。
    if (fields.isNotEmpty()) {
        val c = botColors

        SectionHeader(text = "配置项")
        Text(
            text = "值存在本机，运行时以 BF_CFG_<name> 环境变量注入脚本；plugin.json 里不存值。",
            modifier = Modifier.padding(horizontal = Spacing.xs),
            color = c.textMid,
            fontSize = FontSize.small,
            lineHeight = LineHeight.normal
        )
        Spacer(Modifier.height(Spacing.sm))

        RowGroup {
            // 用 for 而不是集合的迭代函数：循环体里直接调 Composable。
            for (index in fields.indices) {
                if (index > 0) RowDivider()
                ConfigFieldRow(pluginId = pluginId, field = fields[index])
            }
        }
    }
}

/**
 * 单个配置字段：标签 + 控件 + 提示 + 环境变量名。
 *
 * 落盘时机：文本类在失焦时写（每敲一个字就写盘没有意义，也会让
 * SharedPreferences 反复 commit）；开关与下拉没有「失焦」这个动作，
 * 选中即写。两条路径都保证「用户离开这一行时值已经存下」。
 */
@Composable
private fun ConfigFieldRow(pluginId: String, field: ExtConfigField) {
    val c = botColors

    // 初始值：本机已存的值优先，其次作者声明的默认值。
    // 没有默认值也没有存量时就是空串，与「用户清空了」等价，不再区分。
    var value by remember(pluginId, field.name) {
        mutableStateOf(PackagePrefs.packageConfig(pluginId)[field.name] ?: field.default)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = field.label.ifBlank { field.name },
                modifier = Modifier.weight(1f),
                color = c.textHigh,
                fontSize = FontSize.body,
                fontWeight = FontWeight.Medium
            )
            if (field.required) {
                StatusBadge(text = "必填", tone = StatusTone.Warning)
            }
        }

        Spacer(Modifier.height(Spacing.sm))

        when (field.type) {
            PluginConfigField.TYPE_BOOLEAN -> {
                Switch(
                    checked = value == "true" || value == "1",
                    onCheckedChange = { on ->
                        val next = if (on) "true" else "false"
                        value = next
                        PackagePrefs.setPackageConfig(pluginId, field.name, next)
                    }
                )
            }
            PluginConfigField.TYPE_SELECT -> {
                // options 为空的 select 声明是作者写错了；退化成文本框，
                // 至少不会变成一个点开什么都没有的死下拉。
                if (field.options.isEmpty()) {
                    ConfigInputRow(
                        value = value,
                        placeholderText = field.default,
                        numeric = false,
                        onValueChange = { value = it },
                        onCommit = { PackagePrefs.setPackageConfig(pluginId, field.name, value) }
                    )
                } else {
                    ConfigSelectRow(
                        value = value,
                        options = field.options,
                        onPick = { picked ->
                            value = picked
                            PackagePrefs.setPackageConfig(pluginId, field.name, picked)
                        }
                    )
                }
            }
            else -> {
                ConfigInputRow(
                    value = value,
                    placeholderText = field.default,
                    numeric = field.type == PluginConfigField.TYPE_NUMBER,
                    onValueChange = { value = it },
                    onCommit = { PackagePrefs.setPackageConfig(pluginId, field.name, value) }
                )
            }
        }

        if (field.hint.isNotBlank()) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = field.hint,
                color = c.textLow,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal
            )
        }

        // 把真实的变量名打出来：脚本里写的就是它，用户要能照着核对。
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = "BF_CFG_" + field.name,
            color = c.textLow,
            fontSize = FontSize.caption,
            fontFamily = FontFamily.Monospace
        )
    }
}

/**
 * 文本/数字输入行。失焦时提交。
 *
 * 用 M3 OutlinedTextField 而不是项目自绘的 AppTextField：后者没有暴露
 * 焦点回调，拿不到「离开这一行」这个时机；而本页只需要一个朴素输入框，
 * 不需要 AppTextField 那套描边控制。
 */
@Composable
private fun ConfigInputRow(
    value: String,
    placeholderText: String,
    numeric: Boolean,
    onValueChange: (String) -> Unit,
    onCommit: () -> Unit
) {
    // 记「曾经获得过焦点」：onFocusChanged 在首次组合时就会回调一次
    // isFocused=false，若不加这层判断，一进页面就会把默认值写进 KV，
    // 用户还没输入过却已经「有值」，之后作者改默认值也不会再生效。
    var hadFocus by remember { mutableStateOf(false) }

    // onDispose 的闭包只在首次组合时注册，直接捕获 onCommit 会一直用第一次
    // 那份（里面钉着当时的 pluginId / field.name）。rememberUpdatedState 让它
    // 每次都读到最新的提交动作，切换插件后不会把旧值写到旧 key 上。
    val commitNow by rememberUpdatedState(onCommit)

    // 离开页面（返回上一页、切换插件）时行会被直接销毁，不一定有失焦回调。
    // 补一次提交，避免用户敲完 Token 直接按返回、值却丢了。
    // hadFocus 为 false 时不写：否则只是路过本页就会把作者默认值钉进 KV。
    DisposableEffect(Unit) {
        onDispose {
            if (hadFocus) commitNow()
        }
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { state ->
                if (state.isFocused) {
                    hadFocus = true
                } else if (hadFocus) {
                    // 只在真正离开时写盘。
                    onCommit()
                }
            },
        placeholder = {
            if (placeholderText.isNotEmpty()) {
                Text(text = placeholderText, fontSize = FontSize.body)
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text
        )
    )
}

/**
 * 下拉行：点一下展开候选，点一项收起并落盘。
 *
 * 不引 ExposedDropdownMenuBox：它依赖锚点测量与弹层，本页是整页
 * verticalScroll 里的普通行，展开后直接把候选铺在下方更简单，也不会
 * 出现弹层被滚动容器裁掉的问题。
 */
@Composable
private fun ConfigSelectRow(
    value: String,
    options: List<String>,
    onPick: (String) -> Unit
) {
    val c = botColors
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bg3, InputShape)
                .clickable { expanded = !expanded }
                .padding(horizontal = Spacing.md, vertical = Spacing.md)
        ) {
            Text(
                text = value.ifBlank { "（未选择）" },
                color = if (value.isBlank()) c.textLow else c.textHigh,
                fontSize = FontSize.body
            )
        }

        if (expanded) {
            for (index in options.indices) {
                val option = options[index]
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onPick(option)
                            expanded = false
                        }
                        .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
                ) {
                    Text(
                        text = option,
                        color = if (option == value) c.brand else c.textHigh,
                        fontSize = FontSize.body
                    )
                }
            }
        }
    }
}

/**
 * 读一次扩展详情。**必须在 IO 线程调用**：内部会扫插件目录并读 plugin.json。
 *
 * 只取需要的字段组成纯数据快照，不把 PluginManifest 带进组合：
 * 它持有 File，且注册中心的列表在 reload 时会被整体替换，
 * 界面拿着旧对象只会读到过期事实。
 */
private fun loadDetail(pluginId: String): ExtDetail? {
    val manifest = PluginRegistry.all().firstOrNull { it.id == pluginId } ?: return null

    val commands = ArrayList<ExtCommand>(manifest.commands.size)
    for (cmd in manifest.commands) {
        commands.add(
            ExtCommand(
                command = cmd.command,
                description = cmd.description,
                entry = cmd.entry,
                timeout = cmd.timeout,
                scopeText = scopeText(cmd.scope),
                confirm = cmd.confirm
            )
        )
    }

    val config = ArrayList<ExtConfigField>(manifest.config.size)
    for (f in manifest.config) {
        config.add(
            ExtConfigField(
                name = f.name,
                label = f.label,
                type = f.type,
                default = f.default,
                required = f.required,
                hint = f.hint,
                options = f.options
            )
        )
    }

    return ExtDetail(
        id = manifest.id,
        name = manifest.name,
        version = manifest.version,
        api = manifest.api,
        author = manifest.author,
        description = manifest.description,
        dirPath = manifest.dir.absolutePath,
        commands = commands,
        config = config
    )
}

/**
 * 作用域翻译成人话。
 *
 * PluginManifest 里只存 c2c / group 两个机器值，直接摆给用户看等于没解释；
 * 而「仅在群里能触发」正是用户判断一条指令危险程度的关键，所以必须说清楚。
 */
private fun scopeText(scope: List<String>): String {
    val c2c = scope.contains("c2c")
    val group = scope.contains("group")
    return when {
        c2c && group -> "私聊 + 群聊"
        group -> "仅群聊"
        c2c -> "仅私聊"
        else -> "未声明"
    }
}

/** 一个指令的显示快照。 */
private data class ExtCommand(
    val command: String,
    val description: String,
    val entry: String,
    val timeout: Int,
    val scopeText: String,
    val confirm: Boolean
)

/** 一个配置字段的显示快照。字段名对齐 plugin/PluginManifest.kt 的 PluginConfigField。 */
private data class ExtConfigField(
    val name: String,
    val label: String,
    val type: String,
    val default: String,
    val required: Boolean,
    val hint: String,
    val options: List<String>
)

/** 一个扩展的显示快照。 */
private data class ExtDetail(
    val id: String,
    val name: String,
    val version: String,
    val api: Int,
    val author: String,
    val description: String,
    val dirPath: String,
    val commands: List<ExtCommand>,
    val config: List<ExtConfigField>
)

// TXT_NEEDED_BEGIN
// EXT_DETAIL_FALLBACK_TITLE = "扩展详情"
// EXT_DETAIL_VERSION_PREFIX = "v"
// EXT_DETAIL_LOADING = "正在读取插件清单…"
// EXT_DETAIL_NOT_FOUND_TITLE = "插件不存在"
// EXT_DETAIL_NOT_FOUND_DESC_FMT = "没有找到 id 为「%s」的插件。它可能已被删除，或 plugin.json 格式有误导致加载时被跳过。"
// EXT_DETAIL_NOT_FOUND_ICON = "⚙"
// EXT_DETAIL_SECTION_BASIC = "基本信息"
// EXT_DETAIL_LABEL_ID = "标识"
// EXT_DETAIL_LABEL_VERSION = "版本"
// EXT_DETAIL_LABEL_API = "协议"
// EXT_DETAIL_LABEL_AUTHOR = "作者"
// EXT_DETAIL_LABEL_DESC = "说明"
// EXT_DETAIL_LABEL_DIR = "目录"
// EXT_DETAIL_EMPTY_VALUE = "（未填写）"
// EXT_DETAIL_SECTION_COMMANDS = "指令清单"
// EXT_DETAIL_CMD_COUNT_FMT = "共 %d 条指令"
// EXT_DETAIL_CMD_CONFIRM = "需确认"
// EXT_DETAIL_CMD_ENTRY_FMT = "入口 %s · 超时 %ds"
// EXT_DETAIL_SCOPE_BOTH = "私聊 + 群聊"
// EXT_DETAIL_SCOPE_GROUP = "仅群聊"
// EXT_DETAIL_SCOPE_C2C = "仅私聊"
// EXT_DETAIL_SCOPE_UNKNOWN = "未声明"
// EXT_DETAIL_SECTION_CONFIG = "配置项"
// EXT_DETAIL_CONFIG_STORAGE_NOTE = "值存在本机，运行时以 BF_CFG_<name> 环境变量注入脚本；plugin.json 里不存值。"
// EXT_DETAIL_CONFIG_REQUIRED = "必填"
// EXT_DETAIL_CONFIG_ENV_PREFIX = "BF_CFG_"
// EXT_DETAIL_CONFIG_SELECT_EMPTY = "（未选择）"
// TXT_NEEDED_END