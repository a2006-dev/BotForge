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
import com.ajx.botforge.ui.components.RiskConfirmSheet
import com.ajx.botforge.ui.components.RiskConfirmSpec
import com.ajx.botforge.ui.components.RiskLevel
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
    // 原本只能从首页 QuickLinks 进入的四个二级页，现由本页能力分组承接。
    // 默认空 lambda：本页可能被预览或测试直接调用，缺省时点击无反应而不是编译失败。
    onOpenPersonas: () -> Unit = {},
    onOpenModels: () -> Unit = {},
    onOpenTools: () -> Unit = {},
    onOpenPermissions: () -> Unit = {},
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
    // 非空时弹「容器存储隔离」风险确认。点开关只填这个 state，
    // 真正的 storageIsolation / Config.storageIsolation 在 onConfirm 里才写。
    var storageRiskSpec by remember { mutableStateOf<RiskConfirmSpec?>(null) }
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
                    error = Txt.SET_EXPORT_WRITE_FAILED + (e.message ?: e.javaClass.simpleName)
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
                putExtra(Intent.EXTRA_SUBJECT, Txt.SET_EXPORT_SUBJECT)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(send, Txt.SET_EXPORT_CHOOSER))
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
                        error = Txt.SET_IMPORT_READ_FAILED + (e.message ?: e.javaClass.simpleName)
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
        PageTopBar(title = Txt.TITLE_SETTINGS, onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            SectionHeader(Txt.SET_SECTION_APPEARANCE)
            SettingGroup {
                ThemeRow(current = themeMode) { UiPrefs.setThemeMode(it) }
            }

            SectionHeader(Txt.SET_SECTION_RUNTIME)
            SettingGroup {
                SwitchRow(
                    title = Txt.SET_BOOT_TITLE,
                    desc = Txt.SET_BOOT_DESC,
                    checked = autoStart
                ) { v ->
                    autoStart = v
                    Config.autoStart = v
                }
                SettingDivider()
                SwitchRow(
                    title = Txt.SET_KEEPALIVE_TITLE,
                    desc = Txt.SET_KEEPALIVE_DESC,
                    checked = keepAlive
                ) { v ->
                    keepAlive = v
                    Config.keepAlive = v
                }
                SettingDivider()
                SwitchRow(
                    title = Txt.SET_AUTORESTART_TITLE,
                    desc = if (autoRestart)
                        Txt.SET_AUTORESTART_DESC_ON
                    else
                        Txt.SET_AUTORESTART_DESC_OFF,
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
                    title = Txt.SET_LOG_TITLE,
                    desc = Txt.SET_LOG_DESC,
                    checked = logEnabled
                ) { v ->
                    logEnabled = v
                    Config.logEnabled = v
                }
            }

            SectionHeader(Txt.SET_SECTION_CAPABILITY)
            SettingGroup {
                ActionRow(
                    title = Txt.EXT_TITLE,
                    desc = Txt.EXT_ENTRY_DESC,
                    action = Txt.EXT_ENTRY_ACTION,
                    onClick = onOpenExtensions
                )
                SettingDivider()
                // 首页原来的「快捷入口」并到这里：人设 / 模型 / 工具集 / 权限。
                // 它们不是开关，是纯入口，所以用 ActionRow 而不是 SwitchRow。
                ActionRow(
                    title = Txt.LINK_PERSONA,
                    desc = Txt.LINK_PERSONA_DESC,
                    action = Txt.SET_ACTION_MANAGE,
                    onClick = onOpenPersonas
                )
                SettingDivider()
                ActionRow(
                    title = Txt.LINK_MODEL,
                    desc = Txt.LINK_MODEL_DESC,
                    action = Txt.SET_ACTION_MANAGE,
                    onClick = onOpenModels
                )
                SettingDivider()
                ActionRow(
                    title = Txt.LINK_TOOLS,
                    desc = Txt.LINK_TOOLS_DESC,
                    action = Txt.SET_ACTION_MANAGE,
                    onClick = onOpenTools
                )
                SettingDivider()
                ActionRow(
                    title = Txt.LINK_PERMISSIONS,
                    desc = Txt.LINK_PERMISSIONS_DESC,
                    action = Txt.SET_ACTION_MANAGE,
                    onClick = onOpenPermissions
                )
                SettingDivider()
                SwitchRow(
                    title = Txt.SET_SEARCH_TITLE,
                    desc = Txt.SET_SEARCH_DESC,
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
                            text = Txt.SET_SEARCH_TRIGGER,
                            color = c.textHigh,
                            fontSize = FontSize.body,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (searchTrigger == "model") {
                                Txt.SET_SEARCH_MODE_MODEL_DESC
                            } else {
                                Txt.SET_SEARCH_MODE_KEYWORD_DESC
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
                    title = Txt.SET_AGENT_TITLE,
                    desc = Txt.SET_AGENT_DESC,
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
                                text = Txt.SET_TOOL_ROUNDS_TITLE,
                                color = c.textHigh,
                                fontSize = FontSize.body,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = Txt.SET_TOOL_ROUNDS_DESC,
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
                                text = Txt.SET_PKG_ENTRY_TITLE,
                                color = c.textHigh,
                                fontSize = FontSize.body,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (pkgCount == 0) Txt.SET_PKG_LOADING
                                else String.format(Txt.SET_PKG_SUMMARY_FMT, pkgCount, toolCount),
                                color = c.textLow,
                                fontSize = FontSize.caption
                            )
                        }
                        SmallButton(text = Txt.SET_ACTION_MANAGE, onClick = onOpenToolPackages)
                    }
                }
                SettingDivider()
                // 命令工作区限制（文本级）。默认关闭 = 命令原样下发。
                // 开启后 run_command 的命令会先过 WorkspaceGuard，只能在工作区内操作。
                // 注意它和下面的「容器存储模式」不是一件事：这个只看命令字符串，
                // 容器里 /storage/emulated/0 依然完整可见，写个变量拼接就绕过去了。
                // 真正的挂载级隔离在下面那个开关，desc 里必须把两者区分说清楚。
                SwitchRow(
                    title = Txt.SET_WS_TITLE,
                    desc = String.format(Txt.SET_WS_DESC_FMT, Config.workspaceRoot),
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
                    title = Txt.SET_STORAGE_TITLE,
                    desc = Txt.SET_STORAGE_DESC,
                    checked = storageIsolation
                ) { v ->
                    // 不在这里写 Config：先把「切到哪个方向」打包成 L4 风险说明，
                    // 由调用方末尾的 RiskConfirmSheet 收集核对词，确认后才真正落盘。
                    storageRiskSpec = if (v) {
                        RiskConfirmSpec(
                            level = RiskLevel.L4,
                            action = "开启容器存储隔离",
                            consequence = "开启后容器里将看不到 /storage/emulated/0，" +
                                "所有把宿主路径写死在脚本里的读写都会立刻报 No such file；" +
                                "依赖共享存储取放文件的脚本在隔离下无法工作。",
                            confirmWord = "容器存储隔离",
                            facts = listOf(
                                "模式将从「共享存储（可读写）」切换为「仅应用私有工作区」",
                                "改完需重启终端会话才生效：挂载参数在会话启动时固定，旧会话仍按老模式运行"
                            )
                        )
                    } else {
                        RiskConfirmSpec(
                            level = RiskLevel.L4,
                            action = "关闭容器存储隔离",
                            consequence = "关闭后整个共享存储会以读写方式重新挂回容器，" +
                                "容器里任何脚本都能改动 /storage/emulated/0 下的文件，" +
                                "包括照片、下载与其它应用的目录。",
                            confirmWord = "容器存储隔离",
                            facts = listOf(
                                "模式将从「仅应用私有工作区」切换为「共享存储（可读写）」",
                                "改完需重启终端会话才生效：挂载参数在会话启动时固定，旧会话仍按老模式运行"
                            )
                        )
                    }
                }
                SettingDivider()
                // 配置备份与分享包（任务书 §2.3.4）。
                // 导出的是脱敏模板：apiKey 一律置空，baseUrl 保留。
                // 分享出去的是「人设 + 推荐工具组合」，不是凭证。
                ActionRow(
                    title = Txt.SET_EXPORT_TITLE,
                    desc = Txt.SET_EXPORT_DESC,
                    action = Txt.SET_ACTION_EXPORT,
                    onClick = exportClick
                )
                SettingDivider()
                ActionRow(
                    title = Txt.SET_IMPORT_TITLE,
                    desc = Txt.SET_IMPORT_DESC,
                    action = Txt.SET_ACTION_IMPORT,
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
                            text = Txt.SET_TESTCHAT_TITLE,
                            color = c.textHigh,
                            fontSize = FontSize.body,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = Txt.SET_TESTCHAT_DESC,
                            color = c.textLow,
                            fontSize = FontSize.caption
                        )
                    }
                    SmallButton(text = Txt.SET_ACTION_TESTCHAT, onClick = onOpenTestChat)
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
                            text = Txt.SET_TERM_TITLE,
                            color = c.textHigh,
                            fontSize = FontSize.body,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = when {
                                termMode == 1 -> Txt.SET_TERM_MODE_INTERNAL
                                termChosen -> Txt.SET_TERM_MODE_SKIPPED
                                else -> Txt.SET_TERM_MODE_UNSET
                            },
                            color = if (termMode == 1) c.textLow else c.warning,
                            fontSize = FontSize.caption
                        )
                    }
                    SmallButton(
                        text = if (termMode == 1) Txt.SET_ACTION_REINSTALL else Txt.SET_ACTION_CONFIG,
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

            SectionHeader(Txt.SET_SECTION_MEMORY)
            SettingGroup {
                ActionRow(
                    title = Txt.TITLE_MEMORY,
                    desc = Txt.SET_MEMORY_ENTRY_DESC,
                    action = Txt.SET_ACTION_MANAGE,
                    onClick = onOpenMemory
                )
            }

            SectionHeader(Txt.SET_SECTION_KEEPALIVE)
            SettingGroup {
                ActionRow(
                    title = Txt.SET_BATTERY_TITLE,
                    desc = Txt.SET_BATTERY_DESC,
                    action = Txt.SET_ACTION_GOTO_SETTINGS,
                    onClick = onRequestBattery
                )
                SettingDivider()
                ActionRow(
                    title = Txt.SET_OVERLAY_TITLE,
                    desc = Txt.SET_OVERLAY_DESC,
                    action = Txt.SET_ACTION_GRANT,
                    onClick = onRequestOverlay
                )
                SettingDivider()
                ActionRow(
                    title = Txt.SET_SHIZUKU,
                    desc = Txt.SET_SHIZUKU_DESC,
                    action = Txt.TOOL_RUN,
                    onClick = onApplyShizuku
                )
            }

            SectionHeader(Txt.SET_SECTION_SECURITY)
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

            SectionHeader(Txt.SET_SECTION_MAINTENANCE)
            SettingGroup {
                ActionRow(
                    title = Txt.SET_RELOAD_TITLE,
                    desc = Txt.SET_RELOAD_DESC,
                    action = Txt.SET_ACTION_RELOAD,
                    onClick = onReloadBots
                )
            }

            Spacer(Modifier.height(Spacing.xl))
        }
    }

    // 容器存储隔离的确认闸门。放在整页渲染完之后，和其它页面的接线方式一致：
    // 开关点击只填 storageRiskSpec，确认后才真正改本地状态与 Config。
    val spec = storageRiskSpec
    if (spec != null) {
        RiskConfirmSheet(
            spec = spec,
            onConfirm = {
                // 这里才是唯一的写入口：先落到 Compose 状态让开关位置跟着变，
                // 再写 SharedPreferences，下次开终端会话时 TerminalEnvironment 会读它决定挂载。
                // 目标值取 storageIsolation 的反面：弹窗期间它不会被别处改动（模态，无其它入口）。
                val next = !storageIsolation
                storageIsolation = next
                Config.storageIsolation = next
                storageRiskSpec = null
            },
            onDismiss = { storageRiskSpec = null }
        )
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
            text = Txt.SET_THEME_TITLE,
            color = c.textHigh,
            fontSize = FontSize.body,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = Txt.SET_THEME_DESC,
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
                !result.ok -> Txt.SET_BUNDLE_FAILED + result.error
                fileName.isEmpty() -> Txt.SET_BUNDLE_IMPORTED
                else -> String.format(Txt.SET_BUNDLE_EXPORTED_FMT, fileName)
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
        ?: throw IOException(Txt.SET_READ_URI_FAILED)
    return input.use { ins ->
        ins.bufferedReader().readText()
    }
}