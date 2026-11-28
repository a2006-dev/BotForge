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
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import java.util.Locale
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
            title = Txt.EXT_TITLE,
            subtitle = Txt.EXT_SUBTITLE,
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
                LoadingState(message = Txt.EXT_LOADING)
            } else if (snapshot.plugins.isEmpty() && snapshot.packages.isEmpty()) {
                EmptyState(
                    title = Txt.EXT_EMPTY_TITLE,
                    description = Txt.EXT_EMPTY_DESC,
                    icon = Txt.EXT_EMPTY_ICON
                )
            } else {
                HubOverviewCard(snapshot = snapshot)

                PluginSection(
                    plugins = snapshot.plugins,
                    onManage = onOpenPlugin,
                    onOpenDetail = onOpenDetail
                )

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
            // 用 for 而不是 forEach：循环体里直接调 Composable。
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

/** 单个插件一行：名字 + （版本 · 指令数）。 */
@Composable
private fun PluginRow(plugin: HubPlugin, onClick: () -> Unit) {
    ListRow(
        title = plugin.name,
        subtitle = String.format(Locale.US, Txt.EXT_PLUGIN_ROW_FMT, plugin.version, plugin.commandCount),
        onClick = onClick
    )
}

/** 区块二：工具包。 */
@Composable
private fun PackageSection(packages: List<HubPackage>, onManage: () -> Unit) {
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
                PackageRow(pkg = packages[index])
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
 * 单个工具包一行：名字 + 工具数 + 启用状态。
 *
 * 「内置」用 Info 而非 Success：它是来源标记，不是一种好状态。
 */
@Composable
private fun PackageRow(pkg: HubPackage) {
    ListRow(
        title = pkg.displayName,
        subtitle = String.format(Locale.US, Txt.EXT_PACKAGE_ROW_FMT, pkg.toolCount),
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (pkg.builtin) {
                    StatusBadge(text = Txt.EXT_BADGE_BUILTIN, tone = StatusTone.Info)
                    Spacer(Modifier.width(Spacing.xs))
                }
                StatusBadge(
                    text = if (pkg.enabled) Txt.EXT_ENABLED else Txt.EXT_DISABLED,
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