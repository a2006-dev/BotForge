package com.ajx.botforge.ui.screens

import com.ajx.botforge.ui.text.Txt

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.ajx.botforge.ai.Memory
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 一个会话的聊天记录。
 *
 * 数据来自本地记忆文件，只含机器人参与的轮次，不是平台侧的完整消息流。
 * 群聊按群维度存，所以这里展示的是该群与机器人的往来。
 */
@Composable
fun ChatHistoryScreen(
    botId: String,
    scene: String,
    targetId: String,
    title: String,
    onBack: () -> Unit
) {
    val c = botColors
    val ctx = LocalContext.current
    var turns by remember { mutableStateOf<List<Memory.Turn>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    val key = if (scene == "group") "${botId}_g_$targetId" else "${botId}_c_$targetId"

    LaunchedEffect(key) {
        loading = true
        turns = withContext(Dispatchers.IO) { Memory.load(ctx, key).toList() }
        loading = false
    }

    Column(modifier = Modifier.fillMaxSize().background(c.bg0)) {
        PageTopBar(title = title, subtitle = String.format(Txt.CHAT_HISTORY_COUNT_FMT, turns.size), onBack = onBack)
        if (loading) {
            EmptyState(title = Txt.CHAT_HISTORY_LOADING)
        } else if (turns.isEmpty()) {
            EmptyState(title = Txt.CHAT_HISTORY_EMPTY)
        } else {
            val shown = turns.takeLast(200)
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                reverseLayout = true
            ) {
                items(shown.reversed()) { turn ->
                    TurnBubble(turn)
                }
            }
        }
    }
}

@Composable
private fun TurnBubble(turn: Memory.Turn) {
    val c = botColors
    val mine = turn.role != "user"
    val who = when {
        !mine -> turn.speaker.ifBlank { Txt.CHAT_HISTORY_SOMEONE }
        else -> Txt.CHAT_HISTORY_BOT
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .background(
                    if (mine) c.brand.copy(alpha = 0.18f) else c.bg2,
                    RoundedCornerShape(Radius.md)
                )
                .padding(Spacing.sm)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = who, color = c.textLow, fontSize = FontSize.caption)
                Spacer(Modifier.width(Spacing.xs))
                Text(
                    text = SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date(turn.ts)),
                    color = c.textLow,
                    fontSize = FontSize.caption
                )
            }
            Spacer(Modifier.height(Spacing.xxs))
            Text(
                text = turn.content,
                color = c.textHigh,
                fontSize = FontSize.body,
                lineHeight = LineHeight.normal
            )
        }
    }
}
