package com.ajx.botforge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ajx.botforge.ai.tool.PackageRegistry
import com.ajx.botforge.data.AuditStore
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.LoadingState
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.components.StatusBadge
import com.ajx.botforge.ui.components.StatusTone
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AuditLogScreen(onBack: () -> Unit) {
    val c = botColors

    var loading by remember { mutableStateOf(true) }
    var rows by remember { mutableStateOf<List<AuditRow>>(emptyList()) }
    var filter by remember { mutableStateOf(AuditFilter.All) }
    var expandedId by remember { mutableStateOf("") }
    var reloadTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadTick) {
        loading = true
        val loaded = withContext(Dispatchers.IO) {
            AuditStore.recent(LOAD_LIMIT)
                .mapIndexed { index, obj -> obj.toAuditRow(index) }
                .filter { it.isValid }
        }
        rows = loaded
        loading = false
    }

    val allowCount = rows.count { it.isAllow }
    val askCount = rows.count { it.isAsk }
    val denyCount = rows.count { it.isDeny }
    val shown = when (filter) {
        AuditFilter.All -> rows
        AuditFilter.Allow -> rows.filter { it.isAllow }
        AuditFilter.Ask -> rows.filter { it.isAsk }
        AuditFilter.Deny -> rows.filter { it.isDeny }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg0)
    ) {
        PageTopBar(
            title = Txt.TITLE_AUDIT,
            subtitle = String.format(Locale.US, Txt.AUDIT_SUBTITLE_FMT, rows.size),
            onBack = onBack,
            actions = {
                SmallButton(
                    text = Txt.REFRESH,
                    onClick = { reloadTick++ }
                )
            }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            AuditFilterChip(
                label = String.format(Locale.US, Txt.AUDIT_FILTER_ALL_FMT, rows.size),
                selected = filter == AuditFilter.All
            ) { filter = AuditFilter.All }
            AuditFilterChip(
                label = String.format(Locale.US, Txt.AUDIT_FILTER_ALLOW_FMT, allowCount),
                selected = filter == AuditFilter.Allow
            ) { filter = AuditFilter.Allow }
            AuditFilterChip(
                label = String.format(Locale.US, Txt.AUDIT_FILTER_ASK_FMT, askCount),
                selected = filter == AuditFilter.Ask
            ) { filter = AuditFilter.Ask }
            AuditFilterChip(
                label = String.format(Locale.US, Txt.AUDIT_FILTER_DENY_FMT, denyCount),
                selected = filter == AuditFilter.Deny
            ) { filter = AuditFilter.Deny }
        }

        if (loading) {
            LoadingState(message = Txt.LOADING)
        } else if (shown.isEmpty()) {
            EmptyState(
                title = if (rows.isEmpty()) Txt.AUDIT_EMPTY_TITLE else Txt.AUDIT_EMPTY_FILTER_TITLE,
                description = if (rows.isEmpty()) Txt.AUDIT_EMPTY_DESC else Txt.AUDIT_EMPTY_FILTER_DESC,
                icon = "▦"
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Spacing.md,
                    end = Spacing.md,
                    bottom = Spacing.xxl
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                items(shown) { row ->
                    AuditRecordCard(
                        row = row,
                        expanded = expandedId == row.id,
                        onToggle = {
                            expandedId = if (expandedId == row.id) "" else row.id
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AuditRecordCard(
    row: AuditRow,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val c = botColors
    val tone = row.stateTone
    var argsOpen by remember(row.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(Sizes.hairline, if (expanded) tone.fg.copy(alpha = 0.4f) else c.line, RoundedCornerShape(Radius.lg))
            .clickable(onClick = onToggle)
            .padding(Spacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = row.timeText,
                color = c.textLow,
                fontSize = FontSize.micro,
                fontFamily = FontFamily.Monospace
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = row.toolOrCmd.ifBlank { Txt.AUDIT_UNKNOWN_TOOL },
                color = c.textHigh,
                fontSize = FontSize.body,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(Spacing.sm))
            StatusBadge(text = row.stateText, tone = tone)
        }

        Spacer(Modifier.height(Spacing.xs))

        Text(
            text = String.format(Locale.US, Txt.AUDIT_PURPOSE_FMT, row.purpose),
            color = c.textMid,
            fontSize = FontSize.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(Spacing.xs))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = row.sourceText,
                color = c.textMid,
                fontSize = FontSize.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = String.format(Locale.US, Txt.AUDIT_COST_FMT, row.durationMs),
                color = c.textLow,
                fontSize = FontSize.caption,
                fontFamily = FontFamily.Monospace
            )
            Spacer(Modifier.width(Spacing.sm))
            if (row.decision != null) {
                Text(
                    text = row.decisionLabel,
                    color = tone.fg,
                    fontSize = FontSize.caption,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        if (row.state == AuditStore.ExecutionState.FAILED && row.error.isNotBlank()) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = String.format(Locale.US, Txt.AUDIT_REASON_FMT, row.error),
                color = c.danger,
                fontSize = FontSize.caption,
                fontFamily = FontFamily.Monospace,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (row.argsDigest.isNotBlank()) {
            Spacer(Modifier.height(Spacing.xs))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { argsOpen = !argsOpen },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = (if (argsOpen) "▾ " else "▸ ") +
                        if (argsOpen) Txt.AUDIT_ARGS_HIDE else Txt.AUDIT_ARGS_SHOW,
                    color = c.brand,
                    fontSize = FontSize.caption
                )
            }
            if (argsOpen) {
                Spacer(Modifier.height(Spacing.xxs))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.bg1, RoundedCornerShape(Radius.sm))
                        .padding(Spacing.sm)
                ) {
                    Text(
                        text = row.argsDigest,
                        color = c.textMid,
                        fontSize = FontSize.micro,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        if (expanded) {
            Spacer(Modifier.height(Spacing.sm))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Sizes.hairline)
                    .background(c.line)
            )
            Spacer(Modifier.height(Spacing.sm))

            AuditMetaLine(label = Txt.AUDIT_LABEL_STATE, value = row.stateText)
            AuditMetaLine(label = Txt.AUDIT_LABEL_PERMISSION, value = row.decisionLabel)
            AuditMetaLine(label = Txt.AUDIT_LABEL_PURPOSE, value = row.purpose)
            AuditMetaLine(label = Txt.AUDIT_LABEL_SCENE, value = row.sceneText)
            AuditMetaLine(label = Txt.AUDIT_LABEL_USER, value = row.userText)
            AuditMetaLine(label = Txt.AUDIT_LABEL_PACKAGE, value = row.packageText)
            AuditMetaLine(label = Txt.AUDIT_LABEL_EXIT, value = row.exitText)

            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = row.impactText,
                color = c.textMid,
                fontSize = FontSize.caption
            )

            if (row.error.isNotBlank()) {
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = row.error,
                    color = if (row.ok) c.textMid else c.danger,
                    fontSize = FontSize.caption,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun AuditMetaLine(label: String, value: String) {
    val c = botColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xxs),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = c.textMid,
            fontSize = FontSize.caption,
            modifier = Modifier.width(META_LABEL_WIDTH)
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = value,
            color = c.textHigh,
            fontSize = FontSize.caption,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun AuditFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = botColors
    Box(
        modifier = Modifier
            .background(
                if (selected) c.brandGhost else c.bg2,
                RoundedCornerShape(Radius.full)
            )
            .border(
                Sizes.hairline,
                if (selected) c.brand.copy(alpha = 0.5f) else c.line,
                RoundedCornerShape(Radius.full)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.xs)
    ) {
        Text(
            text = label,
            color = if (selected) c.brand else c.textMid,
            fontSize = FontSize.caption,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
        )
    }
}

private fun parseDecision(raw: String): AuditStore.Decision? =
    AuditStore.Decision.values().firstOrNull { it.name == raw }

internal fun auditDecisionText(decision: AuditStore.Decision?): String = when (decision) {
    AuditStore.Decision.ALLOW -> Txt.AUDIT_DECISION_ALLOW
    AuditStore.Decision.ALLOW_FAILED -> Txt.AUDIT_DECISION_ALLOW_FAILED
    AuditStore.Decision.ASK_OK -> Txt.AUDIT_DECISION_ASK_OK
    AuditStore.Decision.ASK_PENDING -> Txt.AUDIT_DECISION_ASK_PENDING
    AuditStore.Decision.ASK_DENY -> Txt.AUDIT_DECISION_ASK_DENY
    AuditStore.Decision.BLOCKED -> Txt.AUDIT_DECISION_BLOCKED
    null -> Txt.AUDIT_DECISION_UNKNOWN
}

internal fun executionStateText(state: AuditStore.ExecutionState): String = when (state) {
    AuditStore.ExecutionState.MODEL_REQUESTED -> Txt.AUDIT_STATE_MODEL_REQUESTED
    AuditStore.ExecutionState.AWAITING_OWNER -> Txt.AUDIT_STATE_AWAITING_OWNER
    AuditStore.ExecutionState.DENIED -> Txt.AUDIT_STATE_DENIED
    AuditStore.ExecutionState.RUNNING -> Txt.AUDIT_STATE_RUNNING
    AuditStore.ExecutionState.SUCCEEDED -> Txt.AUDIT_STATE_SUCCEEDED
    AuditStore.ExecutionState.FAILED -> Txt.AUDIT_STATE_FAILED
    AuditStore.ExecutionState.SEND_FAILED -> Txt.AUDIT_STATE_SEND_FAILED
}

internal fun executionStateTone(state: AuditStore.ExecutionState): StatusTone = when (state) {
    AuditStore.ExecutionState.MODEL_REQUESTED -> StatusTone.Neutral
    AuditStore.ExecutionState.AWAITING_OWNER -> StatusTone.Warning
    AuditStore.ExecutionState.DENIED -> StatusTone.Danger
    AuditStore.ExecutionState.RUNNING -> StatusTone.Info
    AuditStore.ExecutionState.SUCCEEDED -> StatusTone.Success
    AuditStore.ExecutionState.FAILED -> StatusTone.Danger
    AuditStore.ExecutionState.SEND_FAILED -> StatusTone.Warning
}

private fun JSONObject.toAuditRow(index: Int): AuditRow {
    val ts = optLong("ts", 0L)
    val tool = optString("tool", "")
    val decisionName = optString("decision", "")
    val decision = parseDecision(decisionName)
    val exitCode = if (isNull("exit")) null else optInt("exit", 0)
    val err = if (isNull("err")) "" else optString("err", "")

    return AuditRow(
        id = index.toString() + "_" + ts + "_" + tool,
        timestamp = ts,
        botId = optString("bot", ""),
        scene = optString("scene", ""),
        userOpenId = if (isNull("user")) "" else optString("user", ""),
        packageId = if (isNull("pkg")) "" else optString("pkg", ""),
        toolOrCmd = tool,
        argsDigest = optString("args", ""),
        decision = decision,
        exitCode = exitCode,
        durationMs = optLong("ms", 0L),
        error = err,
        state = AuditStore.stateOf(decision, exitCode, err),
        purpose = toolPurpose(tool),
        isValid = decisionName.isBlank() || decision != null
    )
}

private data class AuditRow(
    val id: String,
    val timestamp: Long,
    val botId: String,
    val scene: String,
    val userOpenId: String,
    val packageId: String,
    val toolOrCmd: String,
    val argsDigest: String,
    val decision: AuditStore.Decision?,
    val exitCode: Int?,
    val durationMs: Long,
    val error: String,
    val state: AuditStore.ExecutionState,
    val purpose: String,
    val isValid: Boolean
) {
    val timeText: String get() = AUDIT_TIME_FMT.format(Date(timestamp))

    val decisionLabel: String
        get() = auditDecisionText(decision)

    val stateText: String
        get() = executionStateText(state)

    val stateTone: StatusTone
        get() = executionStateTone(state)

    val isAsk: Boolean
        get() = decision == AuditStore.Decision.ASK_OK ||
            decision == AuditStore.Decision.ASK_PENDING ||
            decision == AuditStore.Decision.ASK_DENY

    val isAllow: Boolean
        get() = decision == AuditStore.Decision.ALLOW ||
            decision == AuditStore.Decision.ALLOW_FAILED

    val isDeny: Boolean
        get() = decision == AuditStore.Decision.BLOCKED

    val ok: Boolean
        get() = state == AuditStore.ExecutionState.SUCCEEDED

    val impactText: String
        get() = when (state) {
            AuditStore.ExecutionState.MODEL_REQUESTED -> Txt.AUDIT_IMPACT_MODEL_REQUESTED
            AuditStore.ExecutionState.AWAITING_OWNER -> Txt.AUDIT_IMPACT_AWAITING_OWNER
            AuditStore.ExecutionState.DENIED -> Txt.AUDIT_IMPACT_DENIED
            AuditStore.ExecutionState.RUNNING -> Txt.AUDIT_IMPACT_RUNNING
            AuditStore.ExecutionState.SUCCEEDED -> Txt.AUDIT_IMPACT_SUCCEEDED
            AuditStore.ExecutionState.FAILED -> Txt.AUDIT_IMPACT_FAILED
            AuditStore.ExecutionState.SEND_FAILED -> Txt.AUDIT_IMPACT_SEND_FAILED
        }

    val sourceText: String
        get() {
            val bot = botId.ifBlank { Txt.AUDIT_UNKNOWN_BOT }
            val tail = userOpenId.takeLast(6)
            return if (tail.isBlank()) {
                bot
            } else {
                String.format(Locale.US, Txt.AUDIT_SOURCE_FMT, bot, sceneText, tail)
            }
        }

    val sceneText: String get() = scene.ifBlank { Txt.UNKNOWN }

    val userText: String get() = userOpenId.ifBlank { Txt.AUDIT_NO_USER }

    val packageText: String get() = packageId.ifBlank { Txt.AUDIT_BUILTIN_PACKAGE }

    val exitText: String get() = exitCode?.toString() ?: Txt.AUDIT_NO_EXIT
}

private fun toolPurpose(toolName: String): String {
    if (toolName.isBlank()) return Txt.AUDIT_NO_PURPOSE
    val note = runCatching { PackageRegistry.findTool(toolName)?.second?.note }.getOrNull()
    return if (note.isNullOrBlank()) Txt.AUDIT_NO_PURPOSE else note
}

private enum class AuditFilter { All, Allow, Ask, Deny }

private const val LOAD_LIMIT = 300

private val META_LABEL_WIDTH = 64.dp

private val AUDIT_TIME_FMT = SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA)
