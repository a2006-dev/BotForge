package com.ajx.botforge.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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

@Composable
fun ExtensionHubScreen(
    onBack: () -> Unit,
    onOpenToolPackages: () -> Unit,
    onOpenDetail: (String) -> Unit = {},
    onOpenMarket: () -> Unit = {}
) {
    val c = botColors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var loading by remember { mutableStateOf(true) }
    var snapshot by remember { mutableStateOf(HubSnapshot.EMPTY) }

    var reloadTick by remember { mutableIntStateOf(0) }

    var previewing by remember { mutableStateOf<BfpackImporter.Preview?>(null) }
    var pending by remember { mutableStateOf<HubPendingImport?>(null) }
    var riskSpec by remember { mutableStateOf<RiskConfirmSpec?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Pair<String, StatusTone>?>(null) }

    LaunchedEffect(reloadTick) {
        if (reloadTick == 0) loading = true
        snapshot = withContext(Dispatchers.IO) { loadHub() }
        loading = false
    }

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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SmallButton(
                        text = Txt.MARKET_ENTRY,
                        onClick = onOpenMarket
                    )
                    Spacer(Modifier.width(Spacing.xs))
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
                    onToggleEnabled = { pkgId, on ->
                        snapshot = snapshot.copy(
                            plugins = snapshot.plugins.map {
                                if (it.id == pkgId) it.copy(enabled = on) else it
                            }
                        )
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                PluginRegistry.setEnabled(pkgId, on)
                            }
                            reloadTick++
                        }
                    },
                    onOpenDetail = onOpenDetail
                )

                PackageSection(
                    packages = snapshot.packages,
                    onManage = onOpenToolPackages,
                    onToggleEnabled = { pkgId, on ->
                        snapshot = snapshot.copy(
                            packages = snapshot.packages.map {
                                if (it.id == pkgId) it.copy(enabled = on) else it
                            }
                        )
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
                                withContext(Dispatchers.IO) {
                                    runCatching { PluginRegistry.reload() }
                                }
                                notice = ("已安装 " + ready.expectedId + "。") to StatusTone.Success
                            } else {
                                notice = reason to StatusTone.Danger
                            }
                        } finally {
                            runCatching { ready.pack.delete() }
                            busy = false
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

private data class HubPendingImport(val pack: File, val expectedId: String)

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

private fun joinAsSlash(list: List<String>): String =
    list.joinToString("、") { "/" + it }

private fun formatBytes(bytes: Long): String {
    if (bytes >= 1024L * 1024L) {
        return String.format(Locale.US, "%.1f MB", bytes.toDouble() / (1024.0 * 1024.0))
    }
    if (bytes >= 1024L) {
        return (bytes / 1024L).toString() + " KB"
    }
    return bytes.toString() + " B"
}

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

@Composable
private fun PluginSection(
    plugins: List<HubPlugin>,
    onToggleEnabled: (String, Boolean) -> Unit,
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
            for (index in plugins.indices) {
                if (index > 0) RowDivider()
                val plugin = plugins[index]
                PluginRow(
                    plugin = plugin,
                    onToggleEnabled = onToggleEnabled,
                    onClick = { onOpenDetail(plugin.id) }
                )
            }
        }
    }
}

@Composable
private fun PluginRow(
    plugin: HubPlugin,
    onToggleEnabled: (String, Boolean) -> Unit,
    onClick: () -> Unit
) {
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
                Box(
                    modifier = Modifier
                        .toggleable(
                            value = plugin.enabled,
                            role = Role.Switch,
                            onValueChange = { on -> onToggleEnabled(plugin.id, on) }
                        )
                        .padding(Spacing.xxs)
                ) {
                    TrackSwitch(checked = plugin.enabled)
                }
            }
        }
    )
}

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
                    Text(
                        text = "锁定",
                        color = c.textMid,
                        fontSize = FontSize.caption
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .toggleable(
                                value = pkg.enabled,
                                role = Role.Switch,
                                onValueChange = { on -> onToggleEnabled(pkg.id, on) }
                            )
                            .padding(Spacing.xxs)
                    ) {
                        TrackSwitch(checked = pkg.enabled)
                    }
                }
            }
        }
    )
}

@Composable
private fun TrackSwitch(checked: Boolean) {
    val c = botColors
    Box(
        modifier = Modifier
            .size(width = 44.dp, height = 26.dp)
            .semantics {
                stateDescription = if (checked) Txt.SWITCH_STATE_ON else Txt.SWITCH_STATE_OFF
            }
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

private fun loadHub(): HubSnapshot {
    BuiltinTools.ensureRegistered()

    val plugins = ArrayList<HubPlugin>()
    for (manifest in PluginRegistry.all()) {
        var highRisk = 0
        for (raw in manifest.permissions) {
            val tag = PermissionTag.parse(raw)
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
                highRisk = highRisk,
                enabled = PluginRegistry.enabled(manifest.id)
            )
        )
    }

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
                highRisk = highRisk,
                enabled = PluginRegistry.enabled(spec.id)
            )
        )
    }

    val packages = PackageRegistry.all().map { pkg ->
        HubPackage(
            id = pkg.id,
            displayName = pkg.displayName,
            toolCount = pkg.defs.size,
            builtin = pkg.builtin,
            enabled = PackageRegistry.isEnabled(pkg),
            locked = pkg.id in PackageRegistry.ALWAYS_ON
        )
    }

    return HubSnapshot(plugins = plugins, packages = packages)
}

private data class HubPlugin(
    val id: String,
    val name: String,
    val version: String,
    val commandCount: Int,
    val uiActionCount: Int,
    val permissions: Int,
    val highRisk: Int,
    val enabled: Boolean = true
)

private data class HubPackage(
    val id: String,
    val displayName: String,
    val toolCount: Int,
    val builtin: Boolean,
    val enabled: Boolean,
    val locked: Boolean
)

private data class HubSnapshot(
    val plugins: List<HubPlugin>,
    val packages: List<HubPackage>
) {
    companion object {
        val EMPTY = HubSnapshot(emptyList(), emptyList())
    }
}
