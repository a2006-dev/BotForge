package com.ajx.botforge.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.botColors
import kotlinx.coroutines.delay

fun maskOpenId(raw: String): String {
    if (raw.isEmpty()) return raw
    if (raw.length <= 12) return raw
    return raw.take(6) + "…" + raw.takeLast(4)
}

@Composable
fun OpenIdText(
    raw: String,
    modifier: Modifier = Modifier,
    color: Color? = null,
    fontSize: TextUnit = FontSize.small,
    mono: Boolean = true
) {
    val c = botColors
    val clipboard = LocalClipboardManager.current
    var copied by remember(raw) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1200)
            copied = false
        }
    }

    Text(
        text = if (copied) Txt.OPENID_COPIED else maskOpenId(raw),
        color = if (copied) c.brand else (color ?: c.textLow),
        fontSize = fontSize,
        fontFamily = if (mono) FontFamily.Monospace else null,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.clickable(enabled = raw.isNotEmpty()) {
            clipboard.setText(AnnotatedString(raw))
            copied = true
        }
    )
}
