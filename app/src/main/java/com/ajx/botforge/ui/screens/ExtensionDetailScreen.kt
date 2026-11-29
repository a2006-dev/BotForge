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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ajx.botforge.ai.tool.PackagePrefs
import com.ajx.botforge.plugin.BfpackImporter
import com.ajx.botforge.plugin.PackageCommandBridge
import com.ajx.botforge.plugin.PluginConfigField
import com.ajx.botforge.plugin.PluginRegistry
import com.ajx.botforge.plugin.PluginRunner
import com.ajx.botforge.pkg.PackageParam
import com.ajx.botforge.pkg.PermissionTag
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.FormField
import com.ajx.botforge.ui.components.InfoRow
import com.ajx.botforge.ui.components.LoadingState
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.RiskConfirmSheet
import com.ajx.botforge.ui.components.RiskConfirmSpec
import com.ajx.botforge.ui.components.RiskLevel
import com.ajx.botforge.ui.components.RowDivider
import com.ajx.botforge.ui.components.RowGroup
import com.ajx.botforge.ui.components.SecondaryButton
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.SnackBar
import com.ajx.botforge.ui.components.StatusBadge
import com.ajx.botforge.ui.components.StatusTone
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.InputShape
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.PillShape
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
 * ## 为什么只读（除试运行外）
 *
 * 扩展的安装与替换走扩展包导入（[PluginScreen]），改内容要动文件系统里的
 * plugin.json。本页不提供任何开关，因此可以随时打开当作说明书看，零误触。
 *
 * 唯一的例外是「试运行」面板：它不修改包，只是按用户在 QQ 里发指令时的
 * 同一条路径真实跑一次脚本，让作者在装机后立刻看到输出。它必须确认后才执行，
 * 且输出只留在本页。
 *
 * ## 数据与线程
 *
 * 唯一数据源是 [PluginRegistry.all]，背后是插件目录读盘（含首次触发的 reload），
 * 所以整段读取放在 [Dispatchers.IO]，主线程只接一份纯数据快照。
 * 组合期不碰盘，指令再多也不会掉帧。README 也在同一趟里读掉（[readReadme]），
 * 不在组合期开第二个 IO。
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
            title = shown?.name ?: Txt.EXT_DETAIL_FALLBACK_TITLE,
            subtitle = if (shown != null) Txt.EXT_DETAIL_VERSION_PREFIX + shown.version else null,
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
                LoadingState(message = Txt.EXT_DETAIL_LOADING)
            } else if (uninstalled) {
                // 目录已删，原详情里的指令与配置都成了过去式，
                // 继续显示会让用户以为包还在。整页换成终态，返回由用户自己点。
                EmptyState(
                    title = Txt.EXT_DETAIL_UNINSTALLED_TITLE,
                    description = String.format(Locale.US, Txt.EXT_DETAIL_UNINSTALLED_DESC_FMT, pluginId),
                    icon = Txt.EXT_DETAIL_UNINSTALLED_ICON,
                    action = {
                        SecondaryButton(text = Txt.EXT_DETAIL_BACK_TO_LIST, onClick = onBack)
                    }
                )
            } else if (shown == null) {
                EmptyState(
                    title = Txt.EXT_DETAIL_NOT_FOUND_TITLE,
                    description = String.format(Locale.US, Txt.EXT_DETAIL_NOT_FOUND_DESC_FMT, pluginId),
                    icon = Txt.EXT_DETAIL_NOT_FOUND_ICON
                )
            } else {
                BasicInfoCard(detail = shown)

                // 说明排在指令之前：先讲这个包是什么，再看它响应哪些指令。
                // 包没有 README（readme 为 null）时整块不渲染——空区块会被误读成加载失败。
                val readme = shown.readme
                if (readme != null) ReadmeSection(readme = readme)

                CommandSection(commands = shown.commands)

                // 面板动作紧跟在指令之后：两者都是「这个包会做什么」。
                // 指令要隔着 QQ 才能触发，面板动作在本页直接能点，
                // 所以按「先讲清、再能点」的顺序排。空列表时整段不渲染。
                UiActionSection(
                    pluginId = shown.id,
                    actions = shown.uiActions,
                    perms = shown.permissions
                )

                // 权限紧跟在「它会做什么」之后：读完指令自然会问「它能碰到什么」。
                // 没声明权限的包不渲染这一块。
                PermissionSection(perms = shown.permissions)

                // 配置表单排在指令之后：先让用户看清这个包会做什么，
                // 再让他决定往里填什么。没有可配置项时 ConfigSection 自己整段消失。
                ConfigSection(pluginId = shown.id, fields = shown.config)

                // 试运行放在配置之后：脚本读的是 BF_CFG_*，先把值填好再试才试得出东西。
                TryRunSection(pluginId = shown.id, commands = shown.commands)

                // 卸载是破坏性操作，单独放在页面最底部、与只读信息隔开。
                // 不做成右上角图标：那个位置容易被误触，而删包不可撤销。
                SectionHeader(text = Txt.EXT_DETAIL_SECTION_DANGER)
                RowGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !busy) { riskSpec = uninstallSpec(shown) }
                            .padding(horizontal = Spacing.md, vertical = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = Txt.EXT_DETAIL_UNINSTALL_TITLE, color = c.danger, fontSize = FontSize.body)
                            Text(
                                text = Txt.EXT_DETAIL_UNINSTALL_DESC,
                                color = c.textLow,
                                fontSize = FontSize.caption
                            )
                        }
                        Text(
                            text = if (busy) Txt.EXT_DETAIL_UNINSTALLING else Txt.EXT_DETAIL_UNINSTALL_ACTION,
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
                                    reason = Txt.EXT_DETAIL_UNINSTALL_NO_DIR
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
                            reason = String.format(Locale.US, Txt.EXT_DETAIL_UNINSTALL_FAILED_FMT, e.message ?: e.javaClass.simpleName)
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
    facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_DIR_FMT, detail.dirPath))
    facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_CMD_COUNT_FMT, detail.commands.size))
    facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_CFG_COUNT_FMT, detail.config.size))
    facts.add(Txt.EXT_DETAIL_FACT_REINSTALL)
    return RiskConfirmSpec(
        level = RiskLevel.L3,
        action = String.format(Locale.US, Txt.EXT_DETAIL_UNINSTALL_ACTION_FMT, detail.id),
        consequence = String.format(Locale.US, Txt.EXT_DETAIL_UNINSTALL_CONSEQUENCE_FMT, detail.dirPath),
        confirmWord = detail.id,
        facts = facts
    )
}

/** 基本信息卡：清单里除指令之外的每一项，按 plugin.json 的顺序陈述。 */
@Composable
private fun BasicInfoCard(detail: ExtDetail) {
    SectionHeader(text = Txt.BOTEDIT_SECTION_BASIC)

    // 键值行交给 [InfoRow]，外层用 RowGroup 画分组底与行间细线。
    // InfoRow 自身没有横向内边距（它默认被放在有内边距的容器里），
    // 所以这里补一层 padding，否则文字会贴到卡片边框上。
    RowGroup {
        FactRow(label = Txt.EXT_DETAIL_LABEL_ID, value = detail.id, mono = true)
        RowDivider()
        FactRow(label = Txt.EXT_DETAIL_LABEL_VERSION, value = detail.version)
        RowDivider()
        FactRow(label = Txt.EXT_DETAIL_LABEL_API, value = Txt.EXT_DETAIL_VERSION_PREFIX + detail.api)
        RowDivider()
        FactRow(label = Txt.PLUGIN_AUTHOR, value = detail.author.ifBlank { Txt.EXT_DETAIL_EMPTY_VALUE })
        RowDivider()
        FactRow(label = Txt.EXT_DETAIL_LABEL_LICENSE, value = detail.license.ifBlank { Txt.EXT_DETAIL_UNDECLARED })
        RowDivider()
        // 主页只显示字符串，不做成可点链接：点开外链要拿 Intent 与 Activity
        // 上下文，那是系统交互层的职责，本页只负责把清单里的事实摊开。
        // 需要访问时用户能从这里读到完整地址自己复制。
        FactRow(label = Txt.EXT_DETAIL_LABEL_HOMEPAGE, value = detail.homepage.ifBlank { Txt.EXT_DETAIL_UNDECLARED }, mono = true)
        RowDivider()
        FactRow(label = Txt.EXT_DETAIL_LABEL_DESC, value = detail.description.ifBlank { Txt.EXT_DETAIL_EMPTY_VALUE })
        RowDivider()
        // 路径用等宽字体并允许换行：用户经常要拿它去文件管理器里找目录，
        // 截断或改字距都会让对照变困难。
        FactRow(label = Txt.EXT_DETAIL_LABEL_DIR, value = detail.dirPath, mono = true)
    }
}

/** 一条只读键值行：补上横向内边距后转交 [InfoRow]。 */
@Composable
private fun FactRow(label: String, value: String, mono: Boolean = false) {
    Box(modifier = Modifier.padding(horizontal = Spacing.md)) {
        InfoRow(label = label, value = value, mono = mono)
    }
}

/**
 * README 说明块。
 *
 * ## 为什么是纯文本而不是 Markdown
 *
 * 不引入 Markdown 渲染器：为一个说明块拉进一整个解析库（连带语法高亮、
 * 图片加载、链接处理）不划算，而且渲染结果会引入新的可点区域与潜在的
 * 内容注入面。这里直接把作者写的字符原样铺出来，用户读到的是作者原文，
 * 不存在「渲染器把某个语法吃掉」的可能。
 *
 * ## 截断
 *
 * 只取前 [README_MAX_CHARS] 个字符。README 是作者自由发挥的地方，
 * 长的能有几万字；整段塞进一个 verticalScroll 里的 Text 会让本页滚动
 * 变得又长又卡。截断处补一行提示，让用户知道不是文件本身不完整。
 *
 * 读盘发生在 [loadDetail] 里（已在 IO 线程），本函数只负责渲染；
 * 包没有 README 时调用点不会调到这里，所以入参是非空字符串。
 */
@Composable
private fun ReadmeSection(readme: String) {
    val c = botColors

    SectionHeader(text = Txt.EXT_DETAIL_LABEL_DESC)
    RowGroup {
        Text(
            text = readme,
            modifier = Modifier.padding(Spacing.md),
            color = c.textHigh,
            fontSize = FontSize.caption,
            lineHeight = LineHeight.normal
        )
    }
}

/**
 * 权限声明清单：把 plugin.json 的 permissions 按风险等级着色铺开。
 *
 * ## 这些权限不拦截任何东西
 *
 * 这是**声明**，不是沙箱。当前版本不按声明限制插件行为——插件脚本以 App
 * 自身权限运行，声明只是作者的自述。所以块尾必须写明这一点：只列一排
 * 彩色徽标而不说明它不生效，等于给出一个虚假的安全承诺。
 *
 * ## 为什么空列表不渲染
 *
 * 老包没有 permissions 字段，那不是错误。摆一块「无权限声明」的空区块
 * 会让用户以为加载失败或包有问题。
 *
 * reason 字段目前恒为空（v1 清单里没有 reason），所以不渲染 reason 行；
 * 保留该字段是为了 v2 清单接进来时不用改 UI 结构。
 */
@Composable
private fun PermissionSection(perms: List<ExtPerm>) {
    if (perms.isNotEmpty()) {
        val c = botColors

        SectionHeader(text = Txt.EXT_DETAIL_SECTION_PERMS)
        RowGroup {
            // 用 for 而不是集合的迭代函数：循环体里直接调 Composable。
            for (index in perms.indices) {
                if (index > 0) RowDivider()
                PermissionRow(perm = perms[index])
            }
        }
        Text(
            text = Txt.EXT_DETAIL_PERMS_NOTE,
            modifier = Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.sm),
            color = c.textLow,
            fontSize = FontSize.caption,
            lineHeight = LineHeight.normal
        )
    }
}

/**
 * 一行权限：中文名 + 风险徽标。
 *
 * 认不出的标签（[ExtPerm.tag] 为 null）按最高风险处理并显示原文：
 * 用户装的是更新版本的包、或者作者写错了标签，两种情况下「未知」都比
 * 「低风险」更接近事实——我们确实不知道它能做什么。
 */
@Composable
private fun PermissionRow(perm: ExtPerm) {
    val c = botColors
    val tag = perm.tag

    // 风险 0-1 低、2 中、3 高；tag 为空时单独一档「未知」。
    val (toneColor, toneText) = when {
        tag == null -> c.danger to Txt.EXT_DETAIL_RISK_UNKNOWN
        tag.risk >= 3 -> c.danger to Txt.TOOL_RISKY
        tag.risk == 2 -> c.warning to Txt.EXT_DETAIL_RISK_MEDIUM
        else -> c.textLow to Txt.EXT_DETAIL_RISK_LOW
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (tag == null) perm.raw else permissionLabel(tag),
                color = c.textHigh,
                fontSize = FontSize.body
            )
            // 认不出标签时把原始字符串也打出来：否则用户只看到「未知权限」，
            // 无法判断是清单写错还是新版本的新标签。
            if (tag == null) {
                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    text = String.format(Locale.US, Txt.EXT_DETAIL_PERM_RAW_FMT, perm.raw),
                    color = c.textLow,
                    fontSize = FontSize.caption,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
        // 用自绘徽标而不是 StatusBadge：低风险要的是 c.textLow（中性灰），
        // StatusTone 只有 Success/Warning/Danger/Neutral/Info，Neutral 取的是
        // c.neutral 而不是正文灰，三档颜色和设计要求对不上。
        PermissionRiskBadge(text = toneText, color = toneColor)
    }
}

/** 风险徽标：极低透明底 + 同色文字，与 StatusBadge 的观感一致但可指定颜色。 */
@Composable
private fun PermissionRiskBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.14f), PillShape)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xxs + 1.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = FontSize.caption,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * 权限标签的中文名。
 *
 * 清单里存的是机器值（network / storage_read …），直接摆给用户看等于没解释。
 * 认不出的标签不会走到这里（[PermissionRow] 已单独处理），所以这里只需覆盖
 * 枚举现有的全部取值；将来枚举加值时编译器会在这里报缺分支，不会静默显示空白。
 */
private fun permissionLabel(tag: PermissionTag): String {
    return when (tag) {
        PermissionTag.NETWORK -> Txt.EXT_DETAIL_PERM_NETWORK
        PermissionTag.STORAGE_READ -> Txt.EXT_DETAIL_PERM_STORAGE_READ
        PermissionTag.STORAGE_WRITE -> Txt.EXT_DETAIL_PERM_STORAGE_WRITE
        PermissionTag.SHIZUKU -> "Shizuku"
        PermissionTag.LINUX_ROOT_CMD -> Txt.EXT_DETAIL_PERM_LINUX_ROOT
        PermissionTag.SENSITIVE_DATA -> Txt.EXT_DETAIL_PERM_SENSITIVE
    }
}

/**
 * 在线试运行面板：在 App 里直接跑一次插件脚本，看到真实输出。
 *
 * ## 这是真执行，不是模拟
 *
 * 点「运行」会走 [PluginRunner.run]，按包声明的 runtime 真起脚本：默认走
 * `/system/bin/sh <entry>`，声明 proot 的包走容器里的 bash。
 * 与 QQ 里收到指令时走的是同一条路径（同样的工作目录、同样的 BF_CFG_* 注入、
 * 同样的超时）。所以面板上的输出就是用户在聊天里会看到的输出。
 *
 * ## 参数不支持填
 *
 * 一律以空参数执行。指令参数（$1、$2…）的形态由作者定义，本页无法知道
 * 它期望什么；给一个自由输入框，用户填错只会得到一堆看不懂的报错。
 * 需要带参数验证请在 QQ 里发指令。
 *
 * ## 为什么要先弹确认
 *
 * 脚本可能发消息、改文件、调外部接口——点了就真的发生了。用 L1
 * （可撤销）而不是 L3：试运行本身不改插件目录、不改配置，最坏情况是
 * 脚本自己干了什么，而那是作者的行为，不是这次点击「删掉」了什么。
 *
 * ## 为什么在点击后再反查 PluginCommand
 *
 * [PluginRunner.run] 要的是 PluginCommand 真对象，而 [ExtCommand] 只是
 * 显示快照。反查放在 onConfirm 里（此时已经在 IO 线程内）而不是用
 * remember + LaunchedEffect 提前缓存：提前缓存要在组合期多挂一个副作用，
 * 还得处理「缓存为空」的状态；而反查本身只是遍历一个内存列表，
 * 点一次做一次完全够快，也不会有「缓存过期」这一类问题。
 */
@Composable
private fun TryRunSection(pluginId: String, commands: List<ExtCommand>) {
    val c = botColors
    val scope = rememberCoroutineScope()
    // runtime=proot 的包要靠 Context 才能起容器，试运行必须带上。
    // 用 applicationContext：容器是常驻的，一条 120 秒的指令不该把 Activity 钉住。
    val appCtx = LocalContext.current.applicationContext

    // 一次只跑一个：同时跑多个脚本会让输出串在一起，也容易撞上同一个
    // 临时文件。runningCmd 非空即锁住全部行。
    var runningCmd by remember { mutableStateOf<String?>(null) }
    // key 是指令名，value 是结果。只保留最近一次，不堆历史。
    var tryResult by remember { mutableStateOf<Pair<String, PluginRunner.Result>?>(null) }
    // 待确认的指令名；非空即弹确认面板。
    var pendingCmd by remember { mutableStateOf<String?>(null) }

    // 没有指令就没有可试的东西，整段不渲染。
    // 用 if 包住而不是提前 return：与本页其它区块（ConfigSection /
    // PermissionSection）保持一致，调用点不必知道这里有没有内容。
    if (commands.isNotEmpty()) {
        SectionHeader(text = Txt.EXT_DETAIL_SECTION_TRYRUN)
        Text(
            text = Txt.EXT_DETAIL_TRYRUN_NOTE,
            modifier = Modifier.padding(horizontal = Spacing.xs),
            color = c.textMid,
            fontSize = FontSize.small,
            lineHeight = LineHeight.normal
        )
        Spacer(Modifier.height(Spacing.sm))

        RowGroup {
            // 用 for 而不是集合的迭代函数：循环体里直接调 Composable。
            for (index in commands.indices) {
                if (index > 0) RowDivider()
                TryRunRow(
                    command = commands[index],
                    running = runningCmd == commands[index].command,
                    // 有别的指令在跑时也禁点：一次只跑一个。
                    enabled = runningCmd == null,
                    result = if (tryResult?.first == commands[index].command) tryResult?.second else null,
                    onRun = { pendingCmd = commands[index].command }
                )
            }
        }

        // 确认面板：从快照里拿到 command 名，确认后才去反查真对象。
        val target = pendingCmd
        if (target != null) {
            val cmd = commands.firstOrNull { it.command == target }
            // cmd 为 null 理论上不会发生（commands 是本次进入页面时的快照，
            // pendingCmd 只从它里面取）。真发生了就什么都不弹，也不在这里改
            // state——组合期写 state 会触发额外的重组，而这不是需要自愈的情形。
            if (cmd != null) {
                val facts = ArrayList<String>()
                facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_SCRIPT_FMT, cmd.entry))
                facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_TIMEOUT_FMT, cmd.timeout))
                facts.add(Txt.EXT_DETAIL_FACT_EMPTY_ARGS)
                RiskConfirmSheet(
                    spec = RiskConfirmSpec(
                        level = RiskLevel.L1,
                        action = String.format(Locale.US, Txt.EXT_DETAIL_TRYRUN_ACTION_FMT, cmd.command),
                        consequence = Txt.EXT_DETAIL_TRYRUN_CONSEQUENCE,
                        facts = facts
                    ),
                    onConfirm = {
                        pendingCmd = null
                        runningCmd = cmd.command
                        tryResult = null
                        scope.launch {
                            // 反查放在 IO 线程：PluginRegistry.all() 首次调用会触发
                            // reload（扫盘读 plugin.json），不能在主线程做。
                            val outcome = withContext(Dispatchers.IO) {
                                val real = PluginRegistry.all()
                                    .firstOrNull { it.id == pluginId }
                                    ?.commands
                                    ?.firstOrNull { it.command == cmd.command }
                                if (real == null) {
                                    // 注册中心里找不到真对象：包在跳转之间被卸载了，
                                    // 或者同 id 的另一个副本抢走了指令名。如实报告。
                                    null
                                } else {
                                    PluginRunner.run(real, emptyList(), appCtx)
                                }
                            }
                            runningCmd = null
                            val res = outcome ?: PluginRunner.Result(
                                false,
                                Txt.EXT_DETAIL_TRYRUN_UNAVAILABLE
                            )
                            tryResult = cmd.command to res
                        }
                    },
                    onDismiss = { pendingCmd = null }
                )
            }
        }
    }
}

/**
 * 一行试运行：指令名 + 说明 + 运行按钮，结果直接铺在行下方。
 *
 * 结果不弹 SnackBar 也不跳新页面：脚本输出常常是多行，需要能对着看、
 * 能复制。就地展开是唯一不用再点一次的做法。
 */
@Composable
private fun TryRunRow(
    command: ExtCommand,
    running: Boolean,
    enabled: Boolean,
    result: PluginRunner.Result?,
    onRun: () -> Unit
) {
    val c = botColors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "/" + command.command,
                    color = c.textHigh,
                    fontSize = FontSize.body,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Monospace
                )
                if (command.description.isNotBlank()) {
                    Spacer(Modifier.height(Spacing.xxs))
                    Text(
                        text = command.description,
                        color = c.textMid,
                        fontSize = FontSize.caption,
                        lineHeight = LineHeight.normal
                    )
                }
            }
            if (running) {
                // 运行中：文案换成状态，按钮本身也置灰，避免「再点一下能取消」
                // 的误解——它取消不了。
                Text(text = Txt.EXT_DETAIL_TRYRUN_RUNNING, color = c.textLow, fontSize = FontSize.caption)
            } else {
                SmallButton(text = Txt.EXT_DETAIL_TRYRUN_RUN, enabled = enabled, onClick = onRun)
            }
        }

        if (result != null) {
            Spacer(Modifier.height(Spacing.sm))
            // 成功绿、失败红。失败时 output 里已经带了退出码或错误原文
            // （PluginRunner 负责拼），这里不再加前缀。
            Text(
                text = result.output,
                color = if (result.ok) c.success else c.danger,
                fontSize = FontSize.caption,
                fontFamily = FontFamily.Monospace,
                lineHeight = LineHeight.normal
            )
        }
    }
}

/**
 * 面板动作：v2 `manifest.json` 的 `ui_actions`，在本页直接执行。
 *
 * ## 为什么它能真执行了
 *
 * 走 [PluginRunner.runUiAction]，与试运行、与 QQ 指令共用同一套分流：声明
 * proot 的包进容器，其余拉 `/system/bin/sh`，工作目录、`BF_CFG_*` 注入、
 * 超时钳制、输出截断、失败文案全在一个地方。这条路径以前不存在，`ui_actions`
 * 只在导入预览与列表页被数了一遍个数。
 *
 * ## 参数怎么进脚本
 *
 * 每个字段注入成 `BF_PARAM_<name>`，与 v1 `tools/ToolPackage.run` 的注入名
 * 一字不差——v1 `tool.json` 迁移出来的正是这样一条面板动作，换一套名字等于
 * 让老脚本在迁移后全部读不到参数。注入点集中在 [PluginRunner.envPairs]，
 * 与指令的 `BF_ARGS`、配置的 `BF_CFG_*` 并列。
 *
 * ## 为什么要先确认
 *
 * 与试运行同一个风险等级：点了就真的以 App 自身权限执行包作者的脚本。
 * 用 L1（可撤销）而不是 L3：它不改插件目录、不改配置，最坏情况是脚本自己
 * 干了什么。确认面板里带入口、超时与本次参数个数——脚本内容用户看不到，
 * 这三项是他唯一能核对的。
 *
 * ## 必填项在点击前拦
 *
 * 空着必填项就让脚本跑，脚本里只有 `$BF_PARAM_x` 为空，作者没法区分
 * 「用户没填」和「用户想留空」。这里直接不出确认面板，只给出字段名。
 */
@Composable
private fun UiActionSection(pluginId: String, actions: List<ExtUiAction>, perms: List<ExtPerm>) {
    if (actions.isEmpty()) return

    val c = botColors
    val scope = rememberCoroutineScope()
    // runtime=proot 的动作要靠 Context 起容器，与试运行同一份取法。
    val appCtx = LocalContext.current.applicationContext

    // 一次只跑一个：两条动作同时跑会让输出混在一起，也容易撞同一个临时文件。
    var runningId by remember { mutableStateOf<String?>(null) }
    // key 是动作 id，只保留最近一次结果，不堆历史。
    var result by remember { mutableStateOf<Pair<String, PluginRunner.Result>?>(null) }
    var pending by remember { mutableStateOf<PendingUiRun?>(null) }
    // 必填项没填：这条提示贴着列表显示，不进顶部 SnackBar——页顶那条
// 已经被卸载结果占用，两处提示同屏会互相盖住。
    var invalid by remember { mutableStateOf<String?>(null) }

    SectionHeader(text = Txt.EXT_DETAIL_SECTION_UI)
    Text(
        text = Txt.EXT_DETAIL_UI_NOTE,
        modifier = Modifier.padding(horizontal = Spacing.xs),
        color = c.textMid,
        fontSize = FontSize.small,
        lineHeight = LineHeight.normal
    )

    // 高危权限提示：面板动作是一个「点一下就跑脚本」的按钮，包声明了
    // 写存储 / Shizuku / 容器 root / 敏感数据时，用户在执行前就该看到。
    // 不在列表页重复，那里已经有权限徽标。
    val highRisk = perms.any { it.tag == null || (it.tag?.risk ?: 0) >= 2 }
    if (highRisk) {
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = Txt.EXT_DETAIL_UI_RISK_NOTE,
            modifier = Modifier.padding(horizontal = Spacing.xs),
            color = c.warning,
            fontSize = FontSize.caption,
            lineHeight = LineHeight.normal
        )
    }

    Spacer(Modifier.height(Spacing.xs))
    Text(
        text = String.format(Locale.US, Txt.EXT_DETAIL_UI_COUNT_FMT, actions.size),
        modifier = Modifier.padding(horizontal = Spacing.xs),
        color = c.textLow,
        fontSize = FontSize.caption
    )
    Spacer(Modifier.height(Spacing.sm))

    // 必填提示放在列表上方：用户点了执行才出现，位置离按钮近才好读。
    val invalidText = invalid
    if (invalidText != null) {
        SnackBar(message = invalidText, tone = StatusTone.Warning)
        Spacer(Modifier.height(Spacing.sm))
    }

    RowGroup {
        // 用 for 而不是集合的迭代函数：循环体里直接调 Composable。
        for (index in actions.indices) {
            if (index > 0) RowDivider()
            val action = actions[index]
            UiActionRow(
                action = action,
                running = runningId == action.id,
                enabled = runningId == null,
                result = if (result?.first == action.id) result?.second else null,
                onRun = { values ->
                    // 必填校验在这里做：UiActionRow 只负责收集值，
                    // 规则与「要不要弹确认」都放在这一层，行里不必知道。
                    val missing = action.params.firstOrNull { p ->
                        p.required && values[p.name].orEmpty().isBlank()
                    }
                    if (missing != null) {
                        invalid = String.format(
                            Locale.US,
                            Txt.EXT_DETAIL_UI_REQUIRED_FMT,
                            missing.label.ifBlank { missing.name }
                        )
                    } else {
                        invalid = null
                        pending = PendingUiRun(action.id, values)
                    }
                }
            )
        }
    }

    // 确认面板：参数快照与动作 id 一起带走——面板停留期间用户仍可改表单，
    // 取快照才不会「确认的是 A 参数、执行的是 B 参数」。
    val target = pending
    if (target != null) {
        val action = actions.firstOrNull { it.id == target.actionId }
        if (action != null) {
            val facts = ArrayList<String>()
            facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_SCRIPT_FMT, action.entry))
            facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_TIMEOUT_FMT, action.timeoutSec))
            facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_PARAM_COUNT_FMT, target.values.size))
            RiskConfirmSheet(
                spec = RiskConfirmSpec(
                    level = RiskLevel.L1,
                    action = String.format(Locale.US, Txt.EXT_DETAIL_UI_ACTION_FMT, action.label),
                    consequence = Txt.EXT_DETAIL_UI_CONSEQUENCE,
                    facts = facts
                ),
                onConfirm = {
                    pending = null
                    runningId = action.id
                    result = null
                    scope.launch {
                        // 反查 spec 与动作对象放 IO：PluginRegistry 首次调用会扫盘。
                        // 一并取执行归属，runtime 用 hostFor 从 spec 带过来，
                        // 与 commands 同一个来源，不会出现两份 runtime。
                        val outcome = withContext(Dispatchers.IO) {
                            val spec = PluginRegistry.specOf(pluginId)
                            val real = spec?.uiActions?.firstOrNull { it.id == action.id }
                            if (spec == null || real == null) {
                                null
                            } else {
                                PluginRunner.runUiAction(
                                    host = PackageCommandBridge.hostFor(spec),
                                    action = real,
                                    values = target.values,
                                    context = appCtx
                                )
                            }
                        }
                        runningId = null
                        result = action.id to (outcome ?: PluginRunner.Result(
                            false,
                            Txt.EXT_DETAIL_UI_UNAVAILABLE
                        ))
                    }
                },
                onDismiss = { pending = null }
            )
        }
    }
}

/** 待执行的面板动作：id + 点击那一刻的参数快照。 */
private data class PendingUiRun(val actionId: String, val values: Map<String, String>)

/**
 * 一条面板动作：标题 + 说明 + 参数表单 + 执行按钮，结果铺在行下方。
 *
 * 参数值与执行状态都留在行内：不同动作的字段同名是常态（两个动作都要
 * `text`），提到区块层就得按动作 id 再嵌一层 map，反而更容易写错。
 */
@Composable
private fun UiActionRow(
    action: ExtUiAction,
    running: Boolean,
    enabled: Boolean,
    result: PluginRunner.Result?,
    onRun: (Map<String, String>) -> Unit
) {
    val c = botColors

    // 初始值取作者声明的默认值。keyed by 动作 id：切包或刷新详情后不会
    // 把上一条动作的值带过来。
    var values by remember(action.id) {
        mutableStateOf(action.params.associate { it.name to it.default })
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = action.label,
                    color = c.textHigh,
                    fontSize = FontSize.body,
                    fontWeight = FontWeight.Medium
                )
                if (action.description.isNotBlank()) {
                    Spacer(Modifier.height(Spacing.xxs))
                    Text(
                        text = action.description,
                        color = c.textMid,
                        fontSize = FontSize.caption,
                        lineHeight = LineHeight.normal
                    )
                }
            }
            if (running) {
                // 运行中不给可点的按钮：这条脚本取消不了，按钮留着只会被反复点。
                Text(text = Txt.EXT_DETAIL_UI_RUNNING, color = c.textLow, fontSize = FontSize.caption)
            } else {
                SmallButton(
                    text = Txt.EXT_DETAIL_UI_RUN,
                    enabled = enabled,
                    onClick = { onRun(values) }
                )
            }
        }

        // 表单与入口信息排在按钮下面：按钮先给出「这一行能做什么」，
        // 再看要填什么，顺序与用户操作一致。
        if (action.params.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            for (p in action.params) {
                val current = values[p.name].orEmpty()
                when (p.type) {
                    PackageParam.TYPE_BOOLEAN -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = p.label.ifBlank { p.name },
                                modifier = Modifier.weight(1f),
                                color = c.textMid,
                                fontSize = FontSize.small
                            )
                            Switch(
                                checked = current == "true" || current == "1",
                                onCheckedChange = { on ->
                                    values = values + (p.name to if (on) "true" else "false")
                                }
                            )
                        }
                        Spacer(Modifier.height(Spacing.sm))
                    }
                    PackageParam.TYPE_SELECT -> {
                        // options 为空的 select 是作者写错了；退化成文本框，
                        // 至少不会变成一个点开什么都没有的死下拉。
                        if (p.options.isEmpty()) {
                            ParamField(param = p, value = current) { v ->
                                values = values + (p.name to v)
                            }
                        } else {
                            Text(
                                text = p.label.ifBlank { p.name },
                                color = c.textMid,
                                fontSize = FontSize.small
                            )
                            Spacer(Modifier.height(Spacing.xs))
                            ConfigSelectRow(
                                value = current,
                                options = p.options,
                                onPick = { picked -> values = values + (p.name to picked) }
                            )
                            Spacer(Modifier.height(Spacing.sm))
                        }
                    }
                    else -> ParamField(param = p, value = current) { v ->
                        values = values + (p.name to v)
                    }
                }
            }
        }

        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = String.format(
                Locale.US,
                Txt.EXT_DETAIL_CMD_ENTRY_FMT,
                action.entry,
                action.timeoutSec
            ),
            color = c.textLow,
            fontSize = FontSize.caption,
            lineHeight = LineHeight.normal
        )

        if (result != null) {
            Spacer(Modifier.height(Spacing.sm))
            // 成功绿、失败红；失败时 output 已带退出码或错误原文（PluginRunner 拼的）。
            Text(
                text = result.output,
                color = if (result.ok) c.success else c.danger,
                fontSize = FontSize.caption,
                fontFamily = FontFamily.Monospace,
                lineHeight = LineHeight.normal
            )
        }
    }
}

/** 一个面板动作的文本/数字参数。必填标记与提示都照清单原文显示。 */
@Composable
private fun ParamField(param: PackageParam, value: String, onChange: (String) -> Unit) {
    FormField(
        label = param.label.ifBlank { param.name } + if (param.required) " *" else "",
        value = value,
        onValueChange = onChange,
        placeholder = param.default.ifBlank { param.name },
        helper = param.hint.ifBlank { null },
        keyboardType = if (param.type == PackageParam.TYPE_NUMBER) {
            KeyboardType.Number
        } else {
            KeyboardType.Text
        },
        modifier = Modifier.padding(bottom = Spacing.sm)
    )
}

/** 指令清单：每条指令一张「卡片内小节」，分隔线由外层 RowGroup 统一画。 */
@Composable
private fun CommandSection(commands: List<ExtCommand>) {
    val c = botColors

    SectionHeader(text = Txt.EXT_DETAIL_SECTION_COMMANDS)
    Text(
        text = String.format(Locale.US, Txt.EXT_DETAIL_CMD_COUNT_FMT, commands.size),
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
                StatusBadge(text = Txt.CAP_PERM_ASK, tone = StatusTone.Warning)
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
                Txt.EXT_DETAIL_CMD_ENTRY_FMT,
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

        SectionHeader(text = Txt.EXT_DETAIL_SECTION_CONFIG)
        Text(
            text = Txt.EXT_DETAIL_CONFIG_STORAGE_NOTE,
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
                StatusBadge(text = Txt.HINT_REQUIRED, tone = StatusTone.Warning)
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
                text = value.ifBlank { Txt.EXT_DETAIL_CONFIG_SELECT_EMPTY },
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
    // v2 包与 v1 插件是两套清单：v2 的声明只存在于 PackageSpec（不进 all()），
    // 只查 all() 会让带面板动作的 v2 包在详情页显示成「插件不存在」。
    val spec = PluginRegistry.specOf(pluginId)
    if (spec != null) {
        val commands = ArrayList<ExtCommand>(spec.commands.size)
        for (cmd in spec.commands) {
            commands.add(
                ExtCommand(
                    command = cmd.command,
                    description = cmd.description,
                    entry = cmd.entry,
                    timeout = cmd.timeoutSec,
                    scopeText = scopeText(cmd.scope),
                    confirm = cmd.confirm
                )
            )
        }

        val actions = ArrayList<ExtUiAction>(spec.uiActions.size)
        for (a in spec.uiActions) {
            actions.add(
                ExtUiAction(
                    id = a.id,
                    label = a.label.ifBlank { a.id },
                    description = a.description,
                    entry = a.entry,
                    timeoutSec = a.timeoutSec,
                    params = a.params
                )
            )
        }

        val config = ArrayList<ExtConfigField>(spec.config.size)
        for (f in spec.config) {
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

        val perms = ArrayList<ExtPerm>(spec.permissions.size)
        for (d in spec.permissions) {
            perms.add(ExtPerm(raw = d.tag.tag, tag = d.tag, reason = d.reason))
        }

        return ExtDetail(
            id = spec.id,
            name = spec.name.ifBlank { spec.id },
            version = spec.version,
            api = spec.api,
            author = spec.author,
            description = spec.description,
            license = spec.license,
            homepage = spec.homepage,
            dirPath = spec.dir.absolutePath,
            readme = readReadme(spec.dir),
            commands = commands,
            uiActions = actions,
            config = config,
            permissions = perms
        )
    }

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

    val perms = ArrayList<ExtPerm>(manifest.permissions.size)
    for (raw in manifest.permissions) {
        // reason 恒为空串：v1 清单的 permissions 只有标签，没有说明文字。
        // 保留字段是为了 v2 接进来时不用改 UI 结构。
        perms.add(ExtPerm(raw = raw, tag = PermissionTag.parse(raw), reason = ""))
    }

    return ExtDetail(
        id = manifest.id,
        name = manifest.name,
        version = manifest.version,
        api = manifest.api,
        author = manifest.author,
        description = manifest.description,
        license = manifest.license,
        homepage = manifest.homepage,
        dirPath = manifest.dir.absolutePath,
        readme = readReadme(manifest.dir),
        commands = commands,
        uiActions = emptyList(),
        config = config,
        permissions = perms
    )
}

/** README 最多读这么多字符，超出部分截断并在末尾补一行提示。 */
private const val README_MAX_CHARS = 8000

/**
 * 读插件目录下的 README.md。**必须在 IO 线程调用**。
 *
 * 两种大小写都试：作者在 Windows / macOS 上写包时文件名常是 `readme.md`，
 * 而 Android 的文件系统区分大小写，只试一种会有近一半的包读不到说明。
 *
 * 不存在、内容为空、读失败（权限、目录被删）都返回 null——README 是可选的，
 * 读不到不该让整页详情失败，空文件也不该顶出一个只有标题的空区块。
 */
private fun readReadme(dir: File): String? {
    val candidates = listOf("README.md", "readme.md")
    for (name in candidates) {
        val f = File(dir, name)
        if (!f.isFile) continue
        return try {
            val text = f.readText()
            when {
                text.isBlank() -> null
                text.length > README_MAX_CHARS ->
                    text.take(README_MAX_CHARS) + Txt.EXT_DETAIL_README_TRUNCATED
                else -> text
            }
        } catch (e: Exception) {
            null
        }
    }
    return null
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
        c2c && group -> Txt.EXT_DETAIL_SCOPE_BOTH
        group -> Txt.EXT_DETAIL_SCOPE_GROUP
        c2c -> Txt.EXT_DETAIL_SCOPE_C2C
        else -> Txt.EXT_DETAIL_UNDECLARED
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

/**
 * 一个面板动作的显示快照。
 *
 * [params] 直接带 [PackageParam]（而不是再抄一份字段）：它已经在 pkg 层，
 * 且只被表单渲染读，多一层映射只会多一处能写错的地方。
 */
private data class ExtUiAction(
    val id: String,
    val label: String,
    val description: String,
    val entry: String,
    val timeoutSec: Int,
    val params: List<PackageParam>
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

/**
 * 一条权限声明的显示快照。
 *
 * [tag] 为 null 表示认不出这个标签（新版本包或作者写错），UI 按「未知」处理。
 * [reason] 目前恒为空串：v1 清单的 permissions 只有标签，没有说明文字。
 */
private data class ExtPerm(
    val raw: String,
    val tag: PermissionTag?,
    val reason: String
)

/** 一个扩展的显示快照。 */
private data class ExtDetail(
    val id: String,
    val name: String,
    val version: String,
    val api: Int,
    val author: String,
    val description: String,
    /** 许可证标识，空串表示作者未声明 */
    val license: String,
    /** 主页地址，空串表示作者未声明。只显示不跳转 */
    val homepage: String,
    val dirPath: String,
    /** README.md 正文（已截断），null 表示包里没有 README */
    val readme: String?,
    val commands: List<ExtCommand>,
    /** v2 的 ui_actions；v1 插件恒为空列表 */
    val uiActions: List<ExtUiAction>,
    val config: List<ExtConfigField>,
    val permissions: List<ExtPerm>
)