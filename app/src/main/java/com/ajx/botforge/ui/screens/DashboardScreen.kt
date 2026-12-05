package com.ajx.botforge.ui.screens

import com.ajx.botforge.qq.BotConnState
import com.ajx.botforge.ui.text.Txt

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ajx.botforge.data.AuthStore
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.ui.components.AttentionCard
import com.ajx.botforge.ui.components.AttentionIssue
import com.ajx.botforge.ui.components.BotStatus
import com.ajx.botforge.ui.components.HeroMetric
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.PrimaryButton
import com.ajx.botforge.ui.components.RiskConfirmSheet
import com.ajx.botforge.ui.components.RiskConfirmSpec
import com.ajx.botforge.ui.components.RiskLevel
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.SecondaryButton
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.components.StatusBadge
import com.ajx.botforge.ui.components.StatusHero
import com.ajx.botforge.ui.components.StatusTone
import com.ajx.botforge.ui.components.TopBarMoreAction
import com.ajx.botforge.ui.data.DashboardStore
import com.ajx.botforge.ui.data.Onboarding
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    onOpenBots: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenPermissions: () -> Unit,
    onToggleService: () -> Unit,
    onRequestPermissions: () -> Unit
) {
    val c = botColors
    val state by DashboardStore.state.collectAsState()
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        DashboardStore.install()
        onDispose {  }
    }

    // 每次回到首页都重读静态数据，否则测试完连通性再回来，令牌统计还是旧的
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            withContext(Dispatchers.IO) { DashboardStore.refreshStatic() }
        }
    }

    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            tick++
        }
    }

    LaunchedEffect(tick) {
        if (tick > 0) DashboardStore.refreshUsage()
        if (tick > 0 && tick % 30 == 0) DashboardStore.refreshBots()
    }

    val showOnboarding = remember { Onboarding.shouldShow(com.ajx.botforge.App.instance) }
    var stopSpec by remember { mutableStateOf<RiskConfirmSpec?>(null) }

    Column(modifier = Modifier.fillMaxSize().background(c.bg1)) {
        PageTopBar(
            title = "BotForge",
            subtitle = Txt.DASH_CONSOLE_SUBTITLE,
            showBack = false,
            actions = {
                TopBarMoreAction(onClick = onOpenAbout)
            }
        )

        if (showOnboarding) {
            OnboardingContent(
                onOpenBots = onOpenBots,
                onOpenModels = onOpenModels,
                onRequestPermissions = onRequestPermissions,
                onDone = onOpenBots
            )
        } else LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = Spacing.lg, end = Spacing.lg,
                top = Spacing.lg, bottom = Spacing.xxl
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            item {
                StatusHero(
                    status = state.heroStatus,
                    subtitle = state.heroSubtitle,
                    metrics = heroMetrics(state, tick)
                )
            }

            val issues = attentionIssues(state)
            if (issues.isNotEmpty()) {
                item {
                    AttentionCard(
                        issues = issues,
                        onIssueClick = { issue ->
                            when (issue.route) {
                                "permission" -> onOpenPermissions()
                                "logs" -> onOpenLogs()
                                "bots" -> onOpenBots()
                                else -> onOpenSettings()
                            }
                        }
                    )
                }
            }

            item {
                val running = state.serviceRunning
                PrimaryButton(
                    text = if (running) Txt.DASH_ACTION_STOP else Txt.DASH_ACTION_START,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (running) {
                            stopSpec = RiskConfirmSpec(
                                level = RiskLevel.L2,
                                action = Txt.DASH_ACTION_STOP,
                                consequence = Txt.DASH_STOP_CONSEQUENCE,
                                facts = listOf(
                                    String.format(Txt.DASH_FACT_ONLINE_FMT, state.summary.online),
                                    String.format(
                                        Txt.DASH_FACT_UPTIME_FMT,
                                        uptimeText(0, 0, state.uptimeMillis)
                                    )
                                )
                            )
                        } else {
                            onToggleService()
                        }
                    }
                )
            }

            item {
                SectionHeader(
                    String.format(Txt.DASH_SECTION_BOTS_FMT, state.bots.size, state.summary.loaded)
                )
            }
            if (state.bots.isEmpty()) {
                item {
                    EmptyBotCard(
                        onAdd = onOpenBots,
                        onPermissions = onRequestPermissions
                    )
                }
            } else {
                items(state.bots, key = { it.botId }) { bot ->
                    val cfg = remember(state.bots, tick) {
                        Config.loadBots().firstOrNull { it.id == bot.botId }
                    }
                    BotCard(
                        name = bot.botName.ifEmpty { cfg?.name ?: Txt.DASH_UNTITLED },
                        appId = cfg?.appId.orEmpty(),
                        tone = when {
                            bot.state == BotConnState.CONNECTED -> StatusTone.Success
                            bot.state == BotConnState.CONNECTING ||
                                bot.state == BotConnState.AUTHENTICATING ||
                                bot.state == BotConnState.RECONNECTING ->
                                StatusTone.Warning
                            bot.lastError != null -> StatusTone.Danger
                            else -> StatusTone.Neutral
                        },
                        statusText = botStateText(bot.state),
                        heartbeatText = heartbeatText(bot.heartbeatInterval, bot.ackLatency),
                        uptimeText = uptimeText(bot.connectedAt, tick),
                        reconnectCount = bot.reconnectCount,
                        lastError = bot.lastError,
                        onClick = onOpenBots
                    )
                }
            }

            item {
                val hasOwner = remember(tick) { AuthStore.hasOwner }
                val admins = remember(tick) { AuthStore.admins() }
                AuthSummaryCard(
                    hasOwner = hasOwner,
                    ownerMasked = if (hasOwner) AuthStore.mask(AuthStore.ownerOpenId) else "",
                    adminCount = admins.size,
                    onClick = onOpenPermissions
                )
            }

            item {
                SectionHeader(Txt.DASH_SECTION_EVENTS)
            }
            if (state.events.isEmpty()) {
                item {
                    Text(
                        text = Txt.DASH_EVENTS_EMPTY_HINT,
                        color = c.textLow,
                        fontSize = FontSize.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.bg2, RoundedCornerShape(Radius.lg))
                            .padding(Spacing.lg)
                    )
                }
            } else {
                itemsIndexed(state.events, key = { index, _ -> index }) { _, line ->
                    EventRow(line = line, onClick = onOpenLogs)
                }
            }

        }
    }

    val spec = stopSpec
    if (spec != null) {
        RiskConfirmSheet(
            spec = spec,
            onConfirm = {
                stopSpec = null
                DashboardStore.beginStop()
                onToggleService()
            },
            onDismiss = { stopSpec = null }
        )
    }
}


@Composable
private fun OnboardingContent(
    onOpenBots: () -> Unit,
    onOpenModels: () -> Unit,
    onRequestPermissions: () -> Unit,
    onDone: () -> Unit
) {
    val c = botColors
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = Spacing.lg, end = Spacing.lg,
            top = Spacing.xl, bottom = Spacing.xxl
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        item {
            Text(
                text = Txt.ONBOARD_TITLE,
                color = c.textHigh,
                fontSize = FontSize.display,
                fontWeight = FontWeight.SemiBold
            )
        }
        item {
            Text(
                text = Txt.ONBOARD_DESC,
                color = c.textMid,
                fontSize = FontSize.body,
                lineHeight = com.ajx.botforge.ui.theme.LineHeight.relaxed
            )
        }
        item {
            GuideStep(
                index = 1,
                title = Txt.ONBOARD_STEP1_TITLE,
                body = Txt.ONBOARD_STEP1_DESC,
                actionText = Txt.ONBOARD_STEP1_ACTION,
                onClick = onOpenBots
            )
        }
        item {
            GuideStep(
                index = 2,
                title = Txt.ONBOARD_STEP2_TITLE,
                body = Txt.ONBOARD_STEP2_DESC,
                actionText = Txt.ONBOARD_STEP2_ACTION,
                onClick = onOpenModels
            )
        }
        item {
            GuideStep(
                index = 3,
                title = Txt.ONBOARD_STEP3_TITLE,
                body = Txt.ONBOARD_STEP3_DESC,
                actionText = Txt.DASH_ONBOARD_CHECK_PERM,
                onClick = onRequestPermissions
            )
        }
        item {
            SecondaryButton(
                text = Txt.DASH_ONBOARD_SKIP,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    Onboarding.markDone()
                    onDone()
                }
            )
        }
    }
}

@Composable
private fun GuideStep(
    index: Int,
    title: String,
    body: String,
    actionText: String,
    onClick: () -> Unit
) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.lg))
            .padding(Spacing.lg)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(c.brandGhost, RoundedCornerShape(Radius.full)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = index.toString(),
                    color = c.brand,
                    fontSize = FontSize.small,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = title,
                color = c.textHigh,
                fontSize = FontSize.bodyLarge,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = body,
            color = c.textMid,
            fontSize = FontSize.small,
            lineHeight = com.ajx.botforge.ui.theme.LineHeight.normal
        )
        Spacer(Modifier.height(Spacing.md))
        SmallButton(text = actionText, primary = true, onClick = onClick)
    }
}


@Composable
private fun EmptyBotCard(onAdd: () -> Unit, onPermissions: () -> Unit) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.lg))
            .padding(Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = "○", color = c.textLow, fontSize = FontSize.display)
        Spacer(Modifier.height(Spacing.md))
        Text(
            text = Txt.DASH_BOTS_EMPTY_TITLE,
            color = c.textHigh,
            fontSize = FontSize.bodyLarge,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = Txt.DASH_EMPTY_BOT_DESC,
            color = c.textMid,
            fontSize = FontSize.small,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(Spacing.lg))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            SmallButton(text = Txt.DASH_EMPTY_BOT_ACTION, primary = true, onClick = onAdd)
            SmallButton(text = Txt.DASH_EMPTY_BOT_PERM, onClick = onPermissions)
        }
    }
}

@Composable
private fun BotCard(
    name: String,
    appId: String,
    tone: StatusTone,
    statusText: String,
    heartbeatText: String,
    uptimeText: String,
    reconnectCount: Int,
    lastError: String?,
    onClick: () -> Unit
) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.lg))
            .clickable(onClick = onClick)
            .padding(Spacing.lg)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = name,
                color = c.textHigh,
                fontSize = FontSize.bodyLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            StatusBadge(text = statusText, tone = tone)
        }
        if (appId.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = String.format(Txt.BOT_APPID_FMT, appId),
                color = c.textLow,
                fontSize = FontSize.caption
            )
        }
        Spacer(Modifier.height(Spacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            MiniStat(Txt.BOT_LABEL_HEARTBEAT, heartbeatText)
            MiniStat(Txt.BOT_STATE_ONLINE, uptimeText)
            MiniStat(Txt.BOT_LABEL_RECONNECT, String.format(Txt.DASH_TIMES_FMT, reconnectCount))

        }
        if (!lastError.isNullOrBlank()) {
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = lastError,
                color = c.danger,
                fontSize = FontSize.caption,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    val c = botColors
    Column {
        Text(text = label, color = c.textLow, fontSize = FontSize.caption)
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            color = c.textMid,
            fontSize = FontSize.small,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun AuthSummaryCard(
    hasOwner: Boolean,
    ownerMasked: String,
    adminCount: Int,
    onClick: () -> Unit
) {
    val c = botColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (hasOwner) c.bg2 else c.warningGhost, RoundedCornerShape(Radius.lg))
            .border(
                Sizes.hairline,
                if (hasOwner) c.line else c.warning.copy(alpha = 0.3f),
                RoundedCornerShape(Radius.lg)
            )
            .clickable(onClick = onClick)
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (hasOwner) Txt.AUTH_OWNER_BOUND else Txt.AUTH_OWNER_NONE,
                color = if (hasOwner) c.textHigh else c.warning,
                fontSize = FontSize.body,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (hasOwner) String.format(Txt.AUTH_OWNER_SUMMARY, "$ownerMasked", adminCount)
                else Txt.AUTH_OWNER_NONE_HINT,
                color = c.textLow,
                fontSize = FontSize.caption
            )
        }
        Text(text = "›", color = c.textLow, fontSize = FontSize.title)
    }
}

@Composable
private fun EventRow(line: Logger.Line, onClick: () -> Unit) {
    val c = botColors
    val tone = when (line.level) {
        Logger.LEVEL_ERROR -> c.danger
        Logger.LEVEL_WARN -> c.warning
        else -> c.textLow
    }
    val levelMark = when (line.level) {
        Logger.LEVEL_ERROR -> "E"
        Logger.LEVEL_WARN -> "W"
        else -> "I"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.md))
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = line.time,
            color = c.textLow,
            fontSize = FontSize.micro,
            modifier = Modifier.width(56.dp)
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = "[$levelMark]",
            color = tone,
            fontSize = FontSize.micro,
            modifier = Modifier.width(56.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = line.text,
            color = c.textMid,
            fontSize = FontSize.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}


private fun summaryLine(state: com.ajx.botforge.ui.data.DashboardState): String {
    val s = state.summary
    return when {
        !state.serviceRunning -> Txt.DASH_SUMMARY_STOPPED
        s.loaded == 0 -> Txt.DASH_SUMMARY_NO_BOT
        s.online == 0 -> String.format(Txt.DASH_SUMMARY_CONNECTING_FMT, s.loaded)
        s.online == s.loaded -> String.format(Txt.DASH_SUMMARY_ONLINE_FMT, s.online)
        else -> String.format(
            Txt.DASH_SUMMARY_PARTIAL_FMT, s.online, s.loaded, s.loaded - s.online
        )
    }
}

private fun heroMetrics(
    state: com.ajx.botforge.ui.data.DashboardState,
    tick: Int
): List<HeroMetric> {
    val list = mutableListOf<HeroMetric>()
    val uptime = state.uptimeMillis
    list += HeroMetric(Txt.DASH_METRIC_UPTIME, if (uptime > 0) uptimeText(0, 0, uptime) else "—")
    val last = state.lastEventTime
    list += HeroMetric(Txt.DASH_SECTION_EVENTS, last ?: "—")
    list += HeroMetric(
        Txt.DASH_METRIC_DISCONNECT,
        String.format(Txt.DASH_TIMES_FMT, state.totalReconnects)
    )
    val u = state.usage
    list += HeroMetric(
        Txt.DASH_METRIC_TOKENS,
        if (u.calls == 0L) "—" else String.format(Txt.DASH_TOKENS_FMT, u.total)
    )
    if (u.calls > 0L) {
        list += HeroMetric(
            Txt.DASH_METRIC_TOKEN_DETAIL,
            String.format(Txt.DASH_TOKEN_DETAIL_FMT, u.input, u.cachedInput, u.output, u.reasoning)
        )
    }
    return list
}

private fun attentionIssues(
    state: com.ajx.botforge.ui.data.DashboardState
): List<AttentionIssue> {
    val out = mutableListOf<AttentionIssue>()
    val abnormal = state.abnormalBots
    if (abnormal.isNotEmpty()) {
        out += AttentionIssue(
            text = String.format(Txt.DASH_ISSUE_ABNORMAL_FMT, abnormal.size) +
                abnormal.joinToString("、") { it.botName.ifEmpty { it.botId } },
            route = "logs"
        )
    }
    if (state.summary.error > 0) {
        out += AttentionIssue(
            text = String.format(Txt.DASH_ISSUE_ERROR_LOG_FMT, state.summary.error),
            route = "logs"
        )
    }
    if (!state.serviceRunning && state.summary.loaded > 0) {
        out += AttentionIssue(
            text = String.format(Txt.DASH_ISSUE_STOPPED_FMT, state.summary.loaded),
            route = "bots"
        )
    }
    return out
}

private fun botStateText(state: BotConnState): String = when (state) {
    BotConnState.CONNECTED -> Txt.BOT_STATE_ONLINE
    BotConnState.CONNECTING -> Txt.BOT_STATE_CONNECTING
    BotConnState.AUTHENTICATING -> Txt.BOT_STATE_AUTHENTICATING
    BotConnState.RECONNECTING -> Txt.BOT_STATE_RECONNECTING
    BotConnState.STOPPED -> Txt.BOT_STATE_STOPPED
    BotConnState.ERROR -> Txt.BOT_STATE_ERROR
}

private fun heartbeatText(intervalMs: Long, ackLatency: Long): String {
    val sb = StringBuilder()
    if (intervalMs > 0) sb.append("${intervalMs / 1000}s")
    if (ackLatency >= 0) {
        if (sb.isNotEmpty()) sb.append(" · ")
        sb.append(if (ackLatency < 1000) "${ackLatency}ms" else "${ackLatency / 1000}s")
    }
    return if (sb.isEmpty()) "—" else sb.toString()
}

private fun uptimeText(connectedAt: Long, tick: Int, override: Long = 0L): String {
    val ms = if (override > 0) override else {
        if (connectedAt <= 0L) 0L else System.currentTimeMillis() - connectedAt
    }
    if (ms <= 0) return "—"
    val sec = ms / 1000
    val d = sec / 86400
    val h = (sec % 86400) / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return when {
        d > 0 -> String.format(Txt.DASH_UPTIME_DH_FMT, d, h)
        h > 0 -> String.format(Txt.DASH_UPTIME_HM_FMT, h, m)
        m > 0 -> String.format(Txt.DASH_UPTIME_MS_FMT, m, s)
        else -> String.format(Txt.DASH_UPTIME_S_FMT, s)
    }
}

internal fun clockText(now: Long = System.currentTimeMillis()): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(now))