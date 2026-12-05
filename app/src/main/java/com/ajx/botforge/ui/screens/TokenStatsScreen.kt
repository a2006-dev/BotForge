package com.ajx.botforge.ui.screens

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ajx.botforge.data.Usage
import com.ajx.botforge.ui.components.ConfirmDialog
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.PillShape
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Token 统计页，结构参照 Operit 的 Token 用量页：
 * 总览卡 → 2×2 核心指标 → Token 构成 → 模型排行。
 */
@Composable
fun TokenStatsScreen(onBack: () -> Unit) {
    val c = botColors
    var total by remember { mutableStateOf(Usage.total()) }
    var models by remember { mutableStateOf(Usage.snapshot()) }
    var showReset by remember { mutableStateOf(false) }

    // 统计是纯内存读取，高频刷新不会碰磁盘
    LaunchedEffect(Unit) {
        while (true) {
            total = Usage.total()
            models = Usage.snapshot()
            delay(1000)
        }
    }

    val ranked = models.sortedByDescending { it.bucket.total }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg0)
    ) {
        PageTopBar(
            title = Txt.TITLE_TOKEN_STATS,
            subtitle = String.format(Locale.US, Txt.TOKEN_STATS_SUBTITLE_FMT, total.calls),
            onBack = onBack,
            actions = {
                SmallButton(
                    text = Txt.TOKEN_STATS_RESET,
                    enabled = total.calls > 0L || total.fails > 0L,
                    onClick = { showReset = true }
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md)
        ) {
            if (total.calls == 0L && total.fails == 0L) {
                EmptyState(
                    title = Txt.TOKEN_STATS_EMPTY_TITLE,
                    description = Txt.TOKEN_STATS_EMPTY_DESC
                )
            } else {
                Spacer(Modifier.height(Spacing.md))
                OverviewCard(total)

                Spacer(Modifier.height(Spacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    MetricTile(
                        label = Txt.TOKEN_STATS_METRIC_INPUT,
                        value = total.input,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = Txt.TOKEN_STATS_METRIC_OUTPUT,
                        value = total.output,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(Spacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    MetricTile(
                        label = Txt.TOKEN_STATS_METRIC_CACHED,
                        value = total.cachedInput,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = Txt.TOKEN_STATS_METRIC_REASONING,
                        value = total.reasoning,
                        modifier = Modifier.weight(1f)
                    )
                }

                SectionHeader(Txt.TOKEN_STATS_SECTION_COMPOSITION)
                CompositionCard(total)

                if (ranked.isNotEmpty()) {
                    SectionHeader(Txt.TOKEN_STATS_SECTION_MODELS)
                    ModelRankSection(ranked)
                }
            }
            Spacer(Modifier.height(Spacing.huge))
        }
    }

    if (showReset) {
        ConfirmDialog(
            title = Txt.TOKEN_STATS_RESET_TITLE,
            message = Txt.TOKEN_STATS_RESET_CONFIRM,
            danger = true,
            onConfirm = {
                Usage.reset()
                total = Usage.total()
                models = Usage.snapshot()
                showReset = false
            },
            onDismiss = { showReset = false }
        )
    }
}

@Composable
private fun OverviewCard(bucket: Usage.Bucket) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.lg))
            .padding(Spacing.lg)
    ) {
        Text(
            text = Txt.TOKEN_STATS_TOTAL_LABEL,
            color = c.textLow,
            fontSize = FontSize.caption
        )
        Spacer(Modifier.height(Spacing.xxs))
        Text(
            text = formatCount(bucket.total),
            color = c.textHigh,
            fontSize = FontSize.display,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = String.format(Locale.US, Txt.TOKEN_STATS_CALLS_FMT, bucket.calls, bucket.fails),
            color = c.textMid,
            fontSize = FontSize.caption
        )
    }
}

@Composable
private fun MetricTile(label: String, value: Long, modifier: Modifier = Modifier) {
    val c = botColors
    Column(
        modifier = modifier
            .background(c.bg2, RoundedCornerShape(Radius.md))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.md))
            .padding(Spacing.md)
    ) {
        Text(text = label, color = c.textLow, fontSize = FontSize.caption)
        Spacer(Modifier.height(Spacing.xxs))
        Text(
            text = formatCount(value),
            color = c.textHigh,
            fontSize = FontSize.title,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun CompositionCard(bucket: Usage.Bucket) {
    val c = botColors
    val total = bucket.total
    val uncached = (bucket.input - bucket.cachedInput).coerceAtLeast(0)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.lg))
            .padding(Spacing.lg)
    ) {
        CompositionRow(Txt.TOKEN_STATS_COMP_UNCACHED, uncached, total, c.brand)
        Spacer(Modifier.height(Spacing.md))
        CompositionRow(Txt.TOKEN_STATS_COMP_CACHED, bucket.cachedInput, total, c.info)
        Spacer(Modifier.height(Spacing.md))
        CompositionRow(Txt.TOKEN_STATS_COMP_OUTPUT, bucket.output, total, c.success)
    }
}

@Composable
private fun CompositionRow(label: String, part: Long, total: Long, color: Color) {
    val c = botColors
    val ratio = if (total > 0L) (part.toDouble() / total).coerceIn(0.0, 1.0) else 0.0
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = label,
                color = c.textMid,
                fontSize = FontSize.caption,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = String.format(Locale.US, Txt.TOKEN_STATS_COMP_SHARE_FMT, part, ratio * 100.0),
                color = c.textHigh,
                fontSize = FontSize.caption,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(Modifier.height(Spacing.xs))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .background(c.bg4, PillShape)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(ratio.toFloat())
                    .height(6.dp)
                    .background(color, PillShape)
            )
        }
    }
}

@Composable
private fun ModelRankSection(models: List<Usage.ModelStat>) {
    val c = botColors
    val max = models.maxOfOrNull { it.bucket.total } ?: 0L
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.lg))
            .padding(Spacing.lg)
    ) {
        models.forEachIndexed { index, stat ->
            if (index > 0) Spacer(Modifier.height(Spacing.md))
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stat.label,
                    color = c.textHigh,
                    fontSize = FontSize.small,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatCount(stat.bucket.total),
                    color = c.textHigh,
                    fontSize = FontSize.small,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(Modifier.height(Spacing.xxs))
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = String.format(
                        Locale.US,
                        Txt.TOKEN_STATS_MODEL_LINE_FMT,
                        stat.bucket.calls,
                        stat.bucket.fails
                    ),
                    color = c.textLow,
                    fontSize = FontSize.caption,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(Spacing.xs))
            val ratio = if (max > 0L) (stat.bucket.total.toDouble() / max).coerceIn(0.02, 1.0) else 0.0
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(c.bg4, PillShape)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(ratio.toFloat())
                        .height(4.dp)
                        .background(c.brand, PillShape)
                )
            }
        }
    }
}

private fun formatCount(n: Long): String = String.format(Locale.US, "%,d", n)
