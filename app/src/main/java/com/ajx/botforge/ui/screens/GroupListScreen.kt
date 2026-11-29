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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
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

        DiscoveredGroupsBlock(
            seen = seen,
            groups = groups,
            refreshing = refreshing,
            onEnable = { enableSeenGroup(it) },
            onRefresh = { refreshSeen(silent = false) },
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
                        membership = seen.firstOrNull { it.groupOpenId == g.groupOpenId }
                            ?.membership ?: GroupRegistry.Membership.UNKNOWN,
                        onOpenMembers = { onOpenMembers(g.groupOpenId) },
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

@Composable
private fun DiscoveredGroupsBlock(
    seen: List<GroupRegistry.SeenGroup>,
    groups: List<Config.GroupCfg>,
    refreshing: Boolean,
    onEnable: (GroupRegistry.SeenGroup) -> Unit,
    onRefresh: () -> Unit,
    onClear: () -> Unit
) {
    val c = botColors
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
                    relativeTime(group.lastSeenAt),
                    sourceText(group.source)
                ),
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
        }
        if (group.hasLeft()) {
            StatusBadge(text = Txt.GROUP_MEMBERSHIP_LEFT_LABEL, tone = StatusTone.Warning)
        } else if (configured != null) {
            StatusBadge(text = Txt.GROUP_DISCOVERED_ADDED, tone = StatusTone.Neutral)
        } else {
            SmallButton(text = Txt.GROUP_DISCOVERED_ENABLE, primary = true, onClick = onEnable)
        }
    }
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
private fun GroupCard(
    group: Config.GroupCfg,
    membership: GroupRegistry.Membership,
    onOpenMembers: () -> Unit,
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
            if (membership == GroupRegistry.Membership.LEFT) {
                StatusBadge(text = Txt.GROUP_MEMBERSHIP_LEFT_LABEL, tone = StatusTone.Warning)
            }
        }

        if (membership == GroupRegistry.Membership.LEFT) {
            Spacer(Modifier.height(Spacing.sm))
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