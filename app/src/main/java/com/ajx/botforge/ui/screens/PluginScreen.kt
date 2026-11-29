package com.ajx.botforge.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.ajx.botforge.plugin.BfpackImporter
import com.ajx.botforge.plugin.PluginManifest
import com.ajx.botforge.plugin.PluginRegistry
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.PackageImportSheet
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.RiskConfirmSheet
import com.ajx.botforge.ui.components.RiskConfirmSpec
import com.ajx.botforge.ui.components.RiskLevel
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.components.SnackBar
import com.ajx.botforge.ui.components.StatusBadge
import com.ajx.botforge.ui.components.StatusTone
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale

@Composable
fun PluginScreen(
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit = {}
) {
    val c = botColors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var plugins by remember { mutableStateOf<List<PluginManifest>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var previewing by remember { mutableStateOf<BfpackImporter.Preview?>(null) }
    var pending by remember { mutableStateOf<PendingImport?>(null) }
    var riskSpec by remember { mutableStateOf<RiskConfirmSpec?>(null) }
    var deleting by remember { mutableStateOf<PluginManifest?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Pair<String, StatusTone>?>(null) }

    LaunchedEffect(Unit) {
        plugins = try {
            PluginRegistry.all()
        } catch (e: Exception) {
            emptyList()
        }
        loaded = true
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
                    copyError = Txt.SET_IMPORT_READ_FAILED + (e.message ?: e.javaClass.simpleName)
                    null
                }

                if (pack == null) {
                    busy = false
                    notice = (copyError ?: Txt.READ_FAILED) to StatusTone.Danger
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
                    pending = PendingImport(pack, preview.id)
                    previewing = preview
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(c.bg1)) {
        PageTopBar(
            title = Txt.TITLE_PLUGINS,
            subtitle = if (loaded) String.format(Txt.PLUGIN_LOADED_FMT, plugins.size) else null,
            onBack = onBack,
            actions = {
                SmallButton(
                    text = if (busy) Txt.LOADING else Txt.PLUGIN_IMPORT,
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

        val shown = notice
        if (shown != null) {
            SnackBar(
                message = shown.first,
                tone = shown.second,
                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)
            )
        }

        if (loaded && plugins.isEmpty()) {
            EmptyState(
                title = Txt.PLUGIN_EMPTY_TITLE,
                description = Txt.PLUGIN_EMPTY_DESC,
                icon = "⚙",
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(
                    horizontal = Spacing.md,
                    vertical = Spacing.sm
                )
            ) {
                items(plugins, key = { it.id }) { p ->
                    PluginCard(
                        p = p,
                        onOpen = { onOpenDetail(p.id) },
                        onDelete = {
                            notice = null
                            deleting = p
                        }
                    )
                    Spacer(Modifier.height(Spacing.sm))
                }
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
                                val fresh = withContext(Dispatchers.IO) {
                                    runCatching { PluginRegistry.reload() }
                                    runCatching { PluginRegistry.all() }.getOrDefault(emptyList())
                                }
                                plugins = fresh
                                loaded = true
                                notice = ("已安装 " + ready.expectedId + "。") to StatusTone.Success
                            } else {
                                notice = reason to StatusTone.Danger
                            }
                        } finally {
                            runCatching { ready.pack.delete() }
                            busy = false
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

    val target = deleting
    if (target != null) {
        RiskConfirmSheet(
            spec = deleteSpec(target),
            onConfirm = {
                deleting = null
                scope.launch {
                    val root = PluginRegistry.rootDir()
                    if (root == null) {
                        notice = Txt.EXT_DETAIL_UNINSTALL_NO_DIR to StatusTone.Danger
                        return@launch
                    }
                    val err = withContext(Dispatchers.IO) { deletePlugin(root, target) }
                    if (err == null) {
                        plugins = PluginRegistry.all()
                        notice = String.format(Locale.US, Txt.PLUGIN_DELETED_FMT, target.name) to StatusTone.Success
                    } else {
                        notice = String.format(Locale.US, Txt.PLUGIN_DELETE_FAILED_FMT, err) to StatusTone.Danger
                    }
                }
            },
            onDismiss = { deleting = null }
        )
    }
}

private data class PendingImport(val pack: File, val expectedId: String)

private fun deleteSpec(p: PluginManifest): RiskConfirmSpec {
    val facts = ArrayList<String>()
    facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_DIR_FMT, p.dir.absolutePath))
    facts.add(String.format(Locale.US, Txt.EXT_DETAIL_FACT_CMD_COUNT_FMT, p.commands.size))
    return RiskConfirmSpec(
        level = RiskLevel.L3,
        action = Txt.PLUGIN_DELETE_TITLE,
        consequence = String.format(Locale.US, Txt.PLUGIN_DELETE_CONFIRM_FMT, p.name, p.id),
        confirmWord = p.id,
        facts = facts
    )
}

private fun deletePlugin(root: File, p: PluginManifest): String? {
    val parent = p.dir.parentFile
    val err = if (parent != null) {
        BfpackImporter.uninstall(parent, p.dir.name)
    } else {
        BfpackImporter.uninstall(root, p.id)
    }
    if (err == null) {
        PluginRegistry.reload()
    }
    return err
}

private fun copyPackToCache(context: Context, uri: Uri): File {
    val target = File(context.cacheDir, "import_" + System.currentTimeMillis() + ".bfpack")
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IOException(Txt.SET_READ_URI_FAILED)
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
private fun PluginCard(
    p: PluginManifest,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val c = botColors
    val compatible = p.api == PluginManifest.CURRENT_API
    val shape = RoundedCornerShape(Radius.md)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.bg2)
            .border(Sizes.hairline, c.line, shape)
            .clickable { onOpen() }
            .padding(Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = p.name,
                    color = botColors.textHigh,
                    fontSize = FontSize.body,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = p.id,
                    color = botColors.textLow,
                    fontSize = FontSize.caption
                )
            }
            StatusBadge(
                text = if (compatible) "v${p.version}" else Txt.PLUGIN_API_INCOMPATIBLE,
                tone = if (compatible) StatusTone.Success else StatusTone.Warning
            )
        }

        if (p.description.isNotBlank()) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = p.description,
                color = botColors.textMid,
                fontSize = FontSize.caption
            )
        }

        Spacer(Modifier.height(Spacing.sm))
        Row {
            Text(text = "API ", color = botColors.textLow, fontSize = FontSize.caption)
            Text(
                text = p.api.toString(),
                color = if (compatible) botColors.textMid else botColors.textHigh,
                fontSize = FontSize.caption
            )
            if (p.author.isNotBlank()) {
                Text(text = "   " + Txt.PLUGIN_AUTHOR + " ", color = botColors.textLow, fontSize = FontSize.caption)
                Text(text = p.author, color = botColors.textMid, fontSize = FontSize.caption)
            }
        }

        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = String.format(Txt.PLUGIN_CMD_FMT, p.commands.size),
            color = botColors.textLow,
            fontSize = FontSize.caption
        )
        Spacer(Modifier.height(Spacing.xxs))
        p.commands.forEach { c ->
            Row(modifier = Modifier.padding(vertical = Spacing.xxs)) {
                Text(
                    text = "/" + c.command,
                    color = botColors.textHigh,
                    fontSize = FontSize.caption
                )
                Text(
                    text = "  " + c.description.ifBlank { c.usage },
                    color = botColors.textLow,
                    fontSize = FontSize.caption
                )
                if (c.scope.contains("group")) {
                    Text(text = "  群", color = botColors.textMid, fontSize = FontSize.caption)
                }
            }
        }

        Spacer(Modifier.height(Spacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SmallButton(text = Txt.PLUGIN_DELETE, onClick = onDelete)
        }
    }
}