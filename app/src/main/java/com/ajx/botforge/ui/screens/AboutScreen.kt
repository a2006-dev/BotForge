package com.ajx.botforge.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ajx.botforge.BuildConfig
import com.ajx.botforge.R
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import com.ajx.botforge.ui.text.Txt

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val c = botColors
    val ctx = LocalContext.current

    Column(modifier = Modifier.fillMaxSize().background(c.bg1)) {
        PageTopBar(title = "关于", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg)
                .padding(top = Spacing.xl, bottom = Spacing.huge)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AppIconBadge()
                Spacer(Modifier.height(Spacing.md))
                Text(
                    text = "BotForge",
                    color = c.textHigh,
                    fontSize = FontSize.display,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = Txt.ABOUT_TAGLINE,
                    color = c.textMid,
                    fontSize = FontSize.small,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(Spacing.sm))
                Box(
                    modifier = Modifier
                        .background(c.bg3, RoundedCornerShape(Radius.full))
                        .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                ) {
                    Text(
                        text = String.format(Txt.ABOUT_VERSION_FMT, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                        color = c.textMid,
                        fontSize = FontSize.caption
                    )
                }
            }

            Spacer(Modifier.height(Spacing.xl))

            Text(
                text = Txt.ABOUT_INTRO,
                color = c.textMid,
                fontSize = FontSize.small,
                lineHeight = LineHeight.relaxed
            )

            Spacer(Modifier.height(Spacing.xl))

            SectionHeader(Txt.ABOUT_PRIVACY_TITLE)
            Spacer(Modifier.height(Spacing.sm))
            InfoGroup {
                InfoLine(Txt.ABOUT_CRED_STORE, Txt.ABOUT_CRED_STORE_V)
                InGroupDivider()
                InfoLine(Txt.ABOUT_CHAT, Txt.ABOUT_CHAT_V)
                InGroupDivider()
                InfoLine(Txt.ABOUT_EGRESS, Txt.ABOUT_EGRESS_V)
                InGroupDivider()
                InfoLine(Txt.ABOUT_EXPORT, Txt.ABOUT_EXPORT_V)
            }
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = "说明：本地存储无法抵御已 root 设备上的主动提取。" +
                    "若设备可能被他人物理接触，请先解除绑定并清空凭据。",
                color = c.textLow,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal
            )

            Spacer(Modifier.height(Spacing.xl))

            SectionHeader("社区")
            Spacer(Modifier.height(Spacing.sm))
            InfoGroup {
                CopyRow(
                    label = "QQ 群",
                    value = Txt.ABOUT_QQ_GROUP,
                    onCopy = {
                        copyToClipboard(ctx, Txt.ABOUT_QQ_GROUP)
                        Toast.makeText(ctx, "群号已复制", Toast.LENGTH_SHORT).show()
                    }
                )
                InGroupDivider()
                LinkRow(
                    label = "问题反馈",
                    value = "github.com/a2006-dev/BotForge/issues",
                    onClick = {
                        runCatching {
                            ctx.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/a2006-dev/BotForge/issues")
                                )
                            )
                        }
                    }
                )
                InGroupDivider()
                LinkRow(
                    label = "更新日志",
                    value = "Releases",
                    onClick = {
                        runCatching {
                            ctx.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/a2006-dev/BotForge/releases")
                                )
                            )
                        }
                    }
                )
            }

            Spacer(Modifier.height(Spacing.xl))

            SectionHeader("帮助与反馈")
            Spacer(Modifier.height(Spacing.sm))
            InfoGroup {
                LinkRow(
                    label = "开放平台文档",
                    value = "bot.q.qq.com",
                    onClick = {
                        runCatching {
                            ctx.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://bot.q.qq.com/wiki/"))
                            )
                        }
                    }
                )
                InGroupDivider()
                LinkRow(
                    label = "项目仓库",
                    value = "a2006-dev/BotForge",
                    onClick = {
                        runCatching {
                            ctx.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/a2006-dev/BotForge")
                                )
                            )
                        }
                    }
                )

            }

            Spacer(Modifier.height(Spacing.xl))

            SectionHeader("第三方组件")
            Spacer(Modifier.height(Spacing.sm))
            InfoGroup {
                InfoLine("Kotlin", "Apache-2.0")
                InGroupDivider()
                InfoLine("Jetpack Compose", "Apache-2.0")
                InGroupDivider()
                InfoLine("OkHttp / kotlinx", "Apache-2.0")
                InGroupDivider()
                InfoLine("Shizuku API", "Apache-2.0")
                InGroupDivider()
                InfoLine("QQ 开放平台接口", "官方开放接口")
            }
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = "以上组件均按其各自许可证使用。本项目未内置任何修改版依赖。",
                color = c.textLow,
                fontSize = FontSize.caption
            )

            Spacer(Modifier.height(Spacing.xl))

            SectionHeader("运行环境")
            Spacer(Modifier.height(Spacing.sm))
            InfoGroup {
                InfoLine("系统版本", "Android ${Build.VERSION.RELEASE}")
                InGroupDivider()
                InfoLine("设备", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
                InGroupDivider()
                InfoLine("ABI", Build.SUPPORTED_ABIS.firstOrNull() ?: "—", mono = true)
                InGroupDivider()
                InfoLine("包名", BuildConfig.APPLICATION_ID, mono = true)
            }

            Spacer(Modifier.height(Spacing.xl))

            SectionHeader("法律")
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = Txt.ABOUT_LEGAL_BODY,
                color = c.textMid,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal
            )

            Spacer(Modifier.height(Spacing.xl))

            Text(
                text = Txt.ABOUT_FOOTER,
                color = c.textLow,
                fontSize = FontSize.micro,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}


@Composable
private fun InfoGroup(content: @Composable () -> Unit) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.lg))
    ) {
        content()
    }
}

@Composable
private fun InGroupDivider() {
    val c = botColors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.md)
            .height(Sizes.hairline)
            .background(c.line)
    )
}

@Composable
private fun InfoLine(label: String, value: String, mono: Boolean = false) {
    val c = botColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = c.textMid,
            fontSize = FontSize.small,
            modifier = Modifier.width(88.dp)
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = value,
            color = c.textHigh,
            fontSize = if (mono) FontSize.caption else FontSize.small,
            lineHeight = LineHeight.normal,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CopyRow(label: String, value: String, onCopy: () -> Unit) {
    val c = botColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCopy)
            .padding(horizontal = Spacing.md, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = c.textMid,
            fontSize = FontSize.small,
            modifier = Modifier.width(88.dp)
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = value,
            color = c.textHigh,
            fontSize = FontSize.small,
            modifier = Modifier.weight(1f)
        )
        Text(text = "复制", color = c.brand, fontSize = FontSize.caption)
    }
}

private fun copyToClipboard(ctx: Context, text: String) {
    runCatching {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("BotForge", text))
    }
}

@Composable
private fun LinkRow(label: String, value: String, onClick: () -> Unit) {
    val c = botColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = c.textMid,
            fontSize = FontSize.small,
            modifier = Modifier.width(88.dp)
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = value,
            color = c.brand,
            fontSize = FontSize.small,
            modifier = Modifier.weight(1f)
        )
        Text(text = "›", color = c.textLow, fontSize = FontSize.body)
    }
}
@Composable
private fun AppIconBadge() {
    val c = botColors
    Box(
        modifier = Modifier
            .size(88.dp)
            .clip(RoundedCornerShape(Radius.xl))
            .background(
                Brush.linearGradient(
                    listOf(c.brand, c.brand.copy(alpha = 0.62f))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "B",
            color = Color.White,
            fontSize = FontSize.display,
            fontWeight = FontWeight.Bold
        )
    }
}
