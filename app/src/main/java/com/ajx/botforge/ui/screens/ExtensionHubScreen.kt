package com.ajx.botforge.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ajx.botforge.ai.tool.BuiltinTools
import com.ajx.botforge.ai.tool.PackageRegistry
import com.ajx.botforge.pkg.PermissionTag
import com.ajx.botforge.plugin.BfpackImporter
import com.ajx.botforge.plugin.PluginRegistry
import com.ajx.botforge.ui.components.AppCard
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.ListRow
import com.ajx.botforge.ui.components.LoadingState
import com.ajx.botforge.ui.components.PackageImportSheet
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.RiskConfirmSheet
import com.ajx.botforge.ui.components.RiskConfirmSpec
import com.ajx.botforge.ui.components.RiskLevel
import com.ajx.botforge.ui.components.RowDivider
import com.ajx.botforge.ui.components.RowGroup
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.components.SnackBar
import com.ajx.botforge.ui.components.StatusBadge
import com.ajx.botforge.ui.components.StatusTone
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 扩展中心（只读总览 + 两个管理页入口 + 本地导入扩展包）。
 *
 * 这一页只回答一件事：「这台机器人身上挂了哪些扩展」。
 *
 * 两条扩展通道必须分开陈述，因为风险模型完全不同：
 *  1. 插件（[PluginRegistry]）—— 用户自己写的脚本，靠聊天指令 `/xxx` 触发，
 *     跑在 App 内置 Linux 里。前提是用户主动下命令。
 *  2. 工具包（[PackageRegistry]）—— 交给模型直接调用的函数，按
 *     ALLOW / ASK / DENY 分档管控。模型可以自己决定调用。
 *
 * 本页的写入口有两个：
 *  1. 顶栏的「导入」链路与插件页完全一致，选 `.bfpack` → 预览清单 → L3 风险确认
 *     → [BfpackImporter.commit] 落盘，落盘后重载 [PluginRegistry] 并重新读取本页快照。
 *  2. 工具包行尾的启停开关，只写 [PackageRegistry.setEnabled]，不装不卸。
 * 插件仍然没有开关（改插件在文件系统里），逐工具改权限仍在工具包管理页。
 *
 * 数据全部来自只读 API（[BuiltinTools.ensureRegistered]、[PluginRegistry.all]、
 * [PackageRegistry.all]、[PackageRegistry.isEnabled]），背后是插件目录读盘与
 * SharedPreferences 读盘，所以整段读取放在 IO 线程，主线程只接一份纯数据快照。
 */
@Composable
fun ExtensionHubScreen(
    onBack: () -> Unit,
    onOpenPlugin: () -> Unit,
    onOpenToolPackages: () -> Unit,
    /**
     * 点击单个插件行时把插件 id 交给上层去开详情页。
     *
     * 默认空实现：本页的其它调用点（如预览、测试）不需要详情跳转，
     * 也不能因为多了一个参数就编译不过。
     */
    onOpenDetail: (String) -> Unit = {}
) {
    val c = botColors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var loading by remember { mutableStateOf(true) }
    var snapshot by remember { mutableStateOf(HubSnapshot.EMPTY) }

    // 刷新信号：进页面读一次，导入结束（无论成败）或拨了包开关再自增一次。
    // 用计数而不是布尔，连续操作也能各自触发一次重新读盘。
    var reloadTick by remember { mutableIntStateOf(0) }

    // 预览中的包：预览弹窗打开时非空
    var previewing by remember { mutableStateOf<BfpackImporter.Preview?>(null) }
    // 待落盘的临时文件 + 用户在预览页看到的 id
    var pending by remember { mutableStateOf<HubPendingImport?>(null) }
    // 非空时显示 L3 确认面板
    var riskSpec by remember { mutableStateOf<RiskConfirmSpec?>(null) }
    // 读盘 / 落盘期间禁止再次点导入
    var busy by remember { mutableStateOf(false) }
    // 一次性结果提示；成功走 Success，失败走 Danger
    var notice by remember { mutableStateOf<Pair<String, StatusTone>?>(null) }

    LaunchedEffect(reloadTick) {
        // 只有首次进页面显示加载态；导入后的刷新保留旧快照直到新数据到手，
        // 否则每次导入完成都会先闪一下「读取中」再跳回列表。
        if (reloadTick == 0) loading = true
        snapshot = withContext(Dispatchers.IO) { loadHub() }
        loading = false
    }

    // MIME 过滤故意放宽：不同文件管理器对 .bfpack 的判定不一致，
    // 常见是 application/octet-stream，也有报 application/zip 的，
    // 个别报 application/x-zip-compressed 甚至 text/plain。
    // 全是压缩包的合法 MIME 却选不了，等于功能不可用，
    // 所以末尾兜一个通配符，真正的校验放在 preview() 里做完。
    val pickLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                busy = true
                notice = null

                var copyError: String? = null
                val pack: File? = try {
                    withContext(Dispatchers.IO) { copyPackToCache(ctx, uri) }
                } catch (e: Exception) {
                    copyError = "读取所选文件失败：" + (e.message ?: e.javaClass.simpleName)
                    null
                }

                if (pack == null) {
                    busy = false
                    notice = (copyError ?: "读取所选文件失败。") to StatusTone.Danger
                    return@launch
                }

                val root = PluginRegistry.rootDir()
                val rootError = "插件目录不可用，无法导入。"

                // preview() 对非法 zip 是抛异常而不是返回 blockReason
                // （路径穿越抛 SecurityException、体积超限抛 IllegalStateException），
                // 这里把异常文案带出来，否则用户只看到一句「解析失败」，
                // 根本不知道是包坏了还是 App 版本太老。
                var previewError: String? = null
                val preview = if (root == null) {
                    null
                } else {
                    withContext(Dispatchers.IO) {
                        try {
                            BfpackImporter.preview(pack, root)
                        } catch (e: Exception) {
                            previewError = e.message ?: e.javaClass.simpleName
                            null
                        }
                    }
                }

                busy = false
                if (root == null || preview == null) {
                    runCatching { pack.delete() }
                    val reason = if (root == null) {
                        rootError
                    } else {
                        "解析扩展包失败：" + (previewError ?: "该文件可能不是有效的 .bfpack。")
                    }
                    notice = reason to StatusTone.Danger
                } else {
                    pending = HubPendingImport(pack, preview.id)
                    previewing = preview
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg0)
    ) {
        PageTopBar(
            title = Txt.EXT_TITLE,
            subtitle = Txt.EXT_SUBTITLE,
            onBack = onBack,
            actions = {
                SmallButton(
                    text = if (busy) "读取中" else Txt.SET_ACTION_IMPORT,
                    enabled = !busy,
                    onClick = {
                        notice = null
                        pickLauncher.launch(
                            arrayOf("application/zip", "application/octet-stream", "*/*")
                        )
                    }
                )
            }
        )

        val shownNotice = notice
        if (shownNotice != null) {
            SnackBar(
                message = shownNotice.first,
                tone = shownNotice.second,
                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md)
        ) {
            Spacer(Modifier.height(Spacing.md))

            if (loading) {
                // 首帧一定在读插件目录，先给加载态：否则会先闪一个空态再跳成列表。
                LoadingState(message = Txt.EXT_LOADING)
            } else if (snapshot.plugins.isEmpty() && snapshot.packages.isEmpty()) {
                EmptyState(
                    title = Txt.EXT_EMPTY_TITLE,
                    description = Txt.EXT_EMPTY_DESC,
                    icon = Txt.EXT_EMPTY_ICON
                )
            } else {
                HubOverviewCard(snapshot = snapshot)

                Spacer(Modifier.height(Spacing.sm))
                Text(
                    text = Txt.EXT_SOURCE_NOTE,
                    color = c.textLow,
                    fontSize = FontSize.caption,
                    lineHeight = LineHeight.normal
                )
                Spacer(Modifier.height(Spacing.xs))

                PluginSection(
                    plugins = snapshot.plugins,
                    onManage = onOpenPlugin,
                    onOpenDetail = onOpenDetail
                )

                PackageSection(
                    packages = snapshot.packages,
                    onManage = onOpenToolPackages,
                    onToggleEnabled = { pkgId, on ->
                        // 先把快照里这一行改掉：setEnabled 只是写 SharedPreferences，
                        // 列表要等 loadHub() 在 IO 线程读完才更新，中间这几十毫秒里开关
                        // 若还显示旧值，用户连点两下会两次都算成同一个目标值，
                        // 看起来就像「点了没反应」。万一写入没成功，随后重读的快照会纠正回来。
                        snapshot = snapshot.copy(
                            packages = snapshot.packages.map {
                                if (it.id == pkgId) it.copy(enabled = on) else it
                            }
                        )
                        // 写盘放 IO，主线程只负责自增 reloadTick 让上面的 LaunchedEffect
                        // 重跑 loadHub()——与导入那条链路的刷新方式一致，不另起机制。
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                PackageRegistry.setEnabled(pkgId, on)
                            }
                            reloadTick++
                        }
                    }
                )

                Spacer(Modifier.height(Spacing.xxl))
            }
        }
    }

    // 预览弹窗。blockReason 非空时只显示原因与关闭，没有安装入口。
    val shownPreview = previewing
    if (shownPreview != null) {
        PackageImportSheet(
            preview = shownPreview,
            onInstall = {
                val ready = pending
                if (ready == null) {
                    previewing = null
                    notice = "临时文件已丢失，请重新选择文件。" to StatusTone.Danger
                } else {
                    riskSpec = RiskConfirmSpec(
                        level = RiskLevel.L3,
                        action = "安装扩展包 " + shownPreview.id,
                        consequence = "把 " + shownPreview.id + " v" + shownPreview.version +
                            " 写入插件目录并立即重新加载。若已存在同 id 的包会被整体替换，" +
                            "原目录内容不保留。",
                        confirmWord = shownPreview.id,
                        facts = previewFacts(shownPreview)
                    )
                    // 同一个点击里把预览置空、把确认面板置上：两次状态写入在同一帧合并，
                    // 重绘后只剩一层弹窗，不会出现两层 Dialog 叠着抢返回键。
                    previewing = null
                }
            },
            onDismiss = {
                previewing = null
                val abandoned = pending
                pending = null
                if (abandoned != null) runCatching { abandoned.pack.delete() }
            }
        )
    }

    // L3 风险确认：confirmWord 是包 id，用户必须完整输入一遍才能点确认。
    val spec = riskSpec
    if (spec != null) {
        RiskConfirmSheet(
            spec = spec,
            onConfirm = {
                riskSpec = null
                val ready = pending
                pending = null
                if (ready != null) {
                    scope.launch {
                        busy = true
                        try {
                            val root = PluginRegistry.rootDir()
                            val reason: String? = if (root == null) {
                                "插件目录不可用，无法写入。"
                            } else {
                                try {
                                    withContext(Dispatchers.IO) {
                                        BfpackImporter.commit(ready.pack, root, ready.expectedId)
                                    }
                                } catch (e: Exception) {
                                    "写入扩展包失败：" + (e.message ?: e.javaClass.simpleName)
                                }
                            }

                            if (reason == null) {
                                // reload() 要读磁盘，不能留在主线程；快照由下面自增的
                                // reloadTick 触发 LaunchedEffect 重新 loadHub() 拿到。
                                withContext(Dispatchers.IO) {
                                    runCatching { PluginRegistry.reload() }
                                }
                                notice = ("已安装 " + ready.expectedId + "。") to StatusTone.Success
                            } else {
                                notice = reason to StatusTone.Danger
                            }
                        } finally {
                            // 成功失败都要清掉缓存里的临时包，否则每导入一次就多留一份副本
                            runCatching { ready.pack.delete() }
                            busy = false
                            // 成败都重跑一次快照：失败也可能在磁盘上留下了半成品，
                            // 让用户不离开本页就能看到真实状态。
                            reloadTick++
                        }
                    }
                }
            },
            onDismiss = {
                riskSpec = null
                val abandoned = pending
                pending = null
                if (abandoned != null) runCatching { abandoned.pack.delete() }
            }
        )
    }
}

/**
 * 待落盘的导入任务。
 *
 * 预览页看到的 [expectedId] 与临时包 [pack] 必须一起带走：
 * 分成两个状态变量存，会在「预览 A、确认 B」的时序下错位，
 * 而错位的后果是 [BfpackImporter.commit] 的防替换校验失去意义。
 */
private data class HubPendingImport(val pack: File, val expectedId: String)

/**
 * 把 SAF 给的 Uri 复制到 cacheDir，返回临时文件。
 *
 * 调用方必须放在 IO 线程：这里同步读完整份输入流，
 * 包可能有几百 KB 到几十 MB，在主线程做就是一次 ANR 抽奖。
 *
 * 用 cacheDir 而不是 filesDir：系统能自行回收，
 * 导入结束立刻删除只是尽快还空间，不是唯一的兜底。
 */
private fun copyPackToCache(context: Context, uri: Uri): File {
    val target = File(context.cacheDir, "import_" + System.currentTimeMillis() + ".bfpack")
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IOException("contentResolver 无法打开所选文件")
    input.use { ins ->
        FileOutputStream(target).use { out ->
            ins.copyTo(out, 8192)
        }
    }
    return target
}

/**
 * L3 确认面板里的事实清单。
 *
 * 权限排在指令之后、警告之前：它们是「装之前该知道」的核心信息，
 * 若全塞进 consequence 一句话里会被读成背景噪音。
 */
private fun previewFacts(p: BfpackImporter.Preview): List<String> {
    val facts = ArrayList<String>()
    facts.add("标识 " + p.id + "，版本 " + p.version + "，协议 v" + p.api)
    facts.add("解压后 " + formatBytes(p.totalBytes) + "，共 " + p.fileCount + " 个文件")
    facts.add("运行时 " + p.runtime)

    if (p.commands.isNotEmpty()) {
        facts.add("覆盖指令 " + p.commands.size + " 条：" + joinAsSlash(p.commands))
    }
    if (p.apiTools.isNotEmpty()) {
        facts.add("暴露 AI 工具 " + p.apiTools.size + " 个：" + p.apiTools.joinToString("、"))
    }
    if (p.uiActions.isNotEmpty()) {
        facts.add("面板动作 " + p.uiActions.size + " 个：" + p.uiActions.joinToString("、"))
    }

    if (p.permissions.isEmpty()) {
        facts.add("未声明任何权限")
    } else {
        facts.add("声明权限 " + p.permissions.size + " 项：")
        facts.addAll(p.permissions)
    }

    if (p.warnings.isNotEmpty()) {
        facts.add("导入前提示 " + p.warnings.size + " 条：")
        facts.addAll(p.warnings)
    }
    return facts
}

/** 指令名在 UI 里一律带斜杠前缀，与 /help 的展示保持一致。 */
private fun joinAsSlash(list: List<String>): String =
    list.joinToString("、") { "/" + it }

/**
 * 解压体积给人看：MB 保留一位小数，KB 取整，B 原样。
 *
 * 固定 [Locale.US]：某些区域设置会把小数点写成逗号，
 * 而「3.2 MB」在中文界面里没有歧义。
 */
private fun formatBytes(bytes: Long): String {
    if (bytes >= 1024L * 1024L) {
        return String.format(Locale.US, "%.1f MB", bytes.toDouble() / (1024.0 * 1024.0))
    }
    if (bytes >= 1024L) {
        return (bytes / 1024L).toString() + " KB"
    }
    return bytes.toString() + " B"
}

/** 概览卡：一行说清三条渠道各有多少东西。 */
@Composable
private fun HubOverviewCard(snapshot: HubSnapshot) {
    val c = botColors
    val toolTotal = snapshot.packages.sumOf { it.toolCount }

    AppCard {
        Text(
            text = String.format(Locale.US, Txt.EXT_OVERVIEW_FMT, snapshot.plugins.size, snapshot.packages.size, toolTotal),
            color = c.textHigh,
            fontSize = FontSize.bodyLarge,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = Txt.EXT_OVERVIEW_SUB,
            color = c.textLow,
            fontSize = FontSize.caption,
            lineHeight = LineHeight.normal
        )
    }
}

/** 区块一：插件。 */
@Composable
private fun PluginSection(
    plugins: List<HubPlugin>,
    onManage: () -> Unit,
    onOpenDetail: (String) -> Unit
) {
    val c = botColors

    SectionHeader(text = Txt.EXT_SECTION_PLUGIN)
    Text(
        text = Txt.EXT_PLUGIN_DESC,
        modifier = Modifier.padding(horizontal = Spacing.xs),
        color = c.textMid,
        fontSize = FontSize.small,
        lineHeight = LineHeight.normal
    )
    Spacer(Modifier.height(Spacing.sm))

    if (plugins.isEmpty()) {
        EmptyState(
            title = Txt.EXT_PLUGIN_EMPTY_TITLE,
            description = Txt.EXT_PLUGIN_EMPTY_DESC,
            icon = Txt.EXT_SECTION_ICON
        )
    } else {
        RowGroup {
            // 用 for 循环而不是批量迭代：循环体里直接调 Composable。
            for (index in plugins.indices) {
                if (index > 0) RowDivider()
                val plugin = plugins[index]
                PluginRow(
                    plugin = plugin,
                    onClick = { onOpenDetail(plugin.id) }
                )
            }
        }
    }

    Spacer(Modifier.height(Spacing.md))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
    ) {
        SmallButton(text = Txt.EXT_MANAGE_PLUGIN, onClick = onManage)
    }
}

/** 单个插件一行：名字 + （版本 · 指令数）+ 风险徽标 + 能力标签。 */
@Composable
private fun PluginRow(plugin: HubPlugin, onClick: () -> Unit) {
    // 只有面板动作、没有指令的包（v2 纯 ui_actions）要说清是「几个面板动作」，
    // 否则副标题会显示「v1.0.0 · 0 条指令」，看起来像这个包什么都没提供。
    val subtitle = if (plugin.commandCount == 0 && plugin.uiActionCount > 0) {
        String.format(Locale.US, Txt.EXT_PLUGIN_ROW_UI_FMT, plugin.version, plugin.uiActionCount)
    } else {
        String.format(Locale.US, Txt.EXT_PLUGIN_ROW_FMT, plugin.version, plugin.commandCount)
    }
    ListRow(
        title = plugin.name,
        subtitle = subtitle,
        onClick = onClick,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (plugin.highRisk > 0) {
                    StatusBadge(
                        text = String.format(Locale.US, Txt.EXT_RISK_BADGE_FMT, plugin.highRisk),
                        tone = StatusTone.Danger
                    )
                    Spacer(Modifier.width(Spacing.xs))
                }
                StatusBadge(
                    text = if (plugin.commandCount > 0) Txt.EXT_CAP_COMMAND else Txt.EXT_CAP_UI_ACTION,
                    tone = StatusTone.Neutral
                )
            }
        }
    )
}

/** 区块二：工具包。 */
@Composable
private fun PackageSection(
    packages: List<HubPackage>,
    onManage: () -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit
) {
    val c = botColors

    SectionHeader(text = Txt.EXT_SECTION_PACKAGE)
    Text(
        text = Txt.EXT_PACKAGE_DESC,
        modifier = Modifier.padding(horizontal = Spacing.xs),
        color = c.textMid,
        fontSize = FontSize.small,
        lineHeight = LineHeight.normal
    )
    Spacer(Modifier.height(Spacing.sm))

    if (packages.isEmpty()) {
        EmptyState(
            title = Txt.EXT_PACKAGE_EMPTY_TITLE,
            description = Txt.EXT_PACKAGE_EMPTY_DESC,
            icon = Txt.EXT_SECTION_ICON
        )
    } else {
        RowGroup {
            for (index in packages.indices) {
                if (index > 0) RowDivider()
                PackageRow(
                    pkg = packages[index],
                    onToggleEnabled = onToggleEnabled
                )
            }
        }
    }

    Spacer(Modifier.height(Spacing.md))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
    ) {
        SmallButton(text = Txt.EXT_MANAGE_PACKAGE, onClick = onManage)
    }
}

/**
 * 单个工具包一行：名字 + 工具数 + 能力标签 + 来源标签 + 启停开关。
 *
 * 启用状态只由右侧开关表达，不再另挂「已启用 / 已停用」徽标：同一件事说两遍，
 * 一旦两者刷新不同步就会出现「徽标说启用、开关看着关着」的自相矛盾。
 *
 * 「内置 / 本地导入」用 Info 而非 Success：它是来源标记，不是一种好状态。
 */
@Composable
private fun PackageRow(pkg: HubPackage, onToggleEnabled: (String, Boolean) -> Unit) {
    val c = botColors
    ListRow(
        title = pkg.displayName,
        subtitle = String.format(Locale.US, Txt.EXT_PACKAGE_ROW_FMT, pkg.toolCount),
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusBadge(text = Txt.EXT_CAP_AI_TOOL, tone = StatusTone.Neutral)
                Spacer(Modifier.width(Spacing.xs))
                StatusBadge(
                    text = if (pkg.builtin) Txt.EXT_SOURCE_BUILTIN else Txt.EXT_SOURCE_LOCAL,
                    tone = StatusTone.Info
                )
                Spacer(Modifier.width(Spacing.sm))
                if (pkg.locked) {
                    // 核心包恒为启用（PackageRegistry.isEnabled 内部不认 false），
                    // 给一个能拨的开关就是在骗用户，所以这里只留文字。
                    Text(
                        text = "锁定",
                        color = c.textMid,
                        fontSize = FontSize.caption
                    )
                } else {
                    // 这个开关只是「用户对包的管理决定」：不装、不卸、不改任何权限，
                    // 只是把它的工具从 PackageRegistry.activeTools 的返回里整包摘掉，
                    // 下一次组装 schema 时模型就看不到它们。所以拨一下立刻生效，
                    // 也不需要任何安装/卸载动作为它兜底。
                    Box(
                        modifier = Modifier
                            // 开关自己吃掉点击：PackageRow 目前没有行级 onClick，
                            // 但 Row 里将来若加了整行动作，这一层也要先拦下来，
                            // 否则点开关会顺带触发整行。
                            .clickable { onToggleEnabled(pkg.id, !pkg.enabled) }
                            .padding(Spacing.xxs)
                    ) {
                        TrackSwitch(checked = pkg.enabled)
                    }
                }
            }
        }
    )
}

/**
 * 自绘开关。与 ToolPackageScreen / SettingsScreen 里那两处同款，
 * 那边是 private，改可见性只为一个开关不值得，就在本文件复制一份保持视觉一致。
 */
@Composable
private fun TrackSwitch(checked: Boolean) {
    val c = botColors
    Box(
        modifier = Modifier
            .size(width = 44.dp, height = 26.dp)
            .background(
                if (checked) c.brand else c.bg4,
                RoundedCornerShape(Radius.full)
            )
            .border(
                Sizes.hairline,
                if (checked) c.brand else c.lineStrong,
                RoundedCornerShape(Radius.full)
            ),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 3.dp)
                .size(20.dp)
                .background(
                    if (checked) c.textInverse else c.textMid,
                    CircleShape
                )
        )
    }
}

/**
 * 读一次扩展快照。**必须在 IO 线程调用**：内部读插件目录与 SharedPreferences。
 *
 * 先 ensureRegistered 再读注册表：正常流程 App.onCreate 已经注册过，
 * 这一步只覆盖「清数据后直接进本页」，否则注册表为空会误报「没有工具包」。
 */
private fun loadHub(): HubSnapshot {
    BuiltinTools.ensureRegistered()

    val plugins = ArrayList<HubPlugin>()
    for (manifest in PluginRegistry.all()) {
        var highRisk = 0
        for (raw in manifest.permissions) {
            val tag = PermissionTag.parse(raw)
            // 未知标签按高危处理：parse 返回 null 表示清单里有不认识的权限，
            // 此时它的风险不可知，宁可多报也不能漏报。
            if (tag == null || tag.risk >= 2) highRisk++
        }
        plugins.add(
            HubPlugin(
                id = manifest.id,
                name = manifest.name,
                version = manifest.version,
                commandCount = manifest.commands.size,
                uiActionCount = 0,
                permissions = manifest.permissions.size,
                highRisk = highRisk
            )
        )
    }

    // v2 包（manifest.json）也列进来：它们不在 PluginRegistry.all() 里
    // （那份是 v1 的 PluginManifest），只列 v1 会让「装了带面板动作的 v2 包」
    // 在本页完全看不见，详情页也就无从进入。与 v1 不会重 id：
    // scanV2Dir 见到已加载的 id 会跳过，所以这里不需要去重。
    for (spec in PluginRegistry.v2Packages()) {
        var highRisk = 0
        for (d in spec.permissions) {
            if (d.tag.risk >= 2) highRisk++
        }
        plugins.add(
            HubPlugin(
                id = spec.id,
                name = spec.name.ifBlank { spec.id },
                version = spec.version,
                commandCount = spec.commands.size,
                uiActionCount = spec.uiActions.size,
                permissions = spec.permissions.size,
                highRisk = highRisk
            )
        )
    }

    val packages = PackageRegistry.all().map { pkg ->
        HubPackage(
            id = pkg.id,
            displayName = pkg.displayName,
            toolCount = pkg.defs.size,
            builtin = pkg.builtin,
            // ALWAYS_ON 里的包恒为启用（isEnabled 内部已处理），无需额外判断。
            enabled = PackageRegistry.isEnabled(pkg),
            // 与 ToolPackageScreen 的 locked 判定同源：两个页面必须锁同一批包，
            // 否则一边能关、一边显示锁定，用户会以为是 bug。
            locked = pkg.id in PackageRegistry.ALWAYS_ON
        )
    }

    return HubSnapshot(plugins = plugins, packages = packages)
}

/** 一个插件的显示快照。 */
private data class HubPlugin(
    val id: String,
    val name: String,
    val version: String,
    val commandCount: Int,
    /** v2 面板动作数；v1 插件恒为 0 */
    val uiActionCount: Int,
    /** 清单里声明的权限条目数（原始字符串，未必都认得）。 */
    val permissions: Int,
    /**
     * 高危权限条目数。
     *
     * 高危指 [PermissionTag.risk] 大于等于 2（写存储、借 Shizuku、容器 root、敏感数据）。
     * **未知标签也算高危**：解析不出来的权限风险不可知，未知即风险，宁可多报一条，
     * 也不能因为一个拼错的标签就把风险徽标藏掉。
     */
    val highRisk: Int
)

/** 一个工具包的显示快照。 */
private data class HubPackage(
    val id: String,
    val displayName: String,
    val toolCount: Int,
    val builtin: Boolean,
    val enabled: Boolean,
    /** 属于 [PackageRegistry.ALWAYS_ON]：开关要显示成锁定且不可点。 */
    val locked: Boolean
)

/** 整页快照：一次读取，UI 只读消费。 */
private data class HubSnapshot(
    val plugins: List<HubPlugin>,
    val packages: List<HubPackage>
) {
    companion object {
        val EMPTY = HubSnapshot(emptyList(), emptyList())
    }
}