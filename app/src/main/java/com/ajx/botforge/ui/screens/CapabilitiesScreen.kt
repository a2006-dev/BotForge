package com.ajx.botforge.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.ajx.botforge.ai.tool.BuiltinTools
import com.ajx.botforge.ai.tool.PackageRegistry
import com.ajx.botforge.ai.tool.ToolPermission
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun CapabilitiesScreen(
    onBack: () -> Unit,
    onOpenExtensions: () -> Unit = {},
    onOpenToolPackages: () -> Unit = {},
    onOpenTools: () -> Unit = {},
    onOpenAuditLog: () -> Unit = {},
    onOpenMemory: () -> Unit = {},
    onOpenTestChat: () -> Unit = {}
) {
    val c = botColors
    var loading by remember { mutableStateOf(true) }
    var groups by remember { mutableStateOf<List<CapGroup>>(emptyList()) }
    var tick by remember { mutableIntStateOf(0) }

    LaunchedEffect(tick) {
        loading = true
        groups = withContext(Dispatchers.IO) { loadCapabilities() }
        loading = false
    }

    val enabledPkgCount = groups.count { it.enabled }
    val toolCount = groups.sumOf { it.tools.size }
    val askCount = groups.sumOf { group -> group.tools.count { it.permission == ToolPermission.ASK } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg0)
    ) {
        PageTopBar(
            title = Txt.TITLE_CAPABILITIES,
            subtitle = Txt.CAP_SUBTITLE,
            onBack = onBack,
            actions = {
                SmallButton(text = Txt.REFRESH, onClick = { tick++ })
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md)
        ) {
            Spacer(Modifier.height(Spacing.md))

            SectionHeader(text = Txt.CAP_ENTRY_SECTION)
            RowGroup {
                ListRow(
                    title = Txt.EXT_TITLE,
                    subtitle = Txt.CAP_ENTRY_EXTENSIONS_DESC,
                    trailing = {
                        SmallButton(text = Txt.SET_ACTION_MANAGE, onClick = onOpenExtensions)
                    },
                    onClick = onOpenExtensions
                )
                RowDivider()
                ListRow(
                    title = Txt.LINK_TOOLS,
                    subtitle = Txt.CAP_ENTRY_TOOLPKG_DESC,
                    trailing = {
                        SmallButton(text = Txt.SET_ACTION_MANAGE, onClick = onOpenToolPackages)
                    },
                    onClick = onOpenToolPackages
                )
                RowDivider()
                ListRow(
                    title = Txt.LINK_TOOLS,
                    subtitle = Txt.CAP_ENTRY_TOOLRUN_DESC,
                    trailing = {
                        SmallButton(text = Txt.CAP_ENTRY_TOOLRUN_ACTION, onClick = onOpenTools)
                    },
                    onClick = onOpenTools
                )
                RowDivider()
                ListRow(
                    title = Txt.TITLE_AUDIT,
                    subtitle = Txt.CAP_ENTRY_AUDIT_DESC,
                    trailing = {
                        SmallButton(text = Txt.AUDIT_ENTRY_ACTION, onClick = onOpenAuditLog)
                    },
                    onClick = onOpenAuditLog
                )
                RowDivider()
                ListRow(
                    title = Txt.TITLE_MEMORY,
                    subtitle = Txt.CAP_ENTRY_MEMORY_DESC,
                    trailing = {
                        SmallButton(text = Txt.SET_ACTION_MANAGE, onClick = onOpenMemory)
                    },
                    onClick = onOpenMemory
                )
                RowDivider()
                ListRow(
                    title = Txt.SET_TESTCHAT_TITLE,
                    subtitle = Txt.CAP_ENTRY_TESTCHAT_DESC,
                    trailing = {
                        SmallButton(text = Txt.SET_ACTION_TESTCHAT, onClick = onOpenTestChat)
                    },
                    onClick = onOpenTestChat
                )
            }
            Spacer(Modifier.height(Spacing.md))

            if (loading) {
                LoadingState(message = Txt.LOADING)
            } else if (groups.isEmpty()) {
                EmptyState(
                    title = Txt.CAP_EMPTY_TITLE,
                    description = Txt.CAP_EMPTY_DESC,
                    icon = "◎"
                )
            } else {
                AppCard {
                    Text(
                        text = String.format(
                            Locale.US,
                            Txt.CAP_OVERVIEW_FMT,
                            enabledPkgCount,
                            toolCount,
                            askCount
                        ),
                        color = c.textHigh,
                        fontSize = FontSize.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = Txt.CAP_OVERVIEW_SUB,
                        color = c.textLow,
                        fontSize = FontSize.caption,
                        lineHeight = LineHeight.normal
                    )
                }

                Spacer(Modifier.height(Spacing.sm))

                for (group in groups) {
                    CapabilityGroupBlock(group = group)
                }

                Spacer(Modifier.height(Spacing.sm))
                Text(
                    text = Txt.CAP_ASK_NOTE,
                    color = c.textLow,
                    fontSize = FontSize.caption,
                    lineHeight = LineHeight.normal
                )
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    text = Txt.CAP_READONLY_NOTE,
                    color = c.textLow,
                    fontSize = FontSize.caption,
                    lineHeight = LineHeight.normal
                )
                Spacer(Modifier.height(Spacing.xxl))
            }
        }
    }
}

@Composable
private fun CapabilityGroupBlock(group: CapGroup) {
    SectionHeader(group.name)
    RowGroup {
        PackageFactRow(group)
        if (group.tools.isNotEmpty()) {
            RowDivider()
            for (index in group.tools.indices) {
                if (index > 0) RowDivider()
                ToolRow(group.tools[index])
            }
        }
        val note = groupFooterNote(group)
        if (note != null) {
            RowDivider()
            GroupNote(note)
        }
    }
    Spacer(Modifier.height(Spacing.md))
}

@Composable
private fun PackageFactRow(group: CapGroup) {
    val c = botColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = group.description,
                color = c.textMid,
                fontSize = FontSize.small,
                lineHeight = LineHeight.normal
            )
            if (group.locked) {
                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    text = Txt.CAP_LOCKED,
                    color = c.textLow,
                    fontSize = FontSize.caption
                )
            }
        }
        Spacer(Modifier.width(Spacing.md))
        Column(horizontalAlignment = Alignment.End) {
            StatusBadge(
                text = if (group.enabled) Txt.ENABLED else Txt.DISABLED,
                tone = if (group.enabled) StatusTone.Success else StatusTone.Neutral
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = String.format(Locale.US, Txt.CAP_TOOL_COUNT_FMT, group.tools.size),
                color = c.textLow,
                fontSize = FontSize.caption
            )
        }
    }
}

@Composable
private fun ToolRow(tool: CapTool) {
    val label = when (tool.permission) {
        ToolPermission.ALLOW -> Txt.CAP_PERM_ALLOW
        ToolPermission.ASK -> Txt.CAP_PERM_ASK
        ToolPermission.DENY -> Txt.CAP_PERM_DENY
    }
    val tone = when (tool.permission) {
        ToolPermission.ALLOW -> StatusTone.Success
        ToolPermission.ASK -> StatusTone.Warning
        ToolPermission.DENY -> StatusTone.Danger
    }
    ListRow(
        title = tool.name,
        subtitle = tool.note,
        trailing = { StatusBadge(text = label, tone = tone) }
    )
}

@Composable
private fun GroupNote(text: String) {
    val c = botColors
    Text(
        text = text,
        color = c.textLow,
        fontSize = FontSize.caption,
        lineHeight = LineHeight.normal,
        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)
    )
}

private fun groupFooterNote(group: CapGroup): String? {
    if (!group.enabled) {
        return String.format(Locale.US, Txt.CAP_PKG_OFF_NOTE_FMT, group.tools.size)
    }
    val denied = group.tools.count { it.permission == ToolPermission.DENY }
    return if (denied > 0) String.format(Locale.US, Txt.CAP_DENY_NOTE_FMT, denied) else null
}

private fun loadCapabilities(): List<CapGroup> {
    BuiltinTools.ensureRegistered()

    return PackageRegistry.all().map { pkg ->
        val enabled = PackageRegistry.isEnabled(pkg)
        CapGroup(
            id = pkg.id,
            name = pkg.displayName,
            description = pkg.description,
            enabled = enabled,
            locked = pkg.id in PackageRegistry.ALWAYS_ON,
            tools = pkg.defs.map { def ->
                CapTool(
                    name = def.tool.name,
                    note = def.note.takeIf { it.isNotBlank() } ?: def.tool.description,
                    permission = PackageRegistry.permissionOf(pkg, def)
                )
            }
        )
    }
}

private data class CapGroup(
    val id: String,
    val name: String,
    val description: String,
    val enabled: Boolean,
    val locked: Boolean,
    val tools: List<CapTool>
)

private data class CapTool(
    val name: String,
    val note: String,
    val permission: ToolPermission
)
