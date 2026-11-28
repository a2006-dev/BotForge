package com.ajx.botforge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.text.font.FontWeight
import com.ajx.botforge.ai.tool.BuiltinTools
import com.ajx.botforge.ai.tool.PackageRegistry
import com.ajx.botforge.plugin.PluginRegistry
import com.ajx.botforge.ui.components.AppCard
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.ListRow
import com.ajx.botforge.ui.components.LoadingState
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.RowDivider
import com.ajx.botforge.ui.components.RowGroup
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.components.StatusBadge
import com.ajx.botforge.ui.components.StatusTone
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 扩展中心（只读总览 + 两个管理页入口）。
 *
 * 这一页只回答一件事：「这台机器人身上挂了哪些扩展」。
 *
 * 两条扩展通道必须分开陈述，因为风险模型完全不同：
 *  1. 插件（[PluginRegistry]）—— 用户自己写的脚本，靠聊天指令 `/xxx` 触发，
 *     跑在 App 内置 Linux 里。前提是用户主动下命令。
 *  2. 工具包（[PackageRegistry]）—— 交给模型直接调用的函数，按
 *     ALLOW / ASK / DENY 分档管控。模型可以自己决定调用。
 *
 * 本页没有任何开关：改插件在文件系统里，开关包与逐工具改权限在工具包管理页。
 * 只看不动，才能让「看一眼现在挂什么」这个动作零误触风险。
 *
 * 数据全部来自只读 API（[BuiltinTools.ensureRegistered]、[PluginRegistry.all]、
 * [PackageRegistry.all]、[PackageRegistry.isEnabled]），背后是插件目录读盘与
 * SharedPreferences 读盘，所以整段读取放在 IO 线程，主线程只接一份纯数据快照。
 */
@Composable
fun ExtensionHubScreen(
    onBack: () -> Unit,
    onOpenPlugin: () -> Unit,
    onOpenToolPackages: () -> Unit
) {
    val c = botColors
    var loading by remember { mutableStateOf(true) }
    var snapshot by remember { mutableStateOf(HubSnapshot.EMPTY) }

    // 进入页面读一次。不监听插件目录、不做跨页同步：
    // 用户在管理页改完回来时重建本页即可拿到最新事实。
    LaunchedEffect(Unit) {
        loading = true
        snapshot = withContext(Dispatchers.IO) { loadHub() }
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg0)
    ) {
        PageTopBar(
            title = "扩展中心",
            subtitle = "插件与工具包",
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
                // 首帧一定在读插件目录，先给加载态：否则会先闪一个空态再跳成列表。
                LoadingState(message = "加载中")
            } else if (snapshot.plugins.isEmpty() && snapshot.packages.isEmpty()) {
                EmptyState(
                    title = "还没有任何扩展",
                    description = "插件目录里没有 plugin.json，工具包注册表也是空的。放一个插件进去，或重进一次设置页让内置工具包重新注册。",
                    icon = "◎"
                )
            } else {
                HubOverviewCard(snapshot = snapshot)

                PluginSection(plugins = snapshot.plugins, onManage = onOpenPlugin)

                PackageSection(packages = snapshot.packages, onManage = onOpenToolPackages)

                Spacer(Modifier.height(Spacing.xxl))
            }
        }
    }
}

/** 概览卡：一行说清三条渠道各有多少东西。 */
@Composable
private fun HubOverviewCard(snapshot: HubSnapshot) {
    val c = botColors
    val toolTotal = snapshot.packages.sumOf { it.toolCount }

    AppCard {
        Text(
            text = "插件 ${snapshot.plugins.size} 个 · 工具包 ${snapshot.packages.size} 个 · 共 $toolTotal 个工具",
            color = c.textHigh,
            fontSize = FontSize.bodyLarge,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = "插件靠聊天指令触发；工具包由模型直接调用。两者互不包含。",
            color = c.textLow,
            fontSize = FontSize.caption,
            lineHeight = LineHeight.normal
        )
    }
}

/** 区块一：插件。 */
@Composable
private fun PluginSection(plugins: List<HubPlugin>, onManage: () -> Unit) {
    val c = botColors

    SectionHeader(text = "插件")
    Text(
        text = "你自己写的脚本，靠聊天指令触发，跑在内置 Linux 里",
        modifier = Modifier.padding(horizontal = Spacing.xs),
        color = c.textMid,
        fontSize = FontSize.small,
        lineHeight = LineHeight.normal
    )
    Spacer(Modifier.height(Spacing.sm))

    if (plugins.isEmpty()) {
        EmptyState(
            title = "没有插件",
            description = "插件目录里没有可用的 plugin.json。",
            icon = "○"
        )
    } else {
        RowGroup {
            // 用 for 而不是 forEach：循环体里直接调 Composable。
            for (index in plugins.indices) {
                if (index > 0) RowDivider()
                PluginRow(plugin = plugins[index])
            }
        }
    }

    Spacer(Modifier.height(Spacing.md))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
    ) {
        SmallButton(text = "管理插件", onClick = onManage)
    }
}

/** 单个插件一行：名字 + （版本 · 指令数）。 */
@Composable
private fun PluginRow(plugin: HubPlugin) {
    ListRow(
        title = plugin.name,
        subtitle = "v${plugin.version} · ${plugin.commandCount} 条指令"
    )
}

/** 区块二：工具包。 */
@Composable
private fun PackageSection(packages: List<HubPackage>, onManage: () -> Unit) {
    val c = botColors

    SectionHeader(text = "工具包")
    Text(
        text = "给 AI 模型直接调用的工具，按 ALLOW/ASK/DENY 分档管控",
        modifier = Modifier.padding(horizontal = Spacing.xs),
        color = c.textMid,
        fontSize = FontSize.small,
        lineHeight = LineHeight.normal
    )
    Spacer(Modifier.height(Spacing.sm))

    if (packages.isEmpty()) {
        EmptyState(
            title = "没有工具包",
            description = "工具包注册表是空的，模型目前没有任何可调用的工具。",
            icon = "○"
        )
    } else {
        RowGroup {
            for (index in packages.indices) {
                if (index > 0) RowDivider()
                PackageRow(pkg = packages[index])
            }
        }
    }

    Spacer(Modifier.height(Spacing.md))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
    ) {
        SmallButton(text = "管理工具包", onClick = onManage)
    }
}

/**
 * 单个工具包一行：名字 + 工具数 + 启用状态。
 *
 * 「内置」用 Info 而非 Success：它是来源标记，不是一种好状态。
 */
@Composable
private fun PackageRow(pkg: HubPackage) {
    ListRow(
        title = pkg.displayName,
        subtitle = "${pkg.toolCount} 个工具",
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (pkg.builtin) {
                    StatusBadge(text = "内置", tone = StatusTone.Info)
                    Spacer(Modifier.width(Spacing.xs))
                }
                StatusBadge(
                    text = if (pkg.enabled) "已启用" else "已停用",
                    tone = if (pkg.enabled) StatusTone.Success else StatusTone.Neutral
                )
            }
        }
    )
}

/**
 * 读一次扩展快照。**必须在 IO 线程调用**：内部读插件目录与 SharedPreferences。
 *
 * 先 ensureRegistered 再读注册表：正常流程 App.onCreate 已经注册过，
 * 这一步只覆盖「清数据后直接进本页」，否则注册表为空会误报「没有工具包」。
 */
private fun loadHub(): HubSnapshot {
    BuiltinTools.ensureRegistered()

    val plugins = PluginRegistry.all().map { manifest ->
        HubPlugin(
            id = manifest.id,
            name = manifest.name,
            version = manifest.version,
            commandCount = manifest.commands.size
        )
    }

    val packages = PackageRegistry.all().map { pkg ->
        HubPackage(
            id = pkg.id,
            displayName = pkg.displayName,
            toolCount = pkg.defs.size,
            builtin = pkg.builtin,
            // ALWAYS_ON 里的包恒为启用（isEnabled 内部已处理），无需额外判断。
            enabled = PackageRegistry.isEnabled(pkg)
        )
    }

    return HubSnapshot(plugins = plugins, packages = packages)
}

/** 一个插件的显示快照。 */
private data class HubPlugin(
    val id: String,
    val name: String,
    val version: String,
    val commandCount: Int
)

/** 一个工具包的显示快照。 */
private data class HubPackage(
    val id: String,
    val displayName: String,
    val toolCount: Int,
    val builtin: Boolean,
    val enabled: Boolean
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

// TXT_NEEDED_BEGIN
// EXT_TITLE = "扩展中心"
// EXT_SUBTITLE = "插件与工具包"
// EXT_LOADING = "加载中"
// EXT_EMPTY_TITLE = "还没有任何扩展"
// EXT_EMPTY_DESC = "插件目录里没有 plugin.json，工具包注册表也是空的。放一个插件进去，或重进一次设置页让内置工具包重新注册。"
// EXT_EMPTY_ICON = "◎"
// EXT_OVERVIEW_FMT = "插件 %1$d 个 · 工具包 %2$d 个 · 共 %3$d 个工具"
// EXT_OVERVIEW_SUB = "插件靠聊天指令触发；工具包由模型直接调用。两者互不包含。"
// EXT_SECTION_PLUGIN = "插件"
// EXT_PLUGIN_DESC = "你自己写的脚本，靠聊天指令触发，跑在内置 Linux 里"
// EXT_PLUGIN_EMPTY_TITLE = "没有插件"
// EXT_PLUGIN_EMPTY_DESC = "插件目录里没有可用的 plugin.json。"
// EXT_SECTION_ICON = "○"
// EXT_PLUGIN_ROW_FMT = "v%1$s · %2$d 条指令"
// EXT_MANAGE_PLUGIN = "管理插件"
// EXT_SECTION_PACKAGE = "工具包"
// EXT_PACKAGE_DESC = "给 AI 模型直接调用的工具，按 ALLOW/ASK/DENY 分档管控"
// EXT_PACKAGE_EMPTY_TITLE = "没有工具包"
// EXT_PACKAGE_EMPTY_DESC = "工具包注册表是空的，模型目前没有任何可调用的工具。"
// EXT_PACKAGE_ROW_FMT = "%1$d 个工具"
// EXT_BADGE_BUILTIN = "内置"
// EXT_ENABLED = "已启用"
// EXT_DISABLED = "已停用"
// EXT_MANAGE_PACKAGE = "管理工具包"
// TXT_NEEDED_END
