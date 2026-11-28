package com.ajx.botforge.ui.screens

import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.core.content.FileProvider
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.ConfigBundle
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.ThemeMode
import com.ajx.botforge.ui.theme.botColors
import com.ajx.botforge.ui.data.UiPrefs
import com.ajx.botforge.ui.text.Txt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * 设置中心。
 *
 * 只重组现有开关，不新增任何未实现的配置项（任务书第九节要求）。
 * 每个开关直接读写 Config 的 SharedPreferences 属性，键名与旧版完全一致，
 * 保证升级后用户既有配置不失效。
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onRequestBattery: () -> Unit,
    onRequestOverlay: () -> Unit,
    onApplyShizuku: () -> Unit,
    onReloadBots: () -> Unit,
    onOpenTerminal: () -> Unit = {},
    onOpenToolPackages: () -> Unit = {},
    onOpenTestChat: () -> Unit = {},
    onOpenMemory: () -> Unit = {},
    onOpenCapabilities: () -> Unit = {},
    onOpenAuditLog: () -> Unit = {},
    onOpenExtensions: () -> Unit = {},
    // 导出/导入的宿主接管钩子。传 null（默认）时本页用自带实现，
    // 因此 AppNavHost 不需要改动也能用；宿主想自己接分享面板时再传。
    onExportConfig: (() -> Unit)? = null,
    onImportConfig: (() -> Unit)? = null
) {
    val c = botColors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val themeMode by UiPrefs.themeMode.collectAsState()
    var autoStart by remember { mutableStateOf(true) }
    var keepAlive by remember { mutableStateOf(true) }
    var autoRestart by remember { mutableStateOf(true) }
    var searchEnabled by remember { mutableStateOf(true) }
    var agentEnabled by remember { mutableStateOf(false) }
    var toolRounds by remember { mutableIntStateOf(Config.toolMaxRounds) }
    var termMode by remember { mutableIntStateOf(Config.termMode) }
    var termChosen by remember { mutableStateOf(Config.termChosen) }
    var logEnabled by remember { mutableStateOf(true) }
    var searchTrigger by remember { mutableStateOf("model") }
    var wsIsolation by remember { mutableStateOf(false) }
    var storageIsolation by remember { mutableStateOf(false) }
    // 配置备份结果。null = 还没操作过，此时不渲染结果条。
    var bundleResult by remember { mutableStateOf<ConfigBundle.Result?>(null) }
    // 导出成功时落盘的文件名，用来告诉用户分享出去的是哪一份。
    var bundleFileName by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        autoStart = Config.autoStart
        keepAlive = Config.keepAlive
        autoRestart = Config.autoRestart
        searchEnabled = Config.searchEnabled
        agentEnabled = Config.agentEnabled
        toolRounds = Config.toolMaxRounds
        termMode = Config.termMode
        termChosen = Config.termChosen
        logEnabled = Config.logEnabled
        searchTrigger = Config.searchTrigger
        wsIsolation = Config.workspaceIsolation
        storageIsolation = Config.storageIsolation
    }

    // 导出：生成脱敏 JSON → 写进 cacheDir → 拉起系统分享。
    // 生成和落盘都要读 SharedPreferences，统一放在 IO。
    fun doExport() {
        bundleFileName = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { ConfigBundle.export(null) }
            if (!r.ok) {
                bundleResult = r
                return@launch
            }
            val f = File(ctx.cacheDir, "botforge_preset_" + System.currentTimeMillis() + ".json")
            val written = try {
                withContext(Dispatchers.IO) { f.writeText(r.json) }
                true
            } catch (e: Exception) {
                bundleResult = ConfigBundle.Result(
                    ok = false,
                    error = "写文件失败：" + (e.message ?: e.javaClass.simpleName)
                )
                false
            }
            if (!written) return@launch

            bundleResult = r
            bundleFileName = f.name
            // FileProvider 已在 AndroidManifest 里声明（authorities = ${applicationId}.fileprovider），
            // 路径表 res/xml/file_paths.xml 含 cache-path，所以 cacheDir 的文件可以直接授权分享。
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "BotForge 配置模板")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(send, "分享配置模板"))
        }
    }

    // 选文件。不同文件管理器给 .json 的 MIME 不一致（application/json、text/plain、
    // application/octet-stream 都见过），末尾兜一个通配符，真正的校验在 importFrom 里。
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            bundleFileName = ""
            scope.launch {
                val text = try {
                    withContext(Dispatchers.IO) { readTextFromUri(ctx, uri) }
                } catch (e: Exception) {
                    bundleResult = ConfigBundle.Result(
                        ok = false,
                        error = "读取所选文件失败：" + (e.message ?: e.javaClass.simpleName)
                    )
                    return@launch
                }
                // importFrom 内部会调 Config.savePersonas / saveModels，是磁盘写，
                // 不能留在主线程。
                bundleResult = withContext(Dispatchers.IO) { ConfigBundle.importFrom(text) }
            }
        }
    }

    // 宿主没接管时走本页实现。写成显式类型的 val，避免 onClick 处
    // `onExportConfig ?: { ... }` 的 lambda 期望类型推断歧义。
    val exportClick: () -> Unit = onExportConfig ?: { doExport() }
    val importClick: () -> Unit = onImportConfig ?: {
        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg1)
    ) {
        PageTopBar(title = "设置", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            SectionHeader("外观")
            SettingGroup {
                ThemeRow(current = themeMode) { UiPrefs.setThemeMode(it) }
            }

            SectionHeader("运行")
            SettingGroup {
                SwitchRow(
                    title = "开机自启",
                    desc = "系统启动后自动拉起机器人服务",
                    checked = autoStart
                ) { v ->
                    autoStart = v
                    Config.autoStart = v
                }
                SettingDivider()
                SwitchRow(
                    title = "后台保活",
                    desc = "服务被系统回收后尝试重启",
                    checked = keepAlive
                ) { v ->
                    keepAlive = v
                    Config.keepAlive = v
                }
                SettingDivider()
                SwitchRow(
                    title = "自动拉起服务",
                    desc = if (autoRestart)
                        "服务停止后会被自动重新启动（含划掉任务、被系统回收）"
                    else
                        "已关闭：服务停止后保持停止，只有手动点「启动服务」才会运行",
                    checked = autoRestart
                ) { v ->
                    autoRestart = v
                    Config.autoRestart = v
                    if (v) {
                        // 重新开启时清掉「主动停止」标记，否则开关看似打开却仍不拉活
                        Config.userStopped = false
                    }
                }
                SettingDivider()
                SwitchRow(
                    title = "写入运行日志",
                    desc = "关闭后不再记录新的日志条目",
                    checked = logEnabled
                ) { v ->
                    logEnabled = v
                    Config.logEnabled = v
                }
            }

            SectionHeader("能力")
            SettingGroup {
                ActionRow(
                    title = Txt.EXT_TITLE,
                    desc = Txt.EXT_ENTRY_DESC,
                    action = Txt.EXT_ENTRY_ACTION,
                    onClick = onOpenExtensions
                )
                SettingDivider()
                SwitchRow(
                    title = "联网搜索",
                    desc = "允许模型在回答前检索网络内容",
                    checked = searchEnabled
                ) { v ->
                    searchEnabled = v
                    Config.searchEnabled = v
                }
                SettingDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "搜索触发方式",
                            color = c.textHigh,
                            fontSize = FontSize.body,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (searchTrigger == "model") {
                                "模型自主决定是否搜索"
                            } else {
                                "关键词命中即搜索"
                            },
                            color = c.textLow,
                            fontSize = FontSize.caption
                        )
                    }
                    SmallButton(
                        text = if (searchTrigger == "model") Txt.SET_SEARCH_MODEL else Txt.SET_SEARCH_KEYWORD,
                        onClick = {
                            val next = if (searchTrigger == "model") "keyword" else "model"
                            searchTrigger = next
                            Config.searchTrigger = next
                        }
                    )
                }
                SettingDivider()
                SwitchRow(
                    title = "工具调用",
                    desc = "允许模型自主调用内置工具执行任务",
                    checked = agentEnabled
                ) { v ->
                    agentEnabled = v
                    Config.agentEnabled = v
                }
                if (agentEnabled) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md, vertical = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "工具轮数上限",
                                color = c.textHigh,
                                fontSize = FontSize.body,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "单次对话最多连续调用几轮工具，默认 4。" +
                                    "调小省 token，调大能处理更复杂的任务",
                                color = c.textLow,
                                fontSize = FontSize.caption
                            )
                        }
                        Spacer(Modifier.width(Spacing.sm))
                        SmallButton(text = "−") {
                            val next = (toolRounds - 1).coerceAtLeast(Config.MIN_TOOL_ROUNDS)
                            toolRounds = next
                            Config.toolMaxRounds = next
                        }
                        Text(
                            text = toolRounds.toString(),
                            color = c.textHigh,
                            fontSize = FontSize.body,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = Spacing.sm)
                        )
                        SmallButton(text = "+") {
                            val next = (toolRounds + 1).coerceAtMost(Config.MAX_TOOL_ROUNDS)
                            toolRounds = next
                            Config.toolMaxRounds = next
                        }
                    }
                    SettingDivider()
                    // 工具包权限入口。只放在工具调用开启时显示：
                    // agent 关掉的话，模型根本拿不到工具，配权限没有意义。
                    val pkgCount = com.ajx.botforge.ai.tool.PackageRegistry.all().size
                    val toolCount = com.ajx.botforge.ai.tool.PackageRegistry.activeTools().size
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenToolPackages)
                            .padding(horizontal = Spacing.md, vertical = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "工具包与权限",
                                color = c.textHigh,
                                fontSize = FontSize.body,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (pkgCount == 0) "正在加载工具包…"
                                else "$pkgCount 个包 · 模型当前可见 $toolCount 个工具",
                                color = c.textLow,
                                fontSize = FontSize.caption
                            )
                        }
                        SmallButton(text = "管理", onClick = onOpenToolPackages)
                    }
                }
                SettingDivider()
                // 命令工作区限制（文本级）。默认关闭 = 命令原样下发。
                // 开启后 run_command 的命令会先过 WorkspaceGuard，只能在工作区内操作。
                // 注意它和下面的「容器存储模式」不是一件事：这个只看命令字符串，
                // 容器里 /storage/emulated/0 依然完整可见，写个变量拼接就绕过去了。
                // 真正的挂载级隔离在下面那个开关，desc 里必须把两者区分说清楚。
                SwitchRow(
                    title = "命令工作区限制",
                    desc = "开启后 AI 的命令只能在 ${Config.workspaceRoot} 内操作；" +
                        "这是文本级拦截，不是沙箱，绕过写法拦不住。默认关闭。",
                    checked = wsIsolation
                ) { v ->
                    wsIsolation = v
                    Config.workspaceIsolation = v
                }
                SettingDivider()
                // 容器存储模式。这才是任务书 §2.3.2 要的「挂载级」隔离：
                // 关掉 /storage/emulated/0 的绑定，容器里根本不存在那条路径。
                // 与上面那个文本级拦截完全独立，可以各自开关。
                // 改完要重启终端会话才生效（-b 参数在会话启动时固定）。
                SwitchRow(
                    title = "容器存储隔离",
                    desc = "开启后容器只挂载应用私有工作区，" +
                        "看不到整个 /storage/emulated/0；/sdcard 指向工作区本身。" +
                        "这是挂载级隔离，改完需重开终端会话。默认关闭。",
                    checked = storageIsolation
                ) { v ->
                    storageIsolation = v
                    Config.storageIsolation = v
                }
                SettingDivider()
                // 配置备份与分享包（任务书 §2.3.4）。
                // 导出的是脱敏模板：apiKey 一律置空，baseUrl 保留。
                // 分享出去的是「人设 + 推荐工具组合」，不是凭证。
                ActionRow(
                    title = "导出配置模板",
                    desc = "把人设、模型、工具包偏好导出成一份 JSON 分享包。" +
                        "apiKey 不会包含在内，收件人需自己填。",
                    action = "导出",
                    onClick = exportClick
                )
                SettingDivider()
                ActionRow(
                    title = "导入配置模板",
                    desc = "选择一份 .json 分享包。只新增不覆盖：已存在的同名项会跳过并列出原因。",
                    action = "导入",
                    onClick = importClick
                )
                SettingDivider()
                if (bundleResult != null) {
                    BundleResultRow(result = bundleResult!!, fileName = bundleFileName)
                    SettingDivider()
                }
                // 试聊入口。放在「工具调用」区块内，因为它的用途就是验证工具调用：
                // 用户调工具出问题时，第一反应是打开工具相关设置，出口应当在这里，
                // 而不是首页那一排「人设/模型/插件」的通用导航里。
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenTestChat)
                        .padding(horizontal = Spacing.md, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "试聊（测试工具调用）",
                            color = c.textHigh,
                            fontSize = FontSize.body,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "选人设 + 模型直接对话，看每次工具调用的入参、结果与耗时。" +
                                "不需要配置 QQ 机器人。工具会真实执行。",
                            color = c.textLow,
                            fontSize = FontSize.caption
                        )
                    }
                    SmallButton(text = "试聊", onClick = onOpenTestChat)
                }
                SettingDivider()
                // 能力清单入口。紧挨试聊：用户刚看完「能调哪些工具」，
                // 下一个问题通常是「那它现在到底能干什么」。
                // 本页只读，要改开关与权限仍走上一条「工具包与权限」。
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenCapabilities)
                        .padding(horizontal = Spacing.md, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = Txt.TITLE_CAPABILITIES,
                            color = c.textHigh,
                            fontSize = FontSize.body,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = Txt.CAP_ENTRY_DESC,
                            color = c.textLow,
                            fontSize = FontSize.caption
                        )
                    }
                    SmallButton(text = Txt.CAP_ENTRY_ACTION, onClick = onOpenCapabilities)
                }
                SettingDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "终端环境",
                            color = c.textHigh,
                            fontSize = FontSize.body,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = when {
                                termMode == 1 -> "内置 Termux · 模型可执行 bash / curl / pkg install"
                                termChosen -> "已跳过 · 模型只能执行 Android 自带命令"
                                else -> "未配置 · 建议选择一种方式"
                            },
                            color = if (termMode == 1) c.textLow else c.warning,
                            fontSize = FontSize.caption
                        )
                    }
                    SmallButton(
                        text = if (termMode == 1) "重装" else "配置",
                        onClick = {
                            // 进入终端页会弹出配置选择
                            termMode = 0
                            termChosen = false
                            Config.termMode = 0
                            Config.termChosen = false
                            onOpenTerminal()
                        }
                    )
                }
            }

            SectionHeader("记忆")
            SettingGroup {
                ActionRow(
                    title = Txt.TITLE_MEMORY,
                    desc = "按会话查看本地记忆占用、轮数与最近对话",
                    action = "管理",
                    onClick = onOpenMemory
                )
            }

            SectionHeader("保活与权限")
            SettingGroup {
                ActionRow(
                    title = "电池白名单",
                    desc = "避免系统在息屏后杀掉服务",
                    action = "去设置",
                    onClick = onRequestBattery
                )
                SettingDivider()
                ActionRow(
                    title = "悬浮窗权限",
                    desc = "用于展示运行状态浮层",
                    action = "去授权",
                    onClick = onRequestOverlay
                )
                SettingDivider()
                ActionRow(
                    title = Txt.SET_SHIZUKU,
                    desc = "一键放开后台限制",
                    action = "执行",
                    onClick = onApplyShizuku
                )
            }

            SectionHeader("安全")
            SettingGroup {
                // 审计入口单独成区：它回答「模型到底动过什么」，与记忆、保活不是一类事，
                // 混在里面会被当成又一个开关行。
                ActionRow(
                    title = Txt.TITLE_AUDIT,
                    desc = Txt.AUDIT_ENTRY_DESC,
                    action = Txt.AUDIT_ENTRY_ACTION,
                    onClick = onOpenAuditLog
                )
            }

            SectionHeader("维护")
            SettingGroup {
                ActionRow(
                    title = "重载机器人",
                    desc = "重新读取配置并重建网关连接",
                    action = "重载",
                    onClick = onReloadBots
                )
            }

            Spacer(Modifier.height(Spacing.xl))
        }
    }
}

/**
 * 主题选择行。
 *
 * 三态而不是开关：用户需要「跟随系统」这一档，Boolean 表达不了。
 * 选中项用 primary 样式强调，未选中保持次级底色。
 */
@Composable
private fun ThemeRow(current: ThemeMode, onPick: (ThemeMode) -> Unit) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md)
    ) {
        Text(
            text = "主题",
            color = c.textHigh,
            fontSize = FontSize.body,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = "跟随系统会随系统明暗自动切换",
            color = c.textLow,
            fontSize = FontSize.caption
        )
        Spacer(Modifier.height(Spacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            // 用 for 语句而非集合迭代函数：Composable 循环统一写法，
            // 与全文件其余渲染保持一致。
            for (m in ThemeMode.entries) {
                SmallButton(
                    text = m.label,
                    primary = m == current,
                    onClick = { onPick(m) }
                )
            }
        }
    }
}

@Composable
private fun SettingGroup(content: @Composable () -> Unit) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.lg))
    ) {
        content()
    }
}

@Composable
private fun SettingDivider() {
    val c = botColors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.md)
            .height(Sizes.hairline)
            .background(c.line)
    )
}

@Composable
private fun SwitchRow(
    title: String,
    desc: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    val c = botColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = Spacing.md, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = c.textHigh,
                fontSize = FontSize.body,
                fontWeight = FontWeight.Medium
            )
            Text(text = desc, color = c.textLow, fontSize = FontSize.caption)
        }
        Spacer(Modifier.width(Spacing.md))
        TrackSwitch(checked = checked)
    }
}

/** 自绘开关轨道，避免系统 Switch 的默认灰。 */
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

@Composable
private fun ActionRow(
    title: String,
    desc: String,
    action: String,
    onClick: () -> Unit
) {
    val c = botColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = c.textHigh,
                fontSize = FontSize.body,
                fontWeight = FontWeight.Medium
            )
            Text(text = desc, color = c.textLow, fontSize = FontSize.caption)
        }
        Spacer(Modifier.width(Spacing.md))
        SmallButton(text = action, onClick = onClick)
    }
}

/**
 * 导出/导入结果条。
 *
 * 为什么不用弹窗：本页没有现成的 Dialog 组件，自造一个会和其它页面的信息呈现方式
 * 分叉；而且导入的 warnings 是逐条跳过原因，弹窗里放不下，用户还容易顺手关掉。
 * 放在两个入口下方，滚到那儿就能看到，和本页其它说明文字同一套字号。
 */
@Composable
private fun BundleResultRow(result: ConfigBundle.Result, fileName: String) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md)
    ) {
        Text(
            text = when {
                !result.ok -> "失败：" + result.error
                fileName.isEmpty() -> "已导入。"
                else -> "已生成 " + fileName + "，已打开系统分享。"
            },
            color = if (result.ok) c.success else c.danger,
            fontSize = FontSize.small,
            fontWeight = FontWeight.Medium
        )
        if (result.warnings.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.xs))
            WarningList(result.warnings)
        }
    }
}

/** warnings 逐条渲染。Composable 循环一律用 for 语句，不用集合迭代函数。 */
@Composable
private fun WarningList(items: List<String>) {
    val c = botColors
    Column(modifier = Modifier.fillMaxWidth()) {
        for (w in items) {
            Text(
                text = "· " + w,
                color = c.textLow,
                fontSize = FontSize.caption
            )
        }
    }
}

/**
 * 把 SAF 选中的文件读成文本。
 *
 * 单独抽出来是为了让 IOException 有明确出处：文件管理器给的 uri 可能已经失效，
 * 直接 openInputStream 返回 null，用户需要看到「打不开所选文件」而不是一句
 * 「导入失败」。调用方负责放到 IO 线程。
 */
private fun readTextFromUri(context: Context, uri: Uri): String {
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IOException("contentResolver 无法打开所选文件")
    return input.use { ins ->
        ins.bufferedReader().readText()
    }
}
