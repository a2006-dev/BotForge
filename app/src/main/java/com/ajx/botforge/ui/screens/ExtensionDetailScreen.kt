package com.ajx.botforge.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.ajx.botforge.plugin.PluginRegistry
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.InfoRow
import com.ajx.botforge.ui.components.LoadingState
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.RowDivider
import com.ajx.botforge.ui.components.RowGroup
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.StatusBadge
import com.ajx.botforge.ui.components.StatusTone
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import java.util.Locale
import kotlinx.coroutines.Dispatchers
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

    // 只在 pluginId 变化时重读一次。不做跨页同步：用户改完文件回来时
    // 重新进本页即可拿到最新事实。
    LaunchedEffect(pluginId) {
        loading = true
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

            if (loading) {
                // 首帧一定在读插件目录，先给加载态，避免闪一个「插件不存在」再跳成详情。
                LoadingState(message = "正在读取插件清单…")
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

                Spacer(Modifier.height(Spacing.xxl))
            }
        }
    }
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
        // 用 for 而不是 forEach：循环体里直接调 Composable。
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

    return ExtDetail(
        id = manifest.id,
        name = manifest.name,
        version = manifest.version,
        api = manifest.api,
        author = manifest.author,
        description = manifest.description,
        dirPath = manifest.dir.absolutePath,
        commands = commands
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

/** 一个扩展的显示快照。 */
private data class ExtDetail(
    val id: String,
    val name: String,
    val version: String,
    val api: Int,
    val author: String,
    val description: String,
    val dirPath: String,
    val commands: List<ExtCommand>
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
// TXT_NEEDED_END