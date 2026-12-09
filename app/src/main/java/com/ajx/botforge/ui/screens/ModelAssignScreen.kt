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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.ajx.botforge.data.Config
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.PickDialog
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 功能模型分配。
 *
 * 每个机器人一组，按输入模态分别指定模型；留空就用该机器人绑定的主模型。
 * 这样能用的模型可以只管文本，看图 / 语音 / 视频交给真正支持的模型。
 */
@Composable
fun ModelAssignScreen(onBack: () -> Unit) {
    val c = botColors
    var bots by remember { mutableStateOf<List<Config.Bot>>(emptyList()) }
    var models by remember { mutableStateOf<List<Config.Model>>(emptyList()) }
    var picks by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var editing by remember { mutableStateOf<Pair<String, Config.Modality>?>(null) }
    var tick by remember { mutableStateOf(0) }

    LaunchedEffect(tick) {
        val loaded = withContext(Dispatchers.IO) {
            val bs = Config.loadBots()
            val ms = Config.loadModels()
            val m = HashMap<String, String>()
            for (b in bs) {
                for (mod in Config.Modality.entries) {
                    m[b.id + "|" + mod.key] = Config.modalityModel(b.id, mod)
                }
            }
            Triple(bs, ms, m)
        }
        bots = loaded.first
        models = loaded.second
        picks = loaded.third
    }

    fun modelName(id: String): String? = models.firstOrNull { it.id == id }?.let {
        it.name.ifBlank { it.model }
    }

    Column(modifier = Modifier.fillMaxSize().background(c.bg1)) {
        PageTopBar(title = Txt.MODELHUB_ASSIGN, onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md, vertical = Spacing.md)
        ) {
            Text(
                text = Txt.MODELASSIGN_HINT,
                color = c.textMid,
                fontSize = FontSize.caption
            )
            Spacer(Modifier.height(Spacing.md))

            if (bots.isEmpty()) {
                Text(
                    text = Txt.MODELASSIGN_NO_BOT,
                    color = c.textLow,
                    fontSize = FontSize.caption
                )
            }

            for (b in bots) {
                Text(
                    text = b.name.ifBlank { b.id },
                    color = c.textHigh,
                    fontSize = FontSize.body,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = Txt.MODELASSIGN_BASE_FMT.format(
                        modelName(b.modelId) ?: Txt.MODELASSIGN_BASE_NONE
                    ),
                    color = c.textLow,
                    fontSize = FontSize.caption
                )
                Spacer(Modifier.height(Spacing.sm))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.bg2, RoundedCornerShape(Radius.md))
                        .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.md))
                ) {
                    for (mod in Config.Modality.entries) {
                        val picked = picks[b.id + "|" + mod.key].orEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editing = b.id to mod }
                                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = mod.label,
                                color = c.textMid,
                                fontSize = FontSize.small,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (picked.isEmpty()) {
                                    Txt.MODELASSIGN_FOLLOW
                                } else {
                                    modelName(picked) ?: Txt.MODELASSIGN_MISSING
                                },
                                color = if (picked.isEmpty()) c.textLow else c.brand,
                                fontSize = FontSize.small
                            )
                        }
                    }
                }
                Spacer(Modifier.height(Spacing.lg))
            }

            SectionHeader(Txt.MODELASSIGN_TITLE)
            Text(
                text = Txt.MODELASSIGN_NOTE,
                color = c.textLow,
                fontSize = FontSize.caption
            )
            Spacer(Modifier.height(Spacing.xl))
        }
    }

    val target = editing
    if (target != null) {
        val (botId, mod) = target
        val cur = picks[botId + "|" + mod.key].orEmpty()
        val options = ArrayList<Pair<String, String>>()
        options.add(Txt.MODELASSIGN_FOLLOW_PICK to Txt.MODELASSIGN_FOLLOW_SUB)
        for (m in models) {
            options.add((m.name.ifBlank { m.model }) to m.model + "  ·  " + m.type)
        }
        val idx = if (cur.isEmpty()) 0 else models.indexOfFirst { it.id == cur } + 1
        PickDialog(
            title = mod.label,
            options = options,
            selectedIndex = idx,
            onDismiss = { editing = null },
            onPick = { i ->
                val id = if (i == 0) "" else models[i - 1].id
                Config.setModalityModel(botId, mod, id)
                picks = picks + (botId + "|" + mod.key to id)
                editing = null
                tick++
            }
        )
    }
}
