package com.ajx.botforge.ui.components

import com.ajx.botforge.ui.text.Txt

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.sp
import android.provider.Settings
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.NumericStyle
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors

@Composable
fun StatusHero(
    status: BotStatus,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    metrics: List<HeroMetric> = emptyList(),
    reduceMotion: Boolean = false
) {
    val c = botColors
    Column(modifier = modifier.fillMaxWidth()) {

        Row(verticalAlignment = Alignment.CenterVertically) {
            val breathing = status == BotStatus.ONLINE ||
                status == BotStatus.CONNECTING ||
                status == BotStatus.RECONNECTING
            BreathingDot(
                color = status.tone.fg,
                animate = breathing && !reduceMotion
            )
            Spacer(Modifier.size(Spacing.md))
            Text(
                text = status.label,
                color = status.tone.fg,
                fontSize = FontSize.metric,
                lineHeight = LineHeight.huge,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1).sp
            )
        }

        Spacer(Modifier.height(Spacing.sm))

        Text(
            text = subtitle ?: status.hint,
            color = c.textMid,
            fontSize = FontSize.body,
            lineHeight = LineHeight.normal
        )

        if (metrics.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.xl))
            // 之前写死 take(3)，排在后面的令牌指标被静默丢弃；改成分行全量展示
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                metrics.chunked(3).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xxl)
                    ) {
                        row.forEach { m ->
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = m.label,
                                    color = c.textLow,
                                    fontSize = FontSize.caption,
                                    lineHeight = LineHeight.tight
                                )
                                Spacer(Modifier.height(Spacing.xxs))
                                Text(
                                    text = m.value,
                                    color = c.textHigh,
                                    fontSize = FontSize.bodyLarge,
                                    lineHeight = LineHeight.normal,
                                    fontWeight = FontWeight.SemiBold,
                                    style = LocalTextStyle.current.copy(
                                        fontFeatureSettings = NumericStyle.tnum
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

data class HeroMetric(val label: String, val value: String)

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
}

@Composable
private fun BreathingDot(
    color: Color,
    animate: Boolean,
    modifier: Modifier = Modifier
) {
    val alpha = if (animate) {
        val transition = rememberInfiniteTransition(label = "breathing")
        transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "breathing-alpha"
        ).value
    } else {
        1f
    }

    Box(
        modifier = modifier
            .size(10.dp)
            .background(color.copy(alpha = alpha), CircleShape)
    )
}


@Preview(name = Txt.BOT_STATE_ONLINE, showBackground = true, backgroundColor = 0xFF151A22)
@Composable
private fun StatusHeroOnlinePreview() {
    StatusHero(
        status = BotStatus.ONLINE,
        metrics = listOf(
            HeroMetric(Txt.DASH_METRIC_UPTIME, "3 小时 12 分"),
            HeroMetric("最近消息", "2 分钟前"),
            HeroMetric("今日断线", "0 次")
        )
    )
}

@Preview(name = "离线", showBackground = true, backgroundColor = 0xFF151A22)
@Composable
private fun StatusHeroOfflinePreview() {
    StatusHero(
        status = BotStatus.OFFLINE,
        metrics = listOf(
            HeroMetric("上次运行", "2 天前"),
            HeroMetric("今日断线", "3 次")
        )
    )
}

@Preview(name = "已暂停", showBackground = true, backgroundColor = 0xFF151A22)
@Composable
private fun StatusHeroPausedPreview() {
    StatusHero(status = BotStatus.PAUSED)
}

@Preview(name = Txt.BOT_STATE_ERROR, showBackground = true, backgroundColor = 0xFF151A22)
@Composable
private fun StatusHeroErrorPreview() {
    StatusHero(
        status = BotStatus.ERROR,
        metrics = listOf(HeroMetric("连续失败", "5 次"))
    )
}