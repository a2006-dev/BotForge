package com.ajx.botforge.ui.screens

import com.ajx.botforge.ui.text.Txt

import androidx.compose.foundation.background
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ajx.botforge.data.Config
import com.ajx.botforge.qq.ConfigApplyCoordinator
import com.ajx.botforge.ui.components.AppCard
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.ErrorState
import com.ajx.botforge.ui.components.LoadingState
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.PrimaryButton
import com.ajx.botforge.ui.components.RiskConfirmSheet
import com.ajx.botforge.ui.components.RiskConfirmSpec
import com.ajx.botforge.ui.components.RiskLevel
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.components.StatusBadge
import com.ajx.botforge.ui.components.StatusTone
import com.ajx.botforge.ui.components.TextButton
import com.ajx.botforge.ui.data.BotForgeRepository
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import com.ajx.botforge.ui.viewmodel.BotListViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BotListScreen(
    onBack: () -> Unit,
    onEdit: (String?) -> Unit,
    onGroups: (String) -> Unit
) {
    val c = botColors
    val vm: BotListViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val repo = remember { BotForgeRepository() }
    val scope = rememberCoroutineScope()
    var pendingDelete by remember { mutableStateOf<Config.Bot?>(null) }
    var pendingApply by remember { mutableStateOf<Config.Bot?>(null) }
    var revision by remember { mutableStateOf(0) }
    var notice by remember { mutableStateOf<String?>(null) }

    fun refreshAll() {
        vm.refresh()
        revision++
    }

    fun runApply(bot: Config.Bot) {
        scope.launch {
            val result = withContext(Dispatchers.IO) { ConfigApplyCoordinator.apply(bot.id) }
            notice = if (result.applied) Txt.APPLY_SAVED + " · " + result.detail
            else Txt.APPLY_FAILED_FMT.format(result.reason ?: Txt.APPLY_REASON_START_FAILED)
            refreshAll()
        }
    }

    fun toggleBot(bot: Config.Bot, enabled: Boolean) {
        scope.launch {
            try {
                withContext(Dispatchers.IO) { repo.setBotEnabled(bot.id, enabled) }
            } catch (e: Exception) {
                notice = e.message ?: Txt.SAVE_FAILED
                return@launch
            }
            val result = withContext(Dispatchers.IO) { ConfigApplyCoordinator.apply(bot.id) }
            notice = Txt.APPLY_SAVED + " · " + result.detail
            refreshAll()
        }
    }

    fun deleteBot(bot: Config.Bot) {
        scope.launch {
            try {
                withContext(Dispatchers.IO) { repo.deleteBot(bot.id) }
            } catch (e: Exception) {
                notice = e.message ?: Txt.SAVE_FAILED
                return@launch
            }
            val result = withContext(Dispatchers.IO) { ConfigApplyCoordinator.remove(bot.id) }
            notice = Txt.APPLY_DELETED_NOTICE +
                if (result.reason == Txt.APPLY_REASON_STOPPED_OLD) " · " + Txt.APPLY_STOPPED else ""
            refreshAll()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg1)
    ) {
        PageTopBar(
            title = Txt.DASH_SECTION_BOTS,
            subtitle = if (state.bots.isEmpty()) null else
                String.format(Txt.LIST_BOT_SUMMARY_FMT, state.bots.size, state.enabledCount),
            onBack = onBack,
            actions = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(text = Txt.APPLY_ALL, onClick = {
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { ConfigApplyCoordinator.applyAll() }
                            notice = if (result.applied) Txt.APPLY_SAVED + " · " + result.detail
                            else Txt.APPLY_FAILED_FMT.format(
                                result.reason ?: Txt.APPLY_REASON_SERVICE_IDLE
                            )
                            refreshAll()
                        }
                    })
                    TextButton(text = Txt.REFRESH, onClick = { vm.refresh() })
                }
            }
        )

        if (notice != null) {
            Text(
                text = notice!!,
                color = c.textMid,
                fontSize = FontSize.small,
                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)
            )
        }

        when {
            state.loading && state.bots.isEmpty() -> LoadingState()
            state.error != null && state.bots.isEmpty() ->
                ErrorState(message = state.error!!, onRetry = { vm.refresh() })
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                if (state.bots.isEmpty()) {
                    item {
                        EmptyState(
                            title = Txt.BOT_LIST_EMPTY_TITLE,
                            description = Txt.BOT_LIST_EMPTY_DESC,
                            icon = "＋"
                        )
                    }
                }

                items(state.bots, key = { it.id }) { bot ->
                    BotCard(
                        bot = bot,
                        revision = revision,
                        onEdit = { onEdit(bot.id) },
                        onGroups = { onGroups(bot.id) },
                        onToggle = { enabled -> toggleBot(bot, enabled) },
                        onApply = { pendingApply = bot },
                        onDelete = { pendingDelete = bot }
                    )
                }

                item {
                    Spacer(Modifier.height(Spacing.sm))
                    PrimaryButton(
                        text = Txt.DASH_EMPTY_BOT_ACTION,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onEdit(null) }
                    )
                }
            }
        }
    }

    pendingApply?.let { bot ->
        RiskConfirmSheet(
            spec = RiskConfirmSpec(
                level = RiskLevel.L2,
                action = Txt.APPLY_NOW,
                consequence = Txt.APPLY_IMPACT,
                facts = listOf(
                    "机器人「" + bot.name + "」将按当前已保存的配置重建连接",
                    Txt.APPLY_STALE_HINT
                )
            ),
            onConfirm = {
                runApply(bot)
                pendingApply = null
            },
            onDismiss = { pendingApply = null }
        )
    }

    pendingDelete?.let { bot ->
        RiskConfirmSheet(
            spec = RiskConfirmSpec(
                level = RiskLevel.L3,
                action = Txt.BOT_DELETE_TITLE,
                consequence = "机器人「" + bot.name + "」的整条配置会被从本地配置中永久移除，" +
                    "AppID、人设与模型绑定、全部群配置随之消失，无法恢复。",
                confirmWord = bot.name,
                facts = listOf(
                    String.format(
                        Txt.LIST_COUNT_GROUP_FMT,
                        bot.groups.size,
                        bot.groups.count { it.enabled }
                    ) + "，会一并删除",
                    "AppID、密钥占位、人设与模型绑定都随这条配置消失（保险箱里的旧密钥不会被清理）",
                    "聊天记忆文件不在此处删除，仍保留在本地",
                    Txt.APPLY_DELETE_FACT
                )
            ),
            onConfirm = {
                deleteBot(bot)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun BotCard(
    bot: Config.Bot,
    revision: Int,
    onEdit: () -> Unit,
    onGroups: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onApply: () -> Unit,
    onDelete: () -> Unit
) {
    val c = botColors
    val applyState = remember(bot, revision) { ConfigApplyCoordinator.stateOf(bot) }
    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = bot.name,
                    color = c.textHigh,
                    fontSize = FontSize.title,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    text = String.format(Txt.BOT_APPID_FMT, bot.appId),
                    color = c.textLow,
                    fontSize = FontSize.caption
                )
            }
            StatusBadge(
                text = if (bot.enabled) Txt.ENABLED else Txt.DISABLED,
                tone = if (bot.enabled) StatusTone.Success else StatusTone.Neutral
            )
        }

        Spacer(Modifier.height(Spacing.sm))

        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusBadge(text = Txt.APPLY_SAVED, tone = StatusTone.Success)
            Spacer(Modifier.width(Spacing.xs))
            when {
                !bot.enabled -> StatusBadge(
                    text = Txt.DISABLED,
                    tone = StatusTone.Neutral
                )
                applyState.running && !applyState.stale -> StatusBadge(
                    text = Txt.APPLY_APPLIED,
                    tone = StatusTone.Success
                )
                applyState.running -> StatusBadge(
                    text = Txt.APPLY_NOT_APPLIED,
                    tone = StatusTone.Warning
                )
                else -> StatusBadge(
                    text = Txt.APPLY_NOT_RUNNING,
                    tone = StatusTone.Neutral
                )
            }
        }

        Spacer(Modifier.height(Spacing.sm))

        val enabledGroups = bot.groups.count { it.enabled }
        Text(
            text = if (bot.groups.isEmpty()) Txt.BOT_NO_GROUP else
                String.format(Txt.LIST_COUNT_GROUP_FMT, bot.groups.size, enabledGroups),
            color = c.textMid,
            fontSize = FontSize.small
        )
        if (bot.groups.isNotEmpty() && applyState.running) {
            Spacer(Modifier.height(Spacing.xxs))
            Text(
                text = Txt.APPLY_GROUP_HINT,
                color = c.textLow,
                fontSize = FontSize.caption
            )
        }

        val missing = buildList {
            if (bot.personaId.isEmpty()) add(Txt.LABEL_PERSONA)
            if (bot.modelId.isEmpty()) add(Txt.LABEL_MODEL)
        }
        if (missing.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.xs))
            StatusBadge(
                text = Txt.NOT_BOUND + missing.joinToString("、"),
                tone = StatusTone.Warning
            )
        }

        if (applyState.stale) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = Txt.APPLY_STALE_HINT,
                color = c.textMid,
                fontSize = FontSize.caption
            )
        }

        if ((bot.enabled || applyState.running) && (applyState.stale || !applyState.running)) {
            Spacer(Modifier.height(Spacing.xs))
            SmallButton(text = Txt.APPLY_NOW, onClick = onApply)
        }

        Spacer(Modifier.height(Spacing.md))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SmallButton(text = Txt.EDIT, primary = true, onClick = onEdit)
            Spacer(Modifier.width(Spacing.sm))
            SmallButton(text = Txt.BOT_MANAGE_GROUP, onClick = onGroups)
            Spacer(Modifier.width(Spacing.sm))
            SmallButton(
                text = if (bot.enabled) Txt.DISABLE else Txt.ENABLE,
                onClick = { onToggle(!bot.enabled) }
            )
            Box(modifier = Modifier.weight(1f))
            TextButton(text = Txt.DELETE, color = c.danger, onClick = onDelete)
        }
    }
}
