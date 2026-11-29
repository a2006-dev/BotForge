package com.ajx.botforge.ui.components

import androidx.compose.foundation.background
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
import com.ajx.botforge.plugin.BfpackImporter
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import java.util.Locale

@Composable
fun PackageImportSheet(
    preview: BfpackImporter.Preview,
    onInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    val blocked = preview.blockReason

    BotDialog(
        onDismiss = onDismiss,
        title = "导入扩展包"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (blocked != null) {
                BlockedBody(reason = blocked)
                Spacer(Modifier.height(Spacing.lg))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    SmallButton(text = Txt.CLOSE, onClick = onDismiss)
                }
            } else {
                AllowedBody(preview = preview)
                Spacer(Modifier.height(Spacing.lg))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SmallButton(text = Txt.CANCEL, onClick = onDismiss)
                    SmallButton(text = "安装", primary = true, onClick = onInstall)
                }
            }
        }
    }
}

@Composable
private fun BlockedBody(reason: String) {
    val c = botColors
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .background(c.danger, CircleShape)
                .width(6.dp)
                .height(6.dp)
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = "该扩展包不能安装",
            color = c.danger,
            fontSize = FontSize.body,
            fontWeight = FontWeight.SemiBold
        )
    }
    Spacer(Modifier.height(Spacing.sm))
    Text(
        text = reason,
        color = c.textHigh,
        fontSize = FontSize.body,
        lineHeight = LineHeight.relaxed
    )
    Spacer(Modifier.height(Spacing.md))
    Text(
        text = "包内文件未写入任何目录。修正清单或换用与当前版本兼容的扩展包后，可重新选择文件。",
        color = c.textMid,
        fontSize = FontSize.small,
        lineHeight = LineHeight.normal
    )
}

@Composable
private fun AllowedBody(preview: BfpackImporter.Preview) {
    val c = botColors

    SectionLabel("标识与版本")
    Spacer(Modifier.height(Spacing.xs))
    FactRow(label = "包标识", value = preview.id, mono = true)
    if (preview.name.isNotBlank()) {
        FactRow(label = "显示名", value = preview.name)
    }
    FactRow(label = "版本", value = preview.version)
    FactRow(label = "协议", value = "v" + preview.api)
    FactRow(label = "运行时", value = preview.runtime)
    if (preview.author.isNotBlank()) {
        FactRow(label = "作者", value = preview.author)
    }

    if (preview.description.isNotBlank()) {
        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = preview.description,
            color = c.textMid,
            fontSize = FontSize.small,
            lineHeight = LineHeight.normal
        )
    }

    Spacer(Modifier.height(Spacing.md))
    SectionLabel("落盘影响")
    Spacer(Modifier.height(Spacing.xs))
    FactRow(label = "解压后", value = humanBytes(preview.totalBytes))
    FactRow(label = "文件数", value = preview.fileCount.toString() + " 个")

    if (preview.commands.isNotEmpty()) {
        Spacer(Modifier.height(Spacing.md))
        SectionLabel("指令 " + preview.commands.size + " 条")
        Spacer(Modifier.height(Spacing.xs))
        preview.commands.forEach { cmd ->
            BulletLine(text = "/" + cmd, dotColor = c.info)
        }
    }

    if (preview.apiTools.isNotEmpty()) {
        Spacer(Modifier.height(Spacing.md))
        SectionLabel("暴露给模型的 AI 工具 " + preview.apiTools.size + " 个")
        Spacer(Modifier.height(Spacing.xs))
        preview.apiTools.forEach { tool ->
            BulletLine(text = tool, dotColor = c.info)
        }
    }

    if (preview.uiActions.isNotEmpty()) {
        Spacer(Modifier.height(Spacing.md))
        SectionLabel("面板动作 " + preview.uiActions.size + " 个")
        Spacer(Modifier.height(Spacing.xs))
        preview.uiActions.forEach { action ->
            BulletLine(text = action, dotColor = c.info)
        }
    }

    Spacer(Modifier.height(Spacing.md))
    SectionLabel("权限清单")
    Spacer(Modifier.height(Spacing.xs))
    if (preview.permissions.isEmpty()) {
        Text(
            text = "该包未声明任何权限。",
            color = c.textMid,
            fontSize = FontSize.small
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bg3, RoundedCornerShape(Radius.sm))
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            preview.permissions.forEach { perm ->
                BulletLine(text = perm, dotColor = c.warning)
            }
        }
    }

    if (preview.warnings.isNotEmpty()) {
        Spacer(Modifier.height(Spacing.md))
        SectionLabel("风险警示 " + preview.warnings.size + " 条")
        Spacer(Modifier.height(Spacing.xs))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.dangerGhost, RoundedCornerShape(Radius.sm))
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            preview.warnings.forEach { warning ->
                BulletLine(text = warning, dotColor = c.danger, emphasis = true)
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = botColors.textLow,
        fontSize = FontSize.caption,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun FactRow(label: String, value: String, mono: Boolean = false) {
    val c = botColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = c.textLow,
            fontSize = FontSize.small,
            modifier = Modifier.width(72.dp)
        )
        Text(
            text = value,
            color = c.textHigh,
            fontSize = FontSize.small,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            lineHeight = LineHeight.normal,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun BulletLine(text: String, dotColor: Color, emphasis: Boolean = false) {
    val c = botColors
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .background(dotColor, CircleShape)
                .width(4.dp)
                .height(4.dp)
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = text,
            color = if (emphasis) c.textHigh else c.textMid,
            fontSize = FontSize.small,
            lineHeight = LineHeight.normal
        )
    }
}

private fun humanBytes(bytes: Long): String {
    if (bytes >= 1024L * 1024L) {
        return String.format(Locale.US, "%.1f MB", bytes.toDouble() / (1024.0 * 1024.0))
    }
    if (bytes >= 1024L) {
        return (bytes / 1024L).toString() + " KB"
    }
    return bytes.toString() + " B"
}
