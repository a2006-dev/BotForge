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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.GroupRegistry
import com.ajx.botforge.ui.components.BotDialog
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.FormField
import com.ajx.botforge.ui.components.OpenIdText
import com.ajx.botforge.ui.components.PageTopBar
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
    var refreshing by remember { mutableStateOf(false) }
    var configuredQuery by remember { mutableStateOf("") }
    var discoveredQuery by remember { mutableStateOf("") }
    var discoveredSort by remember { mutableStateOf(GroupSort.RECENT_ACTIVE) }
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
        scope.launch {
            try {
                val gs = repo.findBot(botId)?.groups.orEmpty().toMutableList()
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

    fun saveConfig(g: Config.GroupCfg) {
        val list = bot?.groups.orEmpty().map {
            if (it.groupOpenId == g.groupOpenId) g else it
        }
        scope.launch {
            try {
                repo.saveGroups(botId, list)
                reload()
            } catch (e: Exception) {
                error = e.message ?: Txt.SAVE_FAILED
            }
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
                groups = groups,
                seen = seen,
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
                onOpenMembers = { onOpenMembers(it) },
                onToggleEnabled = { saveConfig(it.copy(enabled = !it.enabled)) },
                onToggleRequireAt = { saveConfig(it.copy(requireAt = !it.requireAt)) }
            )

            DiscoveredGroupsBlock(
                seen = seen,
                groups = groups,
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

@Composable
private fun ConfiguredGroupsBlock(
    groups: List<Config.GroupCfg>,
    seen: List<GroupRegistry.SeenGroup>,
    query: String,
    onQueryChange: (String) -> Unit,
    onAdd: () -> Unit,
    onEdit: (Config.GroupCfg) -> Unit,
    onDelete: (Config.GroupCfg) -> Unit,
    onOpenMembers: (String) -> Unit,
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
                    group = g,
                    observed = seen.firstOrNull { it.groupOpenId == g.groupOpenId },
                    onOpenMembers = { onOpenMembers(g.groupOpenId) },
                    onEdit = { onEdit(g) },
                    onDelete = { onDelete(g) },
                    onToggleEnabled = { onToggleEnabled(g) },
                    onToggleRequireAt = { onToggleRequireAt(g) }
                )
                Spacer(Modifier.height(Spacing.sm))
            }
        }
    }
}

@Composable
private fun ConfiguredGroupCard(
    group: Config.GroupCfg,
    observed: GroupRegistry.SeenGroup?,
    onOpenMembers: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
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
            if (observed == null) {
                StatusBadge(text = Txt.GROUP_CONFIG_UNOBSERVED, tone = StatusTone.Neutral)
            } else if (left) {
                StatusBadge(text = Txt.GROUP_MEMBERSHIP_LEFT_LABEL, tone = StatusTone.Warning)
            }
        }

        Spacer(Modifier.height(Spacing.sm))
        ToggleLine(Txt.GROUP_TOGGLE_ENABLED, group.enabled, { onToggleEnabled() })
        ToggleLine(Txt.GROUP_TOGGLE_REQUIRE_AT, group.requireAt, { onToggleRequireAt() })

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
            SmallButton(text = Txt.EDIT, onClick = onEdit)
            SmallButton(text = Txt.MEMBER_ENTER, onClick = onOpenMembers)
            SmallButton(text = Txt.DELETE, onClick = onDelete)
        }
    }
}

@Composable
private fun DiscoveredGroupsBlock(
    seen: List<GroupRegistry.SeenGroup>,
    groups: List<Config.GroupCfg>,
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

        Spacer(Modifier.height(Spacing.xs))
        if (configured != null) {
            StatusBadge(text = Txt.GROUP_DISCOVERED_ADDED, tone = StatusTone.Neutral)
        } else {
            SmallButton(text = Txt.GROUP_DISCOVERED_ENABLE, primary = true, onClick = onEnable)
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
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    fun submit() {
        val oid = openId.trim()
        if (oid.isEmpty()) {
            error = Txt.GROUP_OPENID_REQUIRED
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
                    requireAt = requireAt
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