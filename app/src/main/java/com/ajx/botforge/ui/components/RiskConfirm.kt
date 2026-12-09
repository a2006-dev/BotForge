package com.ajx.botforge.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.foundation.clickable
import com.ajx.botforge.ui.text.Txt

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors

enum class RiskLevel(
    val code: String,
    val label: String,
    val requireTypedName: Boolean
) {
    L0("L0", "只读", false),
    L1("L1", "可撤销", false),
    L2("L2", "影响运行", false),
    L3("L3", "不可撤销", true),
    L4("L4", "高风险", true)
}

data class RiskConfirmSpec(
    val level: RiskLevel,
    val action: String,
    val consequence: String,
    val confirmWord: String = "",
    val facts: List<String> = emptyList()
)

@Composable
fun RiskConfirmBody(
    spec: RiskConfirmSpec,
    typed: String,
    onTypedChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = botColors
    val tone: Color = when (spec.level) {
        RiskLevel.L0 -> c.neutral
        RiskLevel.L1 -> c.info
        RiskLevel.L2 -> c.warning
        RiskLevel.L3 -> c.danger
        RiskLevel.L4 -> c.danger
    }
    val toneBg: Color = when (spec.level) {
        RiskLevel.L0 -> c.neutralGhost
        RiskLevel.L1 -> c.infoGhost
        RiskLevel.L2 -> c.warningGhost
        RiskLevel.L3 -> c.dangerGhost
        RiskLevel.L4 -> c.dangerGhost
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .background(toneBg, RoundedCornerShape(Radius.xs))
                    .padding(horizontal = Spacing.sm, vertical = 2.dp)
            ) {
                Text(
                    text = "${spec.level.code} · ${spec.level.label}",
                    color = tone,
                    fontSize = FontSize.caption,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = spec.action,
                color = c.textHigh,
                fontSize = FontSize.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(Spacing.md))
        Text(
            text = spec.consequence,
            color = c.textMid,
            fontSize = FontSize.body,
            lineHeight = LineHeight.relaxed
        )

        if (spec.facts.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.bg3.copy(alpha = if (c.isDark) 1f else 0.7f), RoundedCornerShape(Radius.sm))
                    .padding(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                spec.facts.forEach { fact ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .background(tone, CircleShape)
                                .width(4.dp)
                                .height(4.dp)
                        )
                        Spacer(Modifier.width(Spacing.sm))
                        Text(
                            text = fact,
                            color = c.textMid,
                            fontSize = FontSize.small,
                            lineHeight = LineHeight.normal
                        )
                    }
                }
            }
        }

        if (spec.level.requireTypedName && spec.confirmWord.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            Text(
                text = "请输入「${spec.confirmWord}」以确认",
                color = c.textLow,
                fontSize = FontSize.small
            )
            Spacer(Modifier.height(Spacing.xs))
            androidx.compose.foundation.text.BasicTextField(
                value = typed,
                onValueChange = onTypedChange,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = c.textHigh,
                    fontSize = FontSize.body,
                    fontFamily = FontFamily.Monospace
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .background(c.bg3, RoundedCornerShape(Radius.sm))
                    .border(Sizes.hairline, c.lineStrong, RoundedCornerShape(Radius.sm))
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm)
            )
        }
    }
}

fun RiskConfirmSpec.canConfirm(typed: String): Boolean =
    !level.requireTypedName || typed.trim() == confirmWord.trim()

@Composable
fun RiskConfirmSheet(
    spec: RiskConfirmSpec,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = botColors
    val typedState = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    val typed = typedState.value
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.bg2,
        shape = RoundedCornerShape(Radius.xl),
        title = null,
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                RiskConfirmBody(
                    spec = spec,
                    typed = typed,
                    onTypedChange = { typedState.value = it }
                )
            }
        },
        confirmButton = {
            val enabled = spec.canConfirm(typed)
            val base = if (spec.level == RiskLevel.L3 || spec.level == RiskLevel.L4) {
                c.danger
            } else {
                c.brand
            }
            Box(
                modifier = Modifier
                    .background(
                        if (enabled) base else c.bg4,
                        RoundedCornerShape(Radius.sm)
                    )
                    .androidClickableIf(enabled, onConfirm)
                    .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
            ) {
                Text(
                    text = if (spec.level.requireTypedName) "确认${spec.action}" else spec.action,
                    color = if (enabled) Color.White else c.textLow,
                    fontSize = FontSize.body,
                    fontWeight = FontWeight.Medium
                )
            }
        },
        dismissButton = {
            Box(
                modifier = Modifier
                    .androidClickableIf(true, onDismiss)
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm)
            ) {
                Text(
                    text = Txt.CANCEL,
                    color = c.textMid,
                    fontSize = FontSize.body
                )
            }
        }
    )
}

private fun Modifier.androidClickableIf(
    enabled: Boolean,
    onClick: () -> Unit
): Modifier = if (enabled) {
    this.then(Modifier.clickable(onClick = onClick))
} else {
    this
}
