package com.ajx.botforge.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import com.ajx.botforge.ui.text.Txt

@Composable
fun AttentionCard(
    issues: List<AttentionIssue>,
    modifier: Modifier = Modifier,
    onIssueClick: ((AttentionIssue) -> Unit)? = null
) {
    val c = botColors
    if (issues.isEmpty()) return

    val severe = issues.any { it.severe }
    val accent = if (severe) c.danger else c.warning

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (severe) c.danger.copy(alpha = 0.14f) else c.warningGhost,
                RoundedCornerShape(Radius.lg)
            )
            .padding(Spacing.lg)
    ) {

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.size(Spacing.sm))
            Text(
                text = String.format(Txt.STATE_ISSUES_FMT, issues.size),
                color = accent,
                fontSize = FontSize.body,
                lineHeight = LineHeight.normal,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(Modifier.height(Spacing.md))

        issues.forEachIndexed { index, issue ->
            if (index > 0) Spacer(Modifier.height(Spacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (onIssueClick != null && issue.actionable) {
                            Modifier.clickable { onIssueClick(issue) }
                        } else Modifier
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(4.dp)
                        .background(accent.copy(alpha = 0.8f), RoundedCornerShape(2.dp))
                )
                Spacer(Modifier.size(Spacing.sm))
                Text(
                    text = issue.text,
                    color = c.textHigh,
                    fontSize = FontSize.small,
                    lineHeight = LineHeight.normal,
                    modifier = Modifier.weight(1f)
                )
                if (issue.actionable) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = c.textMid,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

data class AttentionIssue(
    val text: String,
    val actionable: Boolean = true,
    val severe: Boolean = false,
    val route: String? = null
)


@Preview(showBackground = true, backgroundColor = 0xFF151A22)
@Composable
private fun AttentionCardPreview() {
    AttentionCard(
        issues = listOf(
            AttentionIssue(Txt.ISSUE_NO_NOTIFY, route = "permission"),
            AttentionIssue(Txt.STATE_RECONNECT_WARN, actionable = false)
        ),
        modifier = Modifier.padding(16.dp)
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF151A22)
@Composable
private fun AttentionCardSingleSeverePreview() {
    AttentionCard(
        issues = listOf(AttentionIssue("网关鉴权失败，机器人无法响应", severe = true)),
        modifier = Modifier.padding(16.dp)
    )
}