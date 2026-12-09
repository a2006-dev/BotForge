package com.ajx.botforge.ui.screens

import android.content.Context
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ajx.botforge.ai.Memory
import com.ajx.botforge.data.Config
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.LoadingState
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.RiskConfirmSheet
import com.ajx.botforge.ui.components.RiskConfirmSpec
import com.ajx.botforge.ui.components.RiskLevel
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.components.StatusBadge
import com.ajx.botforge.ui.components.StatusTone
import com.ajx.botforge.ui.components.TextButton
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MemoryScreen(onBack: () -> Unit) {
    val c = botColors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var loading by remember { mutableStateOf(true) }
    var sessions by remember { mutableStateOf<List<MemSession>>(emptyList()) }
    var expandedKey by remember { mutableStateOf("") }
    var previews by remember { mutableStateOf<Map<String, List<Memory.Turn>>>(emptyMap()) }
    var previewLoading by remember { mutableStateOf("") }
    var pendingOne by remember { mutableStateOf<MemSession?>(null) }
    var pendingTurn by remember { mutableStateOf<PendingTurn?>(null) }
    var showClearAll by remember { mutableStateOf(false) }
    var reloadTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadTick) {
        loading = true
        val loaded = withContext(Dispatchers.IO) { scanSessions(ctx) }
        sessions = loaded
        loading = false
    }

    val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }
    val totalRounds = sessions.sumOf { it.rounds }
    val totalSize = sessions.sumOf { it.sizeBytes }
    val totalMessages = sessions.sumOf { it.messages }

    fun toggle(session: MemSession) {
        if (expandedKey == session.key) {
            expandedKey = ""
            return
        }
        expandedKey = session.key
        if (previews.containsKey(session.key)) return
        previewLoading = session.key
        scope.launch {
            val turns = withContext(Dispatchers.IO) {
                Memory.recent(ctx, session.key, PREVIEW_LIMIT)
            }
            previews = previews + (session.key to turns)
            previewLoading = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg0)
    ) {
        PageTopBar(
            title = Txt.TITLE_MEMORY,
            subtitle = Txt.MEM_SUBTITLE,
            onBack = onBack,
            actions = {
                SmallButton(text = Txt.MEM_REFRESH, onClick = { reloadTick++ })
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md)
        ) {
            Spacer(Modifier.height(Spacing.md))

            if (loading) {
                LoadingState(message = Txt.LOADING)
            } else if (sessions.isEmpty()) {
                EmptyState(
                    title = Txt.MEM_EMPTY_TITLE,
                    description = Txt.MEM_EMPTY_DESC,
                    icon = "◍"
                )
            } else {
                SummaryCard(
                    sessions = sessions.size,
                    rounds = totalRounds,
                    messages = totalMessages,
                    sizeText = fmtSize(totalSize)
                )

                val grouped = sessions
                    .groupBy { it.botId }
                    .toList()
                    .sortedBy { (_, list) -> list.first().botName }

                for ((_, list) in grouped) {
                    BotGroupSection(
                        botName = list.first().botName,
                        sessions = list,
                        expandedKey = expandedKey,
                        previews = previews,
                        previewLoading = previewLoading,
                        timeFmt = fmt,
                        onToggle = { toggle(it) },
                        onClear = { pendingOne = it },
                        onDeleteTurn = { s, index, turn ->
                            pendingTurn = PendingTurn(s, index, turn)
                        }
                    )
                }

                Spacer(Modifier.height(Spacing.lg))
                TextButton(
                    text = Txt.MEM_CLEAR_ALL,
                    color = c.danger,
                    onClick = { showClearAll = true }
                )
                Spacer(Modifier.height(Spacing.lg))
                Text(
                    text = Txt.MEM_LIMIT_HINT,
                    color = c.textLow,
                    fontSize = FontSize.caption,
                    lineHeight = LineHeight.normal
                )
                Spacer(Modifier.height(Spacing.xxl))
            }
        }
    }

    pendingTurn?.let { pending ->
        RiskConfirmSheet(
            spec = RiskConfirmSpec(
                level = RiskLevel.L2,
                action = "删除这条对话",
                consequence = "仅从本会话记忆里移除这一条，不影响其它会话。" +
                    "模型之后不再记得这条内容，删除后无法恢复。",
                facts = listOf(
                    Txt.MEM_FACT_BOT + "：" + pending.session.botName,
                    Txt.MEM_FACT_PEER + "：" + pending.session.peerLabel,
                    "第 " + (pending.index + 1) + " 条 · " +
                        (if (pending.turn.role == "user") Txt.MEM_ROLE_USER else Txt.MEM_ROLE_BOT),
                    pending.turn.content.replace("\n", " ").take(60)
                )
            ),
            onConfirm = {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        val all = Memory.load(ctx, pending.session.key)
                        val at = if (all.getOrNull(pending.index) == pending.turn) {
                            pending.index
                        } else {
                            all.indexOf(pending.turn)
                        }
                        if (at >= 0) Memory.deleteTurn(ctx, pending.session.key, at)
                    }
                    val turns = withContext(Dispatchers.IO) {
                        Memory.recent(ctx, pending.session.key, PREVIEW_LIMIT)
                    }
                    previews = if (turns.isEmpty()) {
                        previews - pending.session.key
                    } else {
                        previews + (pending.session.key to turns)
                    }
                    sessions = withContext(Dispatchers.IO) { scanSessions(ctx) }
                    pendingTurn = null
                }
            },
            onDismiss = { pendingTurn = null }
        )
    }

    pendingOne?.let { session ->
        RiskConfirmSheet(
            spec = RiskConfirmSpec(
                level = RiskLevel.L3,
                action = Txt.MEM_CLEAR_ONE,
                consequence = Txt.MEM_CLEAR_ONE_DESC,
                confirmWord = session.shortId,
                facts = listOf(
                    Txt.MEM_FACT_BOT + "：" + session.botName,
                    Txt.MEM_FACT_PEER + "：" + session.peerLabel,
                    String.format(
                        Locale.US,
                        Txt.MEM_FACT_LOST_FMT,
                        session.rounds,
                        session.messages,
                        fmtSize(session.sizeBytes)
                    )
                )
            ),
            onConfirm = {
                scope.launch {
                    withContext(Dispatchers.IO) { Memory.clear(ctx, session.key) }
                    previews = previews - session.key
                    expandedKey = ""
                    pendingOne = null
                    reloadTick++
                }
            },
            onDismiss = { pendingOne = null }
        )
    }

    if (showClearAll) {
        RiskConfirmSheet(
            spec = RiskConfirmSpec(
                level = RiskLevel.L4,
                action = Txt.MEM_CLEAR_ALL,
                consequence = Txt.MEM_CLEAR_ALL_DESC,
                confirmWord = Txt.MEM_CLEAR_ALL_WORD,
                facts = listOf(
                    String.format(Locale.US, Txt.MEM_FACT_ALL_SESSIONS_FMT, sessions.size),
                    String.format(Locale.US, Txt.MEM_FACT_ALL_ROUNDS_FMT, totalRounds),
                    String.format(Locale.US, Txt.MEM_FACT_ALL_SIZE_FMT, fmtSize(totalSize)),
                    Txt.MEM_FACT_ALL_SCOPE
                )
            ),
            onConfirm = {
                val keys = sessions.map { it.key }
                scope.launch {
                    withContext(Dispatchers.IO) {
                        for (k in keys) Memory.clear(ctx, k)
                    }
                    previews = emptyMap()
                    expandedKey = ""
                    showClearAll = false
                    reloadTick++
                }
            },
            onDismiss = { showClearAll = false }
        )
    }
}

@Composable
private fun BotGroupSection(
    botName: String,
    sessions: List<MemSession>,
    expandedKey: String,
    previews: Map<String, List<Memory.Turn>>,
    previewLoading: String,
    timeFmt: SimpleDateFormat,
    onToggle: (MemSession) -> Unit,
    onClear: (MemSession) -> Unit,
    onDeleteTurn: (MemSession, Int, Memory.Turn) -> Unit
) {
    SectionHeader(
        botName + " · " + String.format(Locale.US, Txt.MEM_BOT_COUNT_FMT, sessions.size)
    )
    for (session in sessions) {
        SessionCard(
            session = session,
            expanded = expandedKey == session.key,
            turns = previews[session.key].orEmpty(),
            previewLoading = previewLoading == session.key,
            timeText = if (session.lastTs > 0L) timeFmt.format(Date(session.lastTs)) else Txt.UNKNOWN,
            onToggle = { onToggle(session) },
            onClear = { onClear(session) },
            onDeleteTurn = { index, turn -> onDeleteTurn(session, index, turn) }
        )
        Spacer(Modifier.height(Spacing.sm))
    }
}

@Composable
private fun SummaryCard(sessions: Int, rounds: Int, messages: Int, sizeText: String) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.lg))
            .padding(Spacing.md)
    ) {
        Text(
            text = String.format(Locale.US, Txt.MEM_SUMMARY_FMT, sessions, rounds, sizeText),
            color = c.textHigh,
            fontSize = FontSize.bodyLarge,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = String.format(Locale.US, Txt.MEM_SUMMARY_SUB_FMT, messages),
            color = c.textLow,
            fontSize = FontSize.caption
        )
    }
}

@Composable
private fun SessionCard(
    session: MemSession,
    expanded: Boolean,
    turns: List<Memory.Turn>,
    previewLoading: Boolean,
    timeText: String,
    onToggle: () -> Unit,
    onClear: () -> Unit,
    onDeleteTurn: (Int, Memory.Turn) -> Unit
) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.lg))
            .padding(Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusBadge(
                text = if (session.isGroup) Txt.MEM_SCENE_GROUP else Txt.MEM_SCENE_C2C,
                tone = if (session.isGroup) StatusTone.Info else StatusTone.Neutral
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = session.peerLabel,
                color = c.textHigh,
                fontSize = FontSize.body,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(Spacing.sm))
            SmallButton(
                text = if (expanded) Txt.MEM_COLLAPSE else Txt.MEM_EXPAND,
                onClick = onToggle
            )
        }

        Spacer(Modifier.height(Spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = String.format(
                    Locale.US,
                    Txt.MEM_ROW_META_FMT,
                    session.rounds,
                    session.messages,
                    fmtSize(session.sizeBytes)
                ),
                color = c.textMid,
                fontSize = FontSize.small,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                text = Txt.CLEAR,
                color = c.danger,
                onClick = onClear
            )
        }
        Text(
            text = String.format(Txt.MEM_LAST_UPDATED_FMT, timeText),
            color = c.textLow,
            fontSize = FontSize.caption
        )
        Text(
            text = Txt.MEM_KEY_LABEL + "：" + session.key,
            color = c.textLow,
            fontSize = FontSize.micro,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (expanded) {
            Spacer(Modifier.height(Spacing.sm))
            MemDivider()
            Spacer(Modifier.height(Spacing.sm))
            if (previewLoading) {
                Text(
                    text = Txt.LOADING,
                    color = c.textLow,
                    fontSize = FontSize.small
                )
            } else if (turns.isEmpty()) {
                Text(
                    text = Txt.MEM_PREVIEW_EMPTY,
                    color = c.textLow,
                    fontSize = FontSize.small
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.bg3, RoundedCornerShape(Radius.sm))
                        .padding(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    val offset = maxOf(0, session.messages - turns.size)
                    for ((position, turn) in turns.withIndex()) {
                        TurnLine(
                            turn = turn,
                            index = offset + position,
                            onDelete = { at -> onDeleteTurn(at, turn) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TurnLine(
    turn: Memory.Turn,
    index: Int,
    onDelete: (Int) -> Unit
) {
    val c = botColors
    val isUser = turn.role == "user"
    val who = if (isUser && turn.speaker.isNotBlank()) turn.speaker else {
        if (isUser) Txt.MEM_ROLE_USER else Txt.MEM_ROLE_BOT
    }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(
            text = who,
            color = if (isUser) c.brand else c.success,
            fontSize = FontSize.micro,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(56.dp)
        )
        Text(
            text = turn.content.replace("\n", " "),
            color = c.textMid,
            fontSize = FontSize.small,
            lineHeight = LineHeight.normal,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(Spacing.xs))
        SmallButton(text = Txt.DELETE, onClick = { onDelete(index) })
    }
}

@Composable
private fun MemDivider() {
    val c = botColors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(Sizes.hairline)
            .background(c.line)
    )
}

private data class PendingTurn(
    val session: MemSession,
    val index: Int,
    val turn: Memory.Turn
)

private data class MemSession(
    val key: String,
    val botId: String,
    val botName: String,
    val isGroup: Boolean,
    val peerOpenId: String,
    val peerLabel: String,
    val messages: Int,
    val rounds: Int,
    val sizeBytes: Long,
    val lastTs: Long
) {
    val shortId: String get() = peerOpenId.takeLast(6)
}

private fun scanSessions(ctx: Context): List<MemSession> {
    val dir = File(ctx.filesDir, "mem")
    if (!dir.isDirectory) return emptyList()
    val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return emptyList()
    if (files.isEmpty()) return emptyList()

    val bots = runCatching { Config.loadBots() }.getOrElse { mutableListOf() }
    val out = ArrayList<MemSession>(files.size)

    for (f in files) {
        val key = f.name.removeSuffix(".json")
        val c2cIdx = key.indexOf("_c_")
        val grpIdx = key.indexOf("_g_")
        val isGroup: Boolean
        val idx: Int
        if (grpIdx >= 0 && (c2cIdx < 0 || grpIdx < c2cIdx)) {
            isGroup = true
            idx = grpIdx
        } else if (c2cIdx >= 0) {
            isGroup = false
            idx = c2cIdx
        } else {
            continue
        }
        val botId = key.substring(0, idx)
        val peer = key.substring(idx + 3)
        if (botId.isEmpty() || peer.isEmpty()) continue

        val bot = bots.firstOrNull { it.id == botId }
        val botName = bot?.name?.takeIf { it.isNotBlank() } ?: botId
        val note = if (isGroup) {
            bot?.groups?.firstOrNull { it.groupOpenId == peer }?.note.orEmpty()
        } else {
            ""
        }
        val peerLabel = when {
            note.isNotBlank() -> note
            isGroup -> Txt.MEM_SCENE_GROUP + " " + peer.takeLast(6)
            else -> Txt.MEM_SCENE_C2C + " " + peer.takeLast(6)
        }

        val turns = runCatching { Memory.load(ctx, key) }.getOrElse { mutableListOf() }
        val messages = turns.size
        val rounds = (messages + 1) / 2
        val turnTs = turns.lastOrNull()?.ts ?: 0L
        val lastTs = maxOf(f.lastModified(), turnTs)

        out.add(
            MemSession(
                key = key,
                botId = botId,
                botName = botName,
                isGroup = isGroup,
                peerOpenId = peer,
                peerLabel = peerLabel,
                messages = messages,
                rounds = rounds,
                sizeBytes = f.length(),
                lastTs = lastTs
            )
        )
    }
    return out.sortedWith(
        compareBy<MemSession> { it.botName }.thenByDescending { it.lastTs }
    )
}

private fun fmtSize(bytes: Long): String = when {
    bytes < 1024L -> bytes.toString() + " B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

private const val PREVIEW_LIMIT = 8
