package com.ajx.botforge.ui.screens

import com.ajx.botforge.ui.text.Txt

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.GroupRegistry
import com.ajx.botforge.ui.components.BotDialog
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.FormField
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.PrimaryButton
import com.ajx.botforge.ui.components.RiskConfirmSheet
import com.ajx.botforge.ui.components.RiskConfirmSpec
import com.ajx.botforge.ui.components.RiskLevel
import com.ajx.botforge.ui.components.RowDivider
import com.ajx.botforge.ui.components.RowGroup
import com.ajx.botforge.ui.components.SecondaryButton
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.components.StatusBadge
import com.ajx.botforge.ui.components.StatusTone
import com.ajx.botforge.ui.data.BotForgeRepository
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 群配置页
 *
 * 业务事实：群以 groupOpenId 为唯一键（旧版 GroupListActivity 的编辑逻辑就是
 * 按 openId indexOfFirst 后 copy 替换），因此这里沿用同一套规则。
 *
 * 页面顶部额外挂一个「已发现的群」区块，数据来自 GroupRegistry 的被动观察记录：
 * 官方没有「列出全部群」接口，只能靠群消息事件把 group_openid 攒下来。
 */
@Composable
fun GroupListScreen(
    botId: String,
    onBack: () -> Unit
) {
    val c = botColors
    val repo = remember { BotForgeRepository() }
    val scope = rememberCoroutineScope()

    var bot by remember { mutableStateOf<Config.Bot?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Config.GroupCfg?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Config.GroupCfg?>(null) }
    var seen by remember { mutableStateOf<List<GroupRegistry.SeenGroup>>(emptyList()) }
    var showClearSeen by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            try {
                bot = repo.findBot(botId)
                error = null
            } catch (e: Exception) {
                error = e.message ?: Txt.READ_FAILED
            }
        }
    }

    // 把一个观察到的群写进用户配置：默认启用、需要 @、冷却用 GroupCfg 默认值。
    fun enableSeenGroup(g: GroupRegistry.SeenGroup) {
        scope.launch {
            try {
                val gs = repo.findBot(botId)?.groups.orEmpty().toMutableList()
                // 连点保护：写入前再按唯一键查一次
                if (gs.none { it.groupOpenId == g.groupOpenId }) {
                    gs.add(
                        Config.GroupCfg(
                            groupOpenId = g.groupOpenId,
                            note = "",
                            enabled = true,
                            requireAt = true
                        )
                    )
                    repo.saveGroups(botId, gs)
                }
                reload()
            } catch (e: Exception) {
                error = e.message ?: Txt.SAVE_FAILED
            }
        }
    }

    LaunchedEffect(botId) {
        reload()
        seen = withContext(Dispatchers.IO) { GroupRegistry.groupsOf(botId) }
    }

    Column(modifier = Modifier.fillMaxSize().background(c.bg1)) {
        PageTopBar(
            title = Txt.GROUP_TITLE,
            subtitle = bot?.name,
            onBack = onBack
        )

        if (error != null) {
            Text(
                text = error!!,
                color = c.textMid,
                fontSize = FontSize.caption,
                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)
            )
        }

        val groups = bot?.groups.orEmpty()

        DiscoveredGroupsBlock(
            seen = seen,
            groups = groups,
            onEnable = { enableSeenGroup(it) },
            onClear = { showClearSeen = true }
        )

        if (groups.isEmpty()) {
            EmptyState(
                title = Txt.GROUP_EMPTY_TITLE,
                description = Txt.GROUP_EMPTY_DESC,
                icon = "＋",
                modifier = Modifier.weight(1f),
                action = {
                    PrimaryButton(
                        text = Txt.GROUP_ADD,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            editing = null
                            showEditor = true
                        }
                    )
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = Spacing.md,
                    vertical = Spacing.sm
                )
            ) {
                items(groups, key = { it.groupOpenId }) { g ->
                    GroupCard(
                        group = g,
                        onEdit = {
                            editing = g
                            showEditor = true
                        },
                        onDelete = { pendingDelete = g },
                        onToggle = {
                            val list = groups.map {
                                if (it.groupOpenId == g.groupOpenId) it.copy(enabled = !it.enabled) else it
                            }
                            scope.launch {
                                repo.saveGroups(botId, list)
                                reload()
                            }
                        }
                    )
                    Spacer(Modifier.height(Spacing.sm))
                }
            }
        }

        if (groups.isNotEmpty()) {
            PrimaryButton(
                text = "添加群",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                onClick = {
                    editing = null
                    showEditor = true
                }
            )
        }
    }

    if (showEditor) {
        GroupEditorDialog(
            botId = botId,
            existing = editing,
            originalGroupOpenId = editing?.groupOpenId,
            onDismiss = { showEditor = false },
            onSaved = {
                showEditor = false
                reload()
            }
        )
    }

    if (showClearSeen) {
        RiskConfirmSheet(
            spec = RiskConfirmSpec(
                level = RiskLevel.L3,
                action = Txt.GROUP_DISCOVERED_CLEAR,
                consequence = Txt.GROUP_DISCOVERED_CLEAR_CONFIRM,
                confirmWord = Txt.GROUP_DISCOVERED_CLEAR,
                facts = listOf(
                    "只删观察记录，已配置的群不受影响",
                    "这些群再发一次消息就会重新出现"
                )
            ),
            onDismiss = { showClearSeen = false },
            onConfirm = {
                showClearSeen = false
                scope.launch {
                    withContext(Dispatchers.IO) { GroupRegistry.clear(botId) }
                    seen = withContext(Dispatchers.IO) { GroupRegistry.groupsOf(botId) }
                    reload()
                }
            }
        )
    }

    pendingDelete?.let { g ->
        val label = g.note.ifBlank { g.groupOpenId }
        RiskConfirmSheet(
            spec = RiskConfirmSpec(
                level = RiskLevel.L3,
                action = Txt.GROUP_DELETE_TITLE,
                consequence = "群「" + label + "」的本地配置会被从该机器人的群列表里永久移除，" +
                    "包括启用状态、是否需要 @、冷却秒数，无法撤销。",
                confirmWord = label,
                facts = listOf(
                    "只删本地配置，不会退群，机器人仍在群里",
                    "删除后该群发来的消息会被当作「群未启用」忽略（重载机器人配置后生效），要恢复得重新添加一次 groupOpenId",
                    "「已发现群」的观察记录不在此处删除，仍保留在本地",
                    "该群的聊天记忆文件按机器人 id + groupOpenId 存放，不在此处删除"
                )
            ),
            onDismiss = { pendingDelete = null },
            onConfirm = {
                val list = bot?.groups.orEmpty().filter { it.groupOpenId != g.groupOpenId }
                pendingDelete = null
                scope.launch {
                    repo.saveGroups(botId, list)
                    reload()
                }
            }
        )
    }
}

// 「已发现的群」区块：观察记录 → 一键启用。
// 只是辅助信息，所以没有大空态图标；列表高度封顶后内部滚动，不挤压下方的群配置列表。
@Composable
private fun DiscoveredGroupsBlock(
    seen: List<GroupRegistry.SeenGroup>,
    groups: List<Config.GroupCfg>,
    onEnable: (GroupRegistry.SeenGroup) -> Unit,
    onClear: () -> Unit
) {
    val c = botColors
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md)) {
        SectionHeader(text = Txt.GROUP_DISCOVERED_TITLE)
        Text(
            text = Txt.GROUP_DISCOVERED_DESC,
            color = c.textMid,
            fontSize = FontSize.small,
            lineHeight = LineHeight.normal,
            modifier = Modifier.padding(start = Spacing.xs, end = Spacing.xs, bottom = Spacing.xs)
        )

        if (seen.isEmpty()) {
            Text(
                text = Txt.GROUP_DISCOVERED_EMPTY,
                color = c.textLow,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal,
                modifier = Modifier.padding(start = Spacing.xs, end = Spacing.xs, top = Spacing.xxs)
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                RowGroup {
                    for ((i, g) in seen.withIndex()) {
                        if (i > 0) RowDivider()
                        DiscoveredRow(
                            group = g,
                            configured = groups.firstOrNull { it.groupOpenId == g.groupOpenId },
                            onEnable = { onEnable(g) }
                        )
                    }
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                SmallButton(text = Txt.GROUP_DISCOVERED_CLEAR, onClick = onClear)
            }
        }
    }
}

@Composable
private fun DiscoveredRow(
    group: GroupRegistry.SeenGroup,
    configured: Config.GroupCfg?,
    onEnable: () -> Unit
) {
    val c = botColors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = Spacing.sm)) {
            Text(
                text = configured?.note?.takeIf { it.isNotBlank() } ?: group.displayName(),
                color = c.textHigh,
                fontSize = FontSize.body,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = String.format(
                    Locale.US,
                    Txt.GROUP_DISCOVERED_ROW_FMT,
                    group.messageCount,
                    relativeTime(group.lastSeenAt)
                ),
                color = c.textLow,
                fontSize = FontSize.caption
            )
        }
        if (configured != null) {
            StatusBadge(text = Txt.GROUP_DISCOVERED_ADDED, tone = StatusTone.Neutral)
        } else {
            SmallButton(text = Txt.GROUP_DISCOVERED_ENABLE, primary = true, onClick = onEnable)
        }
    }
}

// 简陋的相对时间描述：只区分刚刚 / 分钟 / 小时 / 天，够用且不引入日期格式化类。
private fun relativeTime(at: Long): String {
    val diff = (System.currentTimeMillis() - at) / 1000L
    return when {
        diff < 60L -> "刚刚"
        diff < 3600L -> (diff / 60L).toString() + " 分钟前"
        diff < 86400L -> (diff / 3600L).toString() + " 小时前"
        else -> (diff / 86400L).toString() + " 天前"
    }
}

@Composable
private fun GroupCard(
    group: Config.GroupCfg,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggle: () -> Unit
) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.md))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.md))
            .padding(Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.note.ifBlank { Txt.GROUP_UNTITLED },
                    color = c.textHigh,
                    fontSize = FontSize.body,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = group.groupOpenId,
                    color = c.textLow,
                    fontSize = FontSize.caption
                )
            }
            StatusBadge(
                text = if (group.enabled) Txt.ENABLED else Txt.DISABLED,
                tone = if (group.enabled) StatusTone.Success else StatusTone.Neutral
            )
        }

        Spacer(Modifier.height(Spacing.sm))
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.sm)) {
            StatusBadge(
                text = if (group.requireAt) Txt.STATE_NEED_AT else Txt.STATE_NO_AT,
                tone = if (group.requireAt) StatusTone.Info else StatusTone.Neutral
            )
            StatusBadge(
                text = String.format(Txt.GROUP_COOLDOWN_FMT, group.cooldownSec),
                tone = StatusTone.Neutral
            )
        }

        Spacer(Modifier.height(Spacing.sm))
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.sm)) {
            SmallButton(text = Txt.EDIT, onClick = onEdit)
            SmallButton(text = if (group.enabled) Txt.DISABLE else Txt.ENABLE, primary = true, onClick = onToggle)
            SmallButton(text = Txt.DELETE, onClick = onDelete)
        }
    }
}

@Composable
private fun GroupEditorDialog(
    botId: String,
    existing: Config.GroupCfg?,
    originalGroupOpenId: String?,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val c = botColors
    val repo = remember { BotForgeRepository() }
    val scope = rememberCoroutineScope()

    var openId by remember { mutableStateOf(existing?.groupOpenId ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var enabled by remember { mutableStateOf(existing?.enabled ?: true) }
    var requireAt by remember { mutableStateOf(existing?.requireAt ?: false) }
    var cooldown by remember { mutableStateOf((existing?.cooldownSec ?: 5).toString()) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    fun submit() {
        val oid = openId.trim()
        if (oid.isEmpty()) {
            error = Txt.GROUP_OPENID_REQUIRED
            return
        }
        val cd = cooldown.trim().toIntOrNull() ?: 5
        saving = true
        scope.launch {
            try {
                val b = repo.findBot(botId)
                val gs = b?.groups.orEmpty().toMutableList()
                val item = Config.GroupCfg(
                    groupOpenId = oid,
                    note = note.trim(),
                    enabled = enabled,
                    requireAt = requireAt,
                    cooldownSec = cd.coerceAtLeast(0)
                )
                // 编辑模式按「原始 ID」定位旧记录：用户改了 groupOpenId 也能替换掉原条目，
                // 新增模式（originalGroupOpenId == null）没有旧记录，index 为 -1。
                val oldIdx = originalGroupOpenId?.let { orig ->
                    gs.indexOfFirst { it.groupOpenId == orig }
                } ?: -1
                // 冲突检查：新 ID 不能落在「其他」条目上，否则会写出两条指向同一群但 ID 不同的配置。
                val conflictIdx = gs.indexOfFirst { it.groupOpenId == oid }
                if (conflictIdx >= 0 && conflictIdx != oldIdx) {
                    saving = false
                    val other = gs[conflictIdx]
                    error = String.format(
                        Locale.US,
                        Txt.GROUP_OPENID_DUPLICATE_FMT,
                        oid,
                        other.note.ifBlank { Txt.GROUP_UNTITLED }
                    )
                    return@launch
                }
                if (oldIdx >= 0) gs[oldIdx] = item else gs.add(item)
                repo.saveGroups(botId, gs)
                saving = false
                onSaved()
            } catch (e: Exception) {
                saving = false
                error = e.message ?: Txt.SAVE_FAILED
            }
        }
    }

    BotDialog(onDismiss = onDismiss) {
        Text(
            text = if (existing == null) Txt.GROUP_ADD else Txt.GROUP_EDIT,
            color = c.textHigh,
            fontSize = FontSize.title,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(Spacing.md))

        FormField(
            label = Txt.GROUP_OPENID_LABEL,
            value = openId,
            onValueChange = { openId = it },
            placeholder = Txt.GROUP_OPENID_PLACEHOLDER,
            helper = Txt.FIELD_GROUPID_HELP
        )
        Spacer(Modifier.height(Spacing.md))
        FormField(
            label = Txt.GROUP_NOTE_LABEL,
            value = note,
            onValueChange = { note = it },
            placeholder = Txt.GROUP_NOTE_PLACEHOLDER
        )
        Spacer(Modifier.height(Spacing.md))
        FormField(
            label = Txt.GROUP_COOLDOWN_LABEL,
            value = cooldown,
            onValueChange = { cooldown = it.filter { c -> c.isDigit() } },
            placeholder = Txt.GROUP_COOLDOWN_PLACEHOLDER,
            keyboardType = KeyboardType.Number,
            helper = Txt.FIELD_COOLDOWN_HELP
        )

        Spacer(Modifier.height(Spacing.md))
        ToggleLine(Txt.GROUP_TOGGLE_ENABLED, enabled) { enabled = it }
        ToggleLine(Txt.GROUP_TOGGLE_REQUIRE_AT, requireAt) { requireAt = it }

        if (error != null) {
            Spacer(Modifier.height(Spacing.sm))
            Text(text = error!!, color = c.textMid, fontSize = FontSize.caption)
        }

        Spacer(Modifier.height(Spacing.lg))
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.sm)) {
            SecondaryButton(
                text = Txt.CANCEL,
                modifier = Modifier.weight(1f),
                onClick = onDismiss
            )
            PrimaryButton(
                text = Txt.SAVE,
                modifier = Modifier.weight(1f),
                loading = saving,
                enabled = !saving,
                onClick = { submit() }
            )
        }
    }
}

@Composable
private fun ToggleLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = botColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = c.textHigh, fontSize = FontSize.body)
        Spacer(Modifier.weight(1f))
        StatusBadge(
            text = if (checked) Txt.ENABLED else Txt.DISABLED,
            tone = if (checked) StatusTone.Success else StatusTone.Neutral
        )
    }
}