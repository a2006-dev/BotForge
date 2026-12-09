package com.ajx.botforge.ui.screens

import com.ajx.botforge.ui.text.Txt

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.GroupRegistry
import com.ajx.botforge.data.QuietRange
import com.ajx.botforge.qq.GroupGate
import com.ajx.botforge.ui.components.BotDialog
import com.ajx.botforge.ui.components.ConfirmDialog
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.FormField
import com.ajx.botforge.ui.components.OpenIdText
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.PickDialog
import com.ajx.botforge.ui.components.PrimaryButton
import com.ajx.botforge.ui.components.RiskConfirmSheet
import com.ajx.botforge.ui.components.RiskConfirmSpec
import com.ajx.botforge.ui.components.RiskLevel
import com.ajx.botforge.ui.components.RowDivider
import com.ajx.botforge.ui.components.RowGroup
import com.ajx.botforge.ui.components.SearchField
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

@Composable
fun GroupListScreen(
    botId: String,
    onBack: () -> Unit,
    onOpenMembers: (String) -> Unit = {},
    onOpenHistory: (String, String) -> Unit = { _, _ -> },
    onOpenFriends: () -> Unit = {}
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
    var pendingRelease by remember { mutableStateOf<Config.GroupCfg?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var configuredQuery by remember { mutableStateOf("") }
    var discoveredQuery by remember { mutableStateOf("") }
    var discoveredSort by remember { mutableStateOf(GroupSort.RECENT_ACTIVE) }
    val rowBusy = remember { mutableStateMapOf<String, Boolean>() }
    var rowError by remember { mutableStateOf<Pair<String, String>?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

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

    fun refreshSeen(silent: Boolean) {
        if (refreshing) return
        scope.launch {
            refreshing = true
            try {
                seen = withContext(Dispatchers.IO) { GroupRegistry.groupsOf(botId) }
                bot = repo.findBot(botId)
                error = null
            } catch (e: Exception) {
                if (!silent) error = e.message ?: Txt.READ_FAILED
            } finally {
                refreshing = false
            }
        }
    }

    fun enableSeenGroup(g: GroupRegistry.SeenGroup) {
        val openId = g.groupOpenId
        if (rowBusy[openId] == true) return
        rowBusy[openId] = true
        rowError = null
        scope.launch {
            var written = false
            try {
                val gs = repo.findBot(botId)?.groups.orEmpty().toMutableList()
                if (gs.none { it.groupOpenId == openId }) {
                    gs.add(
                        Config.GroupCfg(
                            groupOpenId = openId,
                            note = "",
                            enabled = true,
                            requireAt = false
                        )
                    )
                }
                repo.saveGroups(botId, gs)
                written = true
            } catch (e: Exception) {
                rowError = openId to (e.message ?: Txt.SAVE_FAILED)
            } finally {
                rowBusy.remove(openId)
            }
            if (written) reload()
        }
    }

    fun releaseSeen(g: Config.GroupCfg) {
        val openId = g.groupOpenId
        if (rowBusy[openId] == true) return
        val list = bot?.groups.orEmpty().filter { it.groupOpenId != openId }
        rowBusy[openId] = true
        rowError = null
        scope.launch {
            var written = false
            try {
                withContext(Dispatchers.IO) { GroupRegistry.removeGroup(botId, openId) }
                seen = withContext(Dispatchers.IO) { GroupRegistry.groupsOf(botId) }
                repo.saveGroups(botId, list)
                written = true
            } catch (e: Exception) {
                rowError = openId to (e.message ?: Txt.SAVE_FAILED)
            } finally {
                rowBusy.remove(openId)
            }
            if (written) reload()
        }
    }

    fun saveConfig(g: Config.GroupCfg) {
        val openId = g.groupOpenId
        if (rowBusy[openId] == true) return
        val list = bot?.groups.orEmpty().map {
            if (it.groupOpenId == openId) g else it
        }
        rowBusy[openId] = true
        rowError = null
        scope.launch {
            var written = false
            try {
                repo.saveGroups(botId, list)
                written = true
            } catch (e: Exception) {
                rowError = openId to (e.message ?: Txt.SAVE_FAILED)
            } finally {
                rowBusy.remove(openId)
            }
            if (written) reload()
        }
    }

    fun deleteGroup(g: Config.GroupCfg) {
        val openId = g.groupOpenId
        if (rowBusy[openId] == true) return
        val list = bot?.groups.orEmpty().filter { it.groupOpenId != openId }
        rowBusy[openId] = true
        rowError = null
        scope.launch {
            var written = false
            try {
                repo.saveGroups(botId, list)
                written = true
            } catch (e: Exception) {
                rowError = openId to (e.message ?: Txt.SAVE_FAILED)
            } finally {
                rowBusy.remove(openId)
            }
            if (written) reload()
        }
    }

    LaunchedEffect(botId) {
        refreshSeen(silent = false)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshSeen(silent = true)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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

        val rowErrorText = rowError?.let { it.first + "：" + it.second }
        if (rowErrorText != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = rowErrorText,
                    color = c.warning,
                    fontSize = FontSize.caption,
                    lineHeight = LineHeight.normal,
                    modifier = Modifier.weight(1f)
                )
                SmallButton(text = Txt.CLOSE, onClick = { rowError = null })
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Txt.FRIEND_LIST_TITLE,
                color = c.textHigh,
                fontSize = FontSize.small,
                modifier = Modifier.weight(1f)
            )
            SmallButton(text = Txt.FRIEND_LIST_ENTER, onClick = onOpenFriends)
        }

        val groups = bot?.groups.orEmpty()

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            ConfiguredGroupsBlock(
                botId = botId,
                groups = groups,
                seen = seen,
                rowBusy = rowBusy,
                query = configuredQuery,
                onQueryChange = { configuredQuery = it },
                onAdd = {
                    editing = null
                    showEditor = true
                },
                onEdit = {
                    editing = it
                    showEditor = true
                },
                onDelete = { pendingDelete = it },
                onRelease = { pendingRelease = it },
                onOpenMembers = { onOpenMembers(it) },
                onOpenHistory = { onOpenHistory(it.groupOpenId, it.note) },
                onToggleEnabled = { saveConfig(it.copy(enabled = !it.enabled)) },
                onToggleRequireAt = { saveConfig(it.copy(requireAt = !it.requireAt)) }
            )

            DiscoveredGroupsBlock(
                seen = seen,
                groups = groups,
                rowBusy = rowBusy,
                refreshing = refreshing,
                query = discoveredQuery,
                onQueryChange = { discoveredQuery = it },
                sort = discoveredSort,
                onSortChange = { discoveredSort = it },
                onEnable = { enableSeenGroup(it) },
                onRefresh = { refreshSeen(silent = false) },
                onClear = { showClearSeen = true }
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
                facts = listOf(
                    "只删观察记录，已配置的群不受影响",
                    "这些群再发一次消息就会重新出现"
                )
            ),
            onDismiss = { showClearSeen = false },
            onConfirm = {
                showClearSeen = false
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { GroupRegistry.clear(botId) }
                        seen = withContext(Dispatchers.IO) { GroupRegistry.groupsOf(botId) }
                    } catch (e: Exception) {
                        error = e.message ?: Txt.SAVE_FAILED
                    }
                    reload()
                }
            }
        )
    }

    pendingRelease?.let { g ->
        RiskConfirmSheet(
            spec = RiskConfirmSpec(
                level = RiskLevel.L3,
                action = Txt.GROUP_REMOVE_TITLE,
                consequence = Txt.GROUP_REMOVE_BODY,
                facts = listOf(
                    "群 " + g.groupOpenId.takeLast(6) + " 的配置与观察记录一并删除",
                    "要恢复得重新添加一次群 OpenID"
                )
            ),
            onDismiss = { pendingRelease = null },
            onConfirm = {
                pendingRelease = null
                releaseSeen(g)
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
                facts = listOf(
                    "只删本地配置，不会退群，机器人仍在群里",
                    "删除后该群发来的消息会被当作「群未启用」忽略（重载机器人配置后生效），要恢复得重新添加一次 groupOpenId",
                    "「已发现群」的观察记录不在此处删除，仍保留在本地",
                    "该群的聊天记忆文件按机器人 id + groupOpenId 存放，不在此处删除"
                )
            ),
            onDismiss = { pendingDelete = null },
            onConfirm = {
                pendingDelete = null
                deleteGroup(g)
            }
        )
    }
}

@Composable
private fun ConfiguredGroupsBlock(
    botId: String,
    groups: List<Config.GroupCfg>,
    seen: List<GroupRegistry.SeenGroup>,
    rowBusy: Map<String, Boolean>,
    query: String,
    onQueryChange: (String) -> Unit,
    onAdd: () -> Unit,
    onEdit: (Config.GroupCfg) -> Unit,
    onDelete: (Config.GroupCfg) -> Unit,
    onRelease: (Config.GroupCfg) -> Unit,
    onOpenMembers: (String) -> Unit,
    onOpenHistory: (Config.GroupCfg) -> Unit = {},
    onToggleEnabled: (Config.GroupCfg) -> Unit,
    onToggleRequireAt: (Config.GroupCfg) -> Unit
) {
    val c = botColors
    val keyword = query.trim()
    val matched = if (keyword.isEmpty()) groups else groups.filter {
        it.groupOpenId.contains(keyword, ignoreCase = true)
    }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md)) {
        SectionHeader(text = Txt.GROUP_CONFIG_SECTION_TITLE)
        if (groups.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallButton(text = Txt.GROUP_ADD, onClick = onAdd)
            }
        }
        Text(
            text = Txt.GROUP_CONFIG_SECTION_DESC,
            color = c.textMid,
            fontSize = FontSize.small,
            lineHeight = LineHeight.normal,
            modifier = Modifier.padding(start = Spacing.xs, end = Spacing.xs, bottom = Spacing.xs)
        )

        if (groups.isNotEmpty()) {
            SearchField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = Txt.GROUP_SEARCH_CONFIGURED_PLACEHOLDER
            )
            Spacer(Modifier.height(Spacing.sm))
        }

        if (groups.isEmpty()) {
            EmptyState(
                title = Txt.GROUP_EMPTY_TITLE,
                description = Txt.GROUP_EMPTY_DESC,
                icon = "＋",
                action = {
                    PrimaryButton(
                        text = Txt.GROUP_ADD,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onAdd
                    )
                }
            )
        } else if (matched.isEmpty()) {
            Text(
                text = Txt.GROUP_SEARCH_NO_MATCH,
                color = c.textLow,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal,
                modifier = Modifier.padding(start = Spacing.xs, end = Spacing.xs, top = Spacing.xxs)
            )
        } else {
            for (g in matched) {
                ConfiguredGroupCard(
                    botId = botId,
                    group = g,
                    busy = rowBusy[g.groupOpenId] == true,
                    observed = seen.firstOrNull { it.groupOpenId == g.groupOpenId },
                    onOpenMembers = { onOpenMembers(g.groupOpenId) },
                    onOpenHistory = { onOpenHistory(g) },
                    onEdit = { onEdit(g) },
                    onDelete = { onDelete(g) },
                    onRelease = { onRelease(g) },
                    onToggleEnabled = { onToggleEnabled(g) },
                    onToggleRequireAt = { onToggleRequireAt(g) }
                )
                Spacer(Modifier.height(Spacing.sm))
            }
        }
    }
}

fun groupSpeechSummary(g: Config.GroupCfg): String {
    if (!g.enabled) return Txt.GROUP_STATE_OFF
    val parts = mutableListOf<String>()
    parts.add(
        if (g.requireAt) {
            Txt.GROUP_STATE_LISTEN
        } else if (g.replyChanceSane <= 0) {
            Txt.GROUP_STATE_MUTED
        } else {
            String.format(
                Txt.GROUP_REPLY_FMT,
                replyLevelLabel(g.replyChanceSane)
            )
        }
    )
    val quiet = QuietRange.describe(g.quietRange)
    if (quiet.isNotEmpty()) parts.add(quiet)
    return if (parts.isEmpty()) Txt.GROUP_SUMMARY_PLAIN else parts.joinToString(" · ")
}

fun replyLevelLabel(chance: Int): String = when {
    chance <= 0 -> Txt.GROUP_REPLY_MUTED
    chance <= 10 -> Txt.GROUP_REPLY_RARE
    chance <= 30 -> Txt.GROUP_REPLY_LOW
    chance <= 50 -> Txt.GROUP_REPLY_HALF
    chance < 100 -> Txt.GROUP_REPLY_MOST
    else -> Txt.GROUP_REPLY_ALL
}

fun gateReasonLabel(reason: GroupGate.Reason): String = when (reason) {
    GroupGate.Reason.AT_ME -> Txt.GATE_REASON_AT
    GroupGate.Reason.QUIET_HOURS -> Txt.GATE_REASON_QUIET
    GroupGate.Reason.OTHER_MENTIONS -> Txt.GATE_REASON_OTHER_AT
    GroupGate.Reason.SAMPLED_OUT -> Txt.GATE_REASON_SAMPLED_OUT
    GroupGate.Reason.SAMPLED_IN -> Txt.GATE_REASON_SAMPLED_IN
    GroupGate.Reason.ALWAYS -> Txt.GATE_REASON_ALWAYS
    GroupGate.Reason.GROUP_DISABLED -> Txt.GATE_REASON_GROUP_OFF
    GroupGate.Reason.REQUIRE_AT -> Txt.GATE_REASON_REQUIRE_AT
    GroupGate.Reason.SPACING -> Txt.GATE_REASON_SPACING
    GroupGate.Reason.MUTED -> Txt.GATE_REASON_MUTED
}

private fun inQuietRangeNow(g: Config.GroupCfg): Boolean {
    val cal = java.util.Calendar.getInstance()
    return QuietRange.contains(
        g.quietRange,
        cal.get(java.util.Calendar.HOUR_OF_DAY),
        cal.get(java.util.Calendar.MINUTE)
    )
}

private fun groupStateOf(
    g: Config.GroupCfg,
    observed: GroupRegistry.SeenGroup?
): Pair<String, StatusTone> = when {
    !g.enabled -> Txt.GROUP_STATE_OFF to StatusTone.Neutral
    observed != null && observed.hasLeft() -> Txt.GROUP_STATE_LEFT to StatusTone.Warning
    observed == null -> Txt.GROUP_CONFIG_UNOBSERVED to StatusTone.Neutral
    g.requireAt -> Txt.GROUP_STATE_LISTEN to StatusTone.Info
    g.replyChanceSane <= 0 -> Txt.GROUP_STATE_MUTED to StatusTone.Info
    inQuietRangeNow(g) -> Txt.GROUP_STATE_QUIET to StatusTone.Warning
    else -> Txt.GROUP_STATE_REPLY to StatusTone.Success
}

fun groupToolSummary(g: Config.GroupCfg): String {
        if (!g.toolsEnabled) return Txt.GROUP_TOOLS_OFF
        val tools = g.toolAllow.trim().ifEmpty { Txt.GROUP_TOOLS_ALL }
        val plugins = g.pluginAllow.trim().ifEmpty { Txt.GROUP_TOOLS_ALL }
        return String.format(Txt.GROUP_TOOLS_SUMMARY_FMT, tools, plugins)
    }

    @Composable
    private fun ConfiguredGroupCard(
    botId: String,
    group: Config.GroupCfg,
    busy: Boolean,
    observed: GroupRegistry.SeenGroup?,
    onOpenMembers: () -> Unit,
    onOpenHistory: () -> Unit = {},
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onRelease: () -> Unit,
    onToggleEnabled: () -> Unit,
    onToggleRequireAt: () -> Unit
) {
    val c = botColors
    val left = observed != null && observed.hasLeft()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.md))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.md))
            .padding(Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f).padding(end = Spacing.sm)) {
                Text(
                    text = group.note.ifBlank { Txt.GROUP_UNTITLED },
                    color = c.textHigh,
                    fontSize = FontSize.body,
                    fontWeight = FontWeight.Medium
                )
                OpenIdText(
                    raw = group.groupOpenId,
                    color = c.textLow,
                    fontSize = FontSize.caption
                )
            }
            val state = groupStateOf(group, observed)
            StatusBadge(text = state.first, tone = state.second)
            if (busy) {
                Spacer(Modifier.width(Spacing.xs))
                StatusBadge(text = Txt.GROUP_ROW_BUSY, tone = StatusTone.Info)
            }
        }

        Spacer(Modifier.height(Spacing.sm))
        ToggleLine(Txt.GROUP_TOGGLE_ENABLED, group.enabled, { onToggleEnabled() }, !busy)
        ToggleLine(Txt.GROUP_TOGGLE_REQUIRE_AT, group.requireAt, { onToggleRequireAt() }, !busy)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !busy, onClick = onEdit)
                .padding(vertical = Spacing.xxs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = groupSpeechSummary(group),
                color = c.textMid,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal,
                modifier = Modifier.weight(1f)
            )
            Text(text = " ›", color = c.textLow, fontSize = FontSize.caption)
        }

        val lastOutcome = GroupGate.lastOutcomeOf(botId + ":" + group.groupOpenId)
        if (lastOutcome != null) {
            Text(
                text = String.format(
                    Txt.GROUP_LAST_SKIP_FMT,
                    relativeTime(lastOutcome.at),
                    lastOutcome.count,
                    gateReasonLabel(lastOutcome.reason)
                ),
                color = c.textLow,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal
            )
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = groupToolSummary(group),
            color = c.textLow,
            fontSize = FontSize.caption,
            lineHeight = LineHeight.normal
        )

        if (observed == null) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = Txt.GROUP_CONFIG_UNOBSERVED_HINT,
                color = c.textLow,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal
            )
        }

        if (left) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = Txt.GROUP_MEMBERSHIP_LEFT_WARN,
                color = c.warning,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal
            )
        }

        Spacer(Modifier.height(Spacing.sm))
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.sm)) {
            SmallButton(text = Txt.EDIT, enabled = !busy, onClick = onEdit)
            SmallButton(text = Txt.MEMBER_ENTER, enabled = !busy, onClick = onOpenMembers)
            SmallButton(text = Txt.CHAT_HISTORY_ENTER, enabled = !busy, onClick = onOpenHistory)
            SmallButton(text = Txt.DELETE, enabled = !busy, onClick = onDelete)
            SmallButton(
                text = Txt.GROUP_REMOVE_ACTION,
                enabled = !busy && observed != null,
                onClick = onRelease
            )
        }
    }
}

@Composable
private fun DiscoveredGroupsBlock(
    seen: List<GroupRegistry.SeenGroup>,
    groups: List<Config.GroupCfg>,
    rowBusy: Map<String, Boolean>,
    refreshing: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    sort: GroupSort,
    onSortChange: (GroupSort) -> Unit,
    onEnable: (GroupRegistry.SeenGroup) -> Unit,
    onRefresh: () -> Unit,
    onClear: () -> Unit
) {
    val c = botColors
    val keyword = query.trim()
    val matched = if (keyword.isEmpty()) seen else seen.filter {
        it.groupOpenId.contains(keyword, ignoreCase = true) ||
            it.shortId().contains(keyword, ignoreCase = true)
    }
    val shown = when (sort) {
        GroupSort.RECENT_ACTIVE -> matched.sortedByDescending { it.lastSeenAt }
        GroupSort.RECENT_JOINED -> matched.sortedByDescending { it.firstSeenAt }
        GroupSort.MESSAGE_COUNT -> matched.sortedByDescending { it.messageCount }
    }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md)) {
        SectionHeader(text = Txt.GROUP_DISCOVERED_TITLE)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SmallButton(
                text = if (refreshing) Txt.LOADING else Txt.GROUP_DISCOVERED_REFRESH,
                enabled = !refreshing,
                onClick = onRefresh
            )
        }
        Text(
            text = Txt.GROUP_DISCOVERED_DESC,
            color = c.textMid,
            fontSize = FontSize.small,
            lineHeight = LineHeight.normal,
            modifier = Modifier.padding(start = Spacing.xs, end = Spacing.xs, bottom = Spacing.xs)
        )
        Text(
            text = Txt.GROUP_DISCOVERED_READONLY_DESC,
            color = c.textMid,
            fontSize = FontSize.small,
            lineHeight = LineHeight.normal,
            modifier = Modifier.padding(start = Spacing.xs, end = Spacing.xs, bottom = Spacing.xs)
        )

        SearchField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = Txt.GROUP_SEARCH_DISCOVERED_PLACEHOLDER
        )
        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = Txt.GROUP_SORT_LABEL,
            color = c.textMid,
            fontSize = FontSize.caption,
            modifier = Modifier.padding(start = Spacing.xs, bottom = Spacing.xs)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (option in GroupSort.values()) {
                SmallButton(
                    text = sortLabel(option),
                    primary = option == sort,
                    onClick = { onSortChange(option) }
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))

        if (seen.isEmpty()) {
            Text(
                text = Txt.GROUP_DISCOVERED_EMPTY,
                color = c.textLow,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal,
                modifier = Modifier.padding(start = Spacing.xs, end = Spacing.xs, top = Spacing.xxs)
            )
        } else if (shown.isEmpty()) {
            Text(
                text = Txt.GROUP_SEARCH_NO_MATCH,
                color = c.textLow,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal,
                modifier = Modifier.padding(start = Spacing.xs, end = Spacing.xs, top = Spacing.xxs)
            )
        } else {
            RowGroup {
                for ((i, g) in shown.withIndex()) {
                    if (i > 0) RowDivider()
                    DiscoveredRow(
                        group = g,
                        configured = groups.firstOrNull { it.groupOpenId == g.groupOpenId },
                        busy = rowBusy[g.groupOpenId] == true,
                        onEnable = { onEnable(g) }
                    )
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                SmallButton(text = Txt.GROUP_DISCOVERED_CLEAR, onClick = onClear)
            }
        }

        Spacer(Modifier.height(Spacing.xxl))
    }
}

@Composable
private fun DiscoveredRow(
    group: GroupRegistry.SeenGroup,
    configured: Config.GroupCfg?,
    busy: Boolean,
    onEnable: () -> Unit
) {
    val c = botColors
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f).padding(end = Spacing.sm)) {
                OpenIdText(
                    raw = group.groupOpenId,
                    color = c.textHigh,
                    fontSize = FontSize.body
                )
                if (configured != null && configured.note.isNotBlank()) {
                    Text(
                        text = configured.note,
                        color = c.textMid,
                        fontSize = FontSize.caption
                    )
                }
            }
            MembershipBadge(membership = group.membership)
        }

        Spacer(Modifier.height(Spacing.xxs))
        Text(
            text = String.format(
                Locale.US,
                Txt.GROUP_DISCOVERED_ROW_FMT,
                group.messageCount,
                relativeTime(group.lastSeenAt),
                sourceText(group.source)
            ),
            color = c.textLow,
            fontSize = FontSize.caption
        )
        Text(
            text = String.format(Locale.US, Txt.GROUP_DISCOVERED_FIRST_FMT, relativeTime(group.firstSeenAt)),
            color = c.textLow,
            fontSize = FontSize.caption
        )

        if (group.hasLeft()) {
            Text(
                text = Txt.GROUP_MEMBERSHIP_LEFT_WARN,
                color = c.warning,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal
            )
        }

        if (group.allMsg != GroupRegistry.Toggle.ON) {
            Spacer(Modifier.height(Spacing.xxs))
            Text(
                text = if (group.allMsg == GroupRegistry.Toggle.OFF) {
                    Txt.GROUP_ALLMSG_OFF_HINT
                } else {
                    Txt.GROUP_ALLMSG_UNKNOWN_HINT
                },
                color = if (group.allMsg == GroupRegistry.Toggle.OFF) c.warning else c.textLow,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal
            )
        }

        Spacer(Modifier.height(Spacing.xs))
        if (configured != null) {
            StatusBadge(text = Txt.GROUP_DISCOVERED_ADDED, tone = StatusTone.Neutral)
        } else {
            SmallButton(
                text = if (busy) Txt.GROUP_ROW_BUSY else Txt.GROUP_DISCOVERED_ENABLE,
                primary = true,
                enabled = !busy,
                onClick = onEnable
            )
        }
    }
}

@Composable
private fun MembershipBadge(membership: GroupRegistry.Membership) {
    when (membership) {
        GroupRegistry.Membership.LEFT ->
            StatusBadge(text = Txt.GROUP_MEMBERSHIP_LEFT_LABEL, tone = StatusTone.Warning)

        GroupRegistry.Membership.JOINED ->
            StatusBadge(text = Txt.GROUP_MEMBERSHIP_JOINED_LABEL, tone = StatusTone.Success)

        GroupRegistry.Membership.UNKNOWN ->
            StatusBadge(text = Txt.GROUP_MEMBERSHIP_UNKNOWN_LABEL, tone = StatusTone.Neutral)
    }
}

private enum class GroupSort {
    RECENT_ACTIVE,
    RECENT_JOINED,
    MESSAGE_COUNT
}

private fun sortLabel(sort: GroupSort): String = when (sort) {
    GroupSort.RECENT_ACTIVE -> Txt.GROUP_SORT_RECENT_ACTIVE
    GroupSort.RECENT_JOINED -> Txt.GROUP_SORT_RECENT_JOINED
    GroupSort.MESSAGE_COUNT -> Txt.GROUP_SORT_MESSAGE_COUNT
}

private fun sourceText(source: GroupRegistry.Source): String = when (source) {
    GroupRegistry.Source.GROUP_ADD_ROBOT -> Txt.GROUP_SOURCE_ADD_ROBOT
    GroupRegistry.Source.GROUP_DEL_ROBOT -> Txt.GROUP_SOURCE_DEL_ROBOT
    GroupRegistry.Source.GROUP_MESSAGE -> Txt.GROUP_SOURCE_MESSAGE
    GroupRegistry.Source.MANUAL -> Txt.GROUP_SOURCE_MANUAL
    GroupRegistry.Source.UNKNOWN -> Txt.GROUP_SOURCE_UNKNOWN
}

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
    var voiceEnabled by remember { mutableStateOf(existing?.voiceEnabled ?: false) }
    var memeEnabled by remember { mutableStateOf(existing?.memeEnabled ?: true) }
    var toolsEnabled by remember { mutableStateOf(existing?.toolsEnabled ?: true) }
    var toolAllow by remember { mutableStateOf(existing?.toolAllow ?: "") }
    var pluginAllow by remember { mutableStateOf(existing?.pluginAllow ?: "") }
    var showToolPicker by remember { mutableStateOf(false) }
    var showPluginPicker by remember { mutableStateOf(false) }
    var replyChance by remember { mutableStateOf(existing?.replyChanceSane ?: 100) }
    var quietRange by remember { mutableStateOf(existing?.quietRange ?: "") }
    var showReplyPicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var showLeaveConfirm by remember { mutableStateOf(false) }

    val initialSnapshot = remember(existing, originalGroupOpenId) {
        listOf(
            existing?.groupOpenId ?: "",
            existing?.note ?: "",
            if (existing?.enabled ?: true) "1" else "0",
            if (existing?.requireAt ?: false) "1" else "0",
            if (existing?.voiceEnabled ?: false) "1" else "0",
            if (existing?.memeEnabled ?: true) "1" else "0",
            if (existing?.toolsEnabled ?: true) "1" else "0",
            existing?.toolAllow ?: "",
            existing?.pluginAllow ?: "",
            (existing?.replyChanceSane ?: 100).toString(),
            existing?.quietRange ?: ""
        ).joinToString("|")
    }

    fun snapshotOf(): String = listOf(
        openId,
        note,
        if (enabled) "1" else "0",
        if (requireAt) "1" else "0",
        if (voiceEnabled) "1" else "0",
        if (memeEnabled) "1" else "0",
        if (toolsEnabled) "1" else "0",
        toolAllow,
        pluginAllow,
        replyChance.toString(),
        quietRange.trim()
    ).joinToString("|")

    val dirty = initialSnapshot != snapshotOf()

    fun tryLeave() {
        if (saving) return
        if (dirty) showLeaveConfirm = true else onDismiss()
    }

    BackHandler(enabled = dirty || saving) { tryLeave() }

    fun submit() {
        val oid = openId.trim()
        if (oid.isEmpty()) {
            error = Txt.GROUP_OPENID_REQUIRED
            return
        }
        QuietRange.problem(quietRange.trim())?.let {
            error = it
            return
        }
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
                    voiceEnabled = voiceEnabled,
                    memeEnabled = memeEnabled,
                    toolsEnabled = toolsEnabled,
                    toolAllow = toolAllow.trim(),
                    pluginAllow = pluginAllow.trim(),
                    replyChance = replyChance,
                    quietRange = quietRange.trim()
                )
                val oldIdx = originalGroupOpenId?.let { orig ->
                    gs.indexOfFirst { it.groupOpenId == orig }
                } ?: -1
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

    BotDialog(onDismiss = { tryLeave() }) {
        Text(
            text = if (existing == null) Txt.GROUP_ADD else Txt.GROUP_EDIT,
            color = c.textHigh,
            fontSize = FontSize.title,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(Spacing.md))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
        ) {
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
        ToggleLine(Txt.GROUP_TOGGLE_ENABLED, enabled, { enabled = it })
        ToggleLine(Txt.GROUP_TOGGLE_REQUIRE_AT, requireAt, { requireAt = it })
        ToggleLine(Txt.GROUP_TOGGLE_VOICE, voiceEnabled, { voiceEnabled = it })
        ToggleLine(Txt.GROUP_TOGGLE_MEME, memeEnabled, { memeEnabled = it })

        Spacer(Modifier.height(Spacing.md))
        PickRow(
            label = Txt.GROUP_REPLY_TITLE,
            value = replyLevelLabel(replyChance) + "（" + replySubLabel(replyChance) + "）",
            onClick = { showReplyPicker = true }
        )
        Text(
            text = Txt.GROUP_REPLY_DESC,
            color = c.textLow,
            fontSize = FontSize.caption,
            lineHeight = LineHeight.normal
        )
        Text(
            text = Txt.GROUP_REPLY_AT_NOTE,
            color = c.textLow,
            fontSize = FontSize.caption,
            lineHeight = LineHeight.normal
        )

        Spacer(Modifier.height(Spacing.md))
        FormField(
            label = Txt.GROUP_QUIET_TITLE,
            value = quietRange,
            onValueChange = { quietRange = it },
            placeholder = Txt.GROUP_QUIET_PLACEHOLDER,
            helper = QuietRange.problem(quietRange.trim())
                ?: QuietRange.describe(quietRange.trim()).ifEmpty { Txt.GROUP_QUIET_HINT }
        )
        Spacer(Modifier.height(Spacing.xs))
        SpeechPreviewLine(
            enabled = enabled,
            requireAt = requireAt,
            replyChance = replyChance,
            quietRange = quietRange.trim()
        )

        Spacer(Modifier.height(Spacing.md))
        ToggleLine(Txt.GROUP_TOOLS_ENABLED, toolsEnabled, { toolsEnabled = it })
        if (toolsEnabled) {
            Text(
                text = Txt.GROUP_TOOLS_ENABLED_DESC,
                color = c.textLow,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal
            )
            Spacer(Modifier.height(Spacing.md))
            WhitelistRow(
                label = Txt.GROUP_TOOL_ALLOW,
                value = toolAllow,
                hint = Txt.GROUP_TOOL_ALLOW_DESC,
                onClick = { showToolPicker = true }
            )
            Spacer(Modifier.height(Spacing.md))
            WhitelistRow(
                label = Txt.GROUP_PLUGIN_ALLOW,
                value = pluginAllow,
                hint = Txt.GROUP_PLUGIN_ALLOW_DESC,
                onClick = { showPluginPicker = true }
            )
        } else {
            Text(
                text = Txt.GROUP_TOOLS_ENABLED_DESC,
                color = c.textLow,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal
            )
        }
        }

        if (error != null) {
            Spacer(Modifier.height(Spacing.sm))
            Text(text = error!!, color = c.textMid, fontSize = FontSize.caption)
        }

        Spacer(Modifier.height(Spacing.lg))
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.sm)) {
            SecondaryButton(
                text = Txt.CANCEL,
                modifier = Modifier.weight(1f),
                enabled = !saving,
                onClick = { tryLeave() }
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

    if (showReplyPicker) {
        val options = listOf(
            Txt.GROUP_REPLY_MUTED to Txt.GROUP_REPLY_SUB_MUTED,
            Txt.GROUP_REPLY_RARE to Txt.GROUP_REPLY_SUB_RARE,
            Txt.GROUP_REPLY_LOW to Txt.GROUP_REPLY_SUB_LOW,
            Txt.GROUP_REPLY_HALF to Txt.GROUP_REPLY_SUB_HALF,
            Txt.GROUP_REPLY_MOST to Txt.GROUP_REPLY_SUB_MOST,
            Txt.GROUP_REPLY_ALL to Txt.GROUP_REPLY_SUB_ALL
        )
        val atlas = listOf(0, 10, 30, 50, 80, 100)
        val found = atlas.indexOfFirst { it == replyChance }
        val picked = if (found >= 0) {
            found
        } else {
            atlas.indices.minByOrNull { kotlin.math.abs(atlas[it] - replyChance) } ?: 0
        }
        PickDialog(
            title = Txt.GROUP_REPLY_TITLE,
            options = options,
            selectedIndex = picked,
            onPick = {
                replyChance = atlas[it]
                showReplyPicker = false
            },
            onDismiss = { showReplyPicker = false }
        )
    }

    if (showToolPicker) {
        WhitelistDialog(
            title = Txt.GROUP_TOOL_ALLOW,
            hint = Txt.GROUP_TOOL_ALLOW_HINT,
            available = remember(botId) {
                runCatching {
                    com.ajx.botforge.ai.tool.BuiltinTools.all().map { it.name to it.description.take(60) }
                }.getOrDefault(emptyList())
            },
            raw = toolAllow,
            onSave = { toolAllow = it; showToolPicker = false },
            onDismiss = { showToolPicker = false }
        )
    }
    if (showPluginPicker) {
        WhitelistDialog(
            title = Txt.GROUP_PLUGIN_ALLOW,
            hint = Txt.GROUP_PLUGIN_ALLOW_HINT,
            available = remember(botId) {
                runCatching {
                    com.ajx.botforge.plugin.PluginRegistry.groups().map {
                        it.id to (it.name + (if (it.description.isNotBlank()) "：" + it.description.take(50) else ""))
                    }
                }.getOrDefault(emptyList())
            },
            raw = pluginAllow,
            onSave = { pluginAllow = it; showPluginPicker = false },
            onDismiss = { showPluginPicker = false }
        )
    }
    if (showLeaveConfirm) {
        ConfirmDialog(
            title = Txt.EDIT_LEAVE_TITLE,
            message = Txt.EDIT_LEAVE_MESSAGE,
            confirmText = Txt.EDIT_LEAVE_DISCARD,
            dismissText = Txt.EDIT_LEAVE_KEEP_EDITING,
            danger = true,
            onConfirm = {
                showLeaveConfirm = false
                onDismiss()
            },
            onDismiss = { showLeaveConfirm = false }
        )
    }
}

fun replySubLabel(chance: Int): String = when {
    chance <= 0 -> Txt.GROUP_REPLY_SUB_MUTED
    chance <= 10 -> Txt.GROUP_REPLY_SUB_RARE
    chance <= 30 -> Txt.GROUP_REPLY_SUB_LOW
    chance <= 50 -> Txt.GROUP_REPLY_SUB_HALF
    chance < 100 -> Txt.GROUP_REPLY_SUB_MOST
    else -> Txt.GROUP_REPLY_SUB_ALL
}

/** 白名单在 UI 里就是一行，点开是带勾的列表；存回去仍是逗号分隔字符串。 */
@Composable
private fun WhitelistRow(label: String, value: String, hint: String, onClick: () -> Unit) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = Spacing.xs)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = label, color = c.textHigh, fontSize = FontSize.body)
            Spacer(Modifier.weight(1f))
            Text(
                text = whitelistSummary(value),
                color = c.textMid,
                fontSize = FontSize.caption
            )
        }
        Text(
            text = hint,
            color = c.textLow,
            fontSize = FontSize.caption,
            lineHeight = LineHeight.normal
        )
    }
}

internal fun whitelistKeys(raw: String): List<String> =
    raw.split(',', '，', ' ', '\n').map { it.trim() }.filter { it.isNotEmpty() }

internal fun whitelistSummary(raw: String): String {
    val keys = whitelistKeys(raw)
    if (keys.isEmpty() || keys.contains("*")) return Txt.GROUP_TOOLS_ALL
    return String.format(Locale.US, Txt.GROUP_TOOLS_SELECTED_FMT, keys.size)
}

/** 多选白名单面板。全选或一个不选都存空串，表示不限。 */
@Composable
private fun WhitelistDialog(
    title: String,
    hint: String,
    available: List<Pair<String, String>>,
    raw: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = botColors
    val selected = whitelistKeys(raw)
    val all = selected.contains("*")
    val checked = remember(raw, available.size) {
        mutableStateMapOf<String, Boolean>().apply {
            available.forEach { put(it.first, all || selected.contains(it.first)) }
        }
    }
    val total = checked.values.count { it }

    BotDialog(onDismiss = onDismiss, title = title) {
        Text(
            text = hint,
            color = c.textLow,
            fontSize = FontSize.caption,
            lineHeight = LineHeight.normal
        )
        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = if (total == 0) Txt.GROUP_TOOLS_ALL
            else String.format(Locale.US, Txt.GROUP_TOOLS_SELECTED_FMT, total),
            color = c.textMid,
            fontSize = FontSize.caption
        )
        Spacer(Modifier.height(Spacing.sm))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 340.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (available.isEmpty()) {
                Text(text = Txt.GROUP_TOOLS_EMPTY, color = c.textLow, fontSize = FontSize.caption)
            }
            available.forEach { row ->
                val key = row.first
                val on = checked[key] == true
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { checked[key] = !on }
                        .padding(vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (on) "\u2611" else "\u2610",
                        color = if (on) c.textHigh else c.textLow,
                        fontSize = FontSize.body
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Column {
                        Text(text = key, color = c.textHigh, fontSize = FontSize.body)
                        if (row.second.isNotBlank()) {
                            Text(
                                text = row.second,
                                color = c.textLow,
                                fontSize = FontSize.caption,
                                lineHeight = LineHeight.normal
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(Spacing.md))
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            SmallButton(text = Txt.CANCEL, onClick = onDismiss)
            Spacer(Modifier.width(Spacing.sm))
            SmallButton(
                text = Txt.SAVE,
                primary = true,
                onClick = {
                    val picked = available.map { it.first }.filter { checked[it] == true }
                    onSave(if (picked.isEmpty() || picked.size == available.size) "" else picked.joinToString(","))
                }
            )
        }
    }
}

@Composable
private fun PickRow(label: String, value: String, onClick: () -> Unit) {
    val c = botColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = c.textHigh, fontSize = FontSize.body)
        Spacer(Modifier.weight(1f))
        Text(text = value, color = c.textMid, fontSize = FontSize.caption)
    }
}

@Composable
private fun SpeechPreviewLine(
    enabled: Boolean,
    requireAt: Boolean,
    replyChance: Int,
    quietRange: String
) {
    val c = botColors
    val quietNote = if (QuietRange.minutesOf(quietRange) > 0) {
        String.format(Txt.GROUP_SPEECH_PREVIEW_QUIET_SUFFIX, quietRange)
    } else {
        ""
    }
    val verdict = when {
        !enabled -> Txt.GROUP_SPEECH_PREVIEW_OFF
        requireAt -> Txt.GROUP_SPEECH_PREVIEW_AT_ONLY
        replyChance <= 0 -> Txt.GROUP_SPEECH_PREVIEW_MUTED
        else -> Txt.GROUP_SPEECH_PREVIEW_AT +
            "，其余消息按「" + replyLevelLabel(replyChance) + "」" + quietNote
    }
    Text(
        text = String.format(Txt.GROUP_SPEECH_PREVIEW_FMT, "在吗", verdict),
        color = c.textLow,
        fontSize = FontSize.caption,
        lineHeight = LineHeight.normal
    )
}

@Composable
private fun ToggleLine(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    val c = botColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onChange(!checked) }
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
