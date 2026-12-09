package com.ajx.botforge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.ajx.botforge.data.Config
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.components.TextButton
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors

/** 模型与 AI：LLM / TTS / STT 三个供应商入口 + 功能模型分配。 */
@Composable
fun ModelHubScreen(
    onBack: () -> Unit,
    onOpenLlm: () -> Unit,
    onOpenTtsAccounts: () -> Unit,
    onOpenAssignment: () -> Unit
) {
    val c = botColors
    var llmOpen by remember { mutableStateOf(false) }
    var ttsOpen by remember { mutableStateOf(false) }
    var sttOpen by remember { mutableStateOf(false) }
    var assignOpen by remember { mutableStateOf(false) }

    var models by remember { mutableStateOf<List<Config.Model>>(emptyList()) }
    var ttsAccounts by remember { mutableStateOf<List<Config.TtsAccount>>(emptyList()) }
    var ttsBackend by remember { mutableStateOf("local") }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            Triple(Config.loadModels().toList(), Config.ttsAccounts(), Config.ttsBackend)
        }
        models = loaded.first
        ttsAccounts = loaded.second
        ttsBackend = loaded.third
    }

    Column(modifier = Modifier.fillMaxSize().background(c.bg1)) {
        PageTopBar(title = Txt.MODELHUB_TITLE, onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md, vertical = Spacing.md)
        ) {
            HubGroup(
                title = Txt.MODELHUB_LLM,
                subtitle = String.format(Txt.MODELHUB_LLM_FMT, models.size),
                action = Txt.MODELHUB_ADD,
                open = llmOpen,
                onToggle = { llmOpen = !llmOpen },
                onAction = onOpenLlm
            ) {
                if (models.isEmpty()) {
                    Text(
                        text = Txt.MODELHUB_LLM_EMPTY,
                        color = c.textLow,
                        fontSize = FontSize.caption
                    )
                }
                for (m in models) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenLlm)
                            .padding(vertical = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = m.name.ifBlank { m.model },
                                color = c.textHigh,
                                fontSize = FontSize.small,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = m.model + "  ·  " + m.type,
                                color = c.textLow,
                                fontSize = FontSize.caption
                            )
                        }
                        Text(
                            text = if (m.apiKey.isEmpty()) Txt.MODEL_KEY_MISSING else Txt.MODEL_KEY_SAVED,
                            color = if (m.apiKey.isEmpty()) c.warning else c.success,
                            fontSize = FontSize.caption
                        )
                    }
                }
            }

            Spacer(Modifier.height(Spacing.md))

            HubGroup(
                title = Txt.MODELHUB_TTS,
                subtitle = if (ttsBackend == "cloud") {
                    String.format(Txt.MODELHUB_TTS_FMT, ttsAccounts.size)
                } else {
                    Txt.MODELHUB_TTS_LOCAL
                },
                action = Txt.MODELHUB_ADD,
                open = ttsOpen,
                onToggle = { ttsOpen = !ttsOpen },
                onAction = onOpenTtsAccounts
            ) {
                Text(
                    text = Txt.MODELHUB_TTS_HINT,
                    color = c.textLow,
                    fontSize = FontSize.caption
                )
                if (ttsBackend == "cloud") {
                    Spacer(Modifier.height(Spacing.sm))
                    for (a in ttsAccounts) {
                        Text(
                            text = a.name,
                            color = c.textHigh,
                            fontSize = FontSize.small,
                            modifier = Modifier.padding(vertical = Spacing.xxs)
                        )
                    }
                }
            }

            Spacer(Modifier.height(Spacing.md))

            HubGroup(
                title = Txt.MODELHUB_STT,
                subtitle = Txt.MODELHUB_STT_STATE,
                open = sttOpen,
                onToggle = { sttOpen = !sttOpen }
            ) {
                Text(
                    text = Txt.MODELHUB_STT_HINT,
                    color = c.textLow,
                    fontSize = FontSize.caption
                )
            }

            Spacer(Modifier.height(Spacing.md))

            HubGroup(
                title = Txt.MODELHUB_ASSIGN,
                subtitle = Txt.MODELHUB_ASSIGN_STATE,
                open = assignOpen,
                onToggle = { assignOpen = !assignOpen }
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = Txt.MODELHUB_ASSIGN_DESC,
                        color = c.textLow,
                        fontSize = FontSize.caption,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        text = Txt.MODELHUB_ASSIGN_OPEN,
                        color = c.brand,
                        onClick = onOpenAssignment
                    )
                }
            }

            Spacer(Modifier.height(Spacing.xl))
        }
    }
}

@Composable
private fun HubGroup(
    title: String,
    subtitle: String?,
    action: String? = null,
    open: Boolean,
    onToggle: () -> Unit,
    onAction: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.lg))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onToggle)
                    .semantics {
                        stateDescription = if (open) {
                            Txt.MODELEDIT_ADVANCED_STATE_EXPANDED
                        } else {
                            Txt.MODELEDIT_ADVANCED_STATE_COLLAPSED
                        }
                    }
            ) {
                Text(
                    text = title,
                    color = c.textHigh,
                    fontSize = FontSize.body,
                    fontWeight = FontWeight.Medium
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = c.textLow,
                        fontSize = FontSize.caption
                    )
                }
            }
            if (action != null && onAction != null) {
                SmallButton(text = action, onClick = onAction)
            }
            Box(
                modifier = Modifier
                    .clickable(onClick = onToggle)
                    .padding(Spacing.xxs),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = c.textMid,
                    modifier = Modifier.height(20.dp)
                )
            }
        }
        if (open) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Sizes.hairline)
                    .background(c.line)
            )
            Column(
                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)
            ) {
                content()
            }
        }
    }
}
