package com.ajx.botforge.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ajx.botforge.ui.theme.CardShape
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.PillShape
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors

enum class StatusTone {
    Success,

    Warning,

    Danger,

    Neutral,

    Info;

    val fg: Color
        @Composable
        @ReadOnlyComposable
        get() {
            val c = botColors
            return when (this) {
                Success -> c.success
                Warning -> c.warning
                Danger -> c.danger
                Neutral -> c.neutral
                Info -> c.info
            }
        }

    val bg: Color
        @Composable
        @ReadOnlyComposable
        get() {
            val c = botColors
            return when (this) {
                Success -> c.successGhost
                Warning -> c.warningGhost
                Danger -> c.dangerGhost
                Neutral -> c.neutralGhost
                Info -> c.infoGhost
            }
        }
}

@Composable
fun StatusDot(
    tone: StatusTone,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = Sizes.dot
) {
    Box(
        modifier = modifier
            .size(size)
            .background(tone.fg, CircleShape)
    )
}

@Composable
fun StatusBadge(
    text: String,
    tone: StatusTone,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(tone.bg, PillShape)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xxs + 1.dp)
    ) {
        Text(
            text = text,
            color = tone.fg,
            fontSize = FontSize.caption,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun StatusIndicator(
    text: String,
    tone: StatusTone,
    modifier: Modifier = Modifier
) {
    val c = botColors
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        StatusDot(tone)
        Text(
            text = text,
            color = c.textHigh,
            fontSize = FontSize.bodyLarge,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    bordered: Boolean = false,
    background: Color? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val c = botColors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(background ?: c.bg2, CardShape)
            .then(
                if (bordered) Modifier.border(Sizes.hairline, c.line, CardShape)
                else Modifier
            )
            .padding(Spacing.lg),
        content = content
    )
}

@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier
) {
    val c = botColors
    Text(
        text = text,
        modifier = modifier.padding(
            start = Spacing.xs,
            top = Spacing.xxl,
            bottom = Spacing.sm
        ),
        color = c.textLow,
        fontSize = FontSize.caption,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp
    )
}
