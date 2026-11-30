package com.ajx.botforge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ajx.botforge.term.TerminalEnvironment
import com.ajx.botforge.term.TerminalSession
import com.ajx.botforge.ui.components.AppCard
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.PrimaryButton
import com.ajx.botforge.ui.components.RiskConfirmSheet
import com.ajx.botforge.ui.components.RiskConfirmSpec
import com.ajx.botforge.ui.components.RiskLevel
import com.ajx.botforge.ui.components.SecondaryButton
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TerminalScreen(onBack: () -> Unit) {
    val c = botColors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var ready by remember { mutableStateOf(TerminalEnvironment.isReady(context)) }
    var unpacking by remember { mutableStateOf(false) }
    var percent by remember { mutableStateOf(0) }
    var detail by remember { mutableStateOf("") }
    var failure by remember { mutableStateOf<String?>(null) }
    var showChooser by remember {
        mutableStateOf(!com.ajx.botforge.data.Config.termChosen && !ready)
    }
    var rechoose by remember { mutableStateOf(false) }
    var skipped by remember { mutableStateOf(com.ajx.botforge.data.Config.termMode == 2) }

    var session by remember { mutableStateOf<TerminalSession?>(null) }
    var running by remember { mutableStateOf(false) }
    var restartSpec by remember { mutableStateOf<RiskConfirmSpec?>(null) }
    var leaveSpec by remember { mutableStateOf<RiskConfirmSpec?>(null) }
    val lines = remember { mutableStateListOf<String>() }
    var pending by remember { mutableStateOf(StringBuilder()) }
    var input by remember { mutableStateOf("") }

    val listState = rememberLazyListState()

    fun feed(chunk: String) {
        val sb = pending
        for (ch in chunk) {
            when (ch) {
                '\n' -> {
                    lines += sb.toString()
                    sb.setLength(0)
                    if (lines.size > 2000) {
                        repeat(lines.size - 2000) { lines.removeAt(0) }
                    }
                }
                '\r' -> {
                    sb.setLength(0)
                }
                '\u0007' -> Unit
                else -> if (ch.code >= 32 || ch == '\t') sb.append(ch)
            }
        }
        scope.launch {
            if (lines.isNotEmpty()) listState.animateScrollToItem(lines.size - 1)
        }
    }

    fun start() {
        if (running) return
        lines.clear()
        pending.setLength(0)
        val s = TerminalSession(
            context = context,
            onOutput = { chunk -> feed(stripAnsi(chunk)) },
            onExit = { code ->
                scope.launch {
                    running = false
                    if (code >= 0) lines += ""
                }
            }
        )
        val ok = s.start(null)
        if (ok) {
            session = s
            running = true
        } else {
            lines += Txt.TERM_START_FAILED
        }
    }

    fun restart() {
        session?.close()
        session = null
        running = false
        start()
    }

    fun unpack() {
        if (unpacking) return
        failure = null
        unpacking = true
        percent = 0
        detail = ""
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                TerminalEnvironment.ensureReady(context) { p, d ->
                    percent = p
                    detail = d
                    }
            }
            unpacking = false
            ready = ok
            if (!ok) {
                failure = TerminalEnvironment.lastError() ?: Txt.TERM_UNPACK_FAILED
            }
        }
    }

    LaunchedEffect(Unit) {
        val binariesOk = withContext(Dispatchers.IO) {
            TerminalEnvironment.hasBinaries(context)
        }
        if (!binariesOk) {
            failure = Txt.TERM_NO_BINARY
        } else if (!ready && com.ajx.botforge.data.Config.termMode == 1) {
            unpack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            session?.close()
            session = null
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(c.bg1)) {
        PageTopBar(
            title = Txt.TITLE_TERMINAL,
            subtitle = if (running) Txt.TERM_SUB_RUNNING else Txt.TERM_SUB_IDLE,
            onBack = {
                if (session == null || !running) {
                    onBack()
                } else {
                    leaveSpec = RiskConfirmSpec(
                        level = RiskLevel.L2,
                        action = Txt.TERM_LEAVE_ACTION,
                        consequence = Txt.TERM_LEAVE_CONSEQUENCE,
                        facts = listOf(
                            String.format(Txt.TERM_LEAVE_FACT_LINES_FMT, lines.size),
                            Txt.TERM_LEAVE_FACT_PROCESS
                        )
                    )
                }
            }
        )

        when {
            (showChooser || rechoose) && !ready -> TerminalChooser(
                onInstall = {
                    com.ajx.botforge.data.Config.termMode = 1
                    com.ajx.botforge.data.Config.termChosen = true
                    showChooser = false
                    rechoose = false
                    unpack()
                },
                onSkip = {
                    com.ajx.botforge.data.Config.termMode = 2
                    com.ajx.botforge.data.Config.termChosen = true
                    showChooser = false
                    rechoose = false
                    skipped = true
                }
            )
            unpacking -> Column(
                modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                AppCard(bordered = true) {
                    Text(
                        text = Txt.TERM_UNPACKING,
                        color = c.textHigh,
                        fontSize = FontSize.bodyLarge
                    )
                    Text(
                        text = detail,
                        color = c.textMid,
                        fontSize = FontSize.small,
                        modifier = Modifier.padding(top = Spacing.xs)
                    )
                    LinearProgressIndicator(
                        progress = { percent / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = Spacing.md)
                            .height(4.dp),
                        color = c.brand,
                        trackColor = c.bg3
                    )
                    Text(
                        text = "$percent%",
                        color = c.textLow,
                        fontSize = FontSize.caption,
                        modifier = Modifier.padding(top = Spacing.xs)
                    )
                }
            }
            skipped -> Column(modifier = Modifier.fillMaxSize()) {
                AppCard(bordered = true) {
                    Text(
                        text = Txt.TERM_SKIPPED_TITLE,
                        color = c.textHigh,
                        fontSize = FontSize.body
                    )
                    Text(
                        text = Txt.TERM_SKIPPED_DESC,
                        color = c.textMid,
                        fontSize = FontSize.small,
                        modifier = Modifier.padding(top = Spacing.sm)
                    )
                    SecondaryButton(
                        text = Txt.TERM_INSTALL,
                        onClick = {
                            skipped = false
                            rechoose = true
                        },
                        modifier = Modifier.padding(top = Spacing.md)
                    )
                }
            }
            !ready -> Column(
                modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                AppCard(bordered = true) {
                    Text(
                        text = failure ?: Txt.TERM_NOT_INSTALLED,
                        color = if (failure != null) c.danger else c.textHigh,
                        fontSize = FontSize.body
                    )
                    Text(
                        text = detail.ifBlank { Txt.TERM_NO_BINARY_DESC },
                        color = c.textMid,
                        fontSize = FontSize.small,
                        modifier = Modifier.padding(top = Spacing.sm)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    PrimaryButton(
                        text = if (com.ajx.botforge.data.Config.termMode == 2) {
                            Txt.TERM_INSTALL_AGAIN
                        } else {
                            Txt.TERM_INSTALL
                        },
                        onClick = {
                            com.ajx.botforge.data.Config.termMode = 1
                            com.ajx.botforge.data.Config.termChosen = true
                            showChooser = false
                            rechoose = false
                            skipped = false
                            unpack()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryButton(
                        text = Txt.TERM_SKIP,
                        onClick = {
                            com.ajx.botforge.data.Config.termMode = 2
                            com.ajx.botforge.data.Config.termChosen = true
                            showChooser = false
                            rechoose = false
                            failure = null
                            skipped = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            else -> Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(c.bg0)
                        .padding(horizontal = Spacing.sm, vertical = Spacing.sm)
                ) {
                    if (lines.isEmpty()) {
                        Text(
                            text = Txt.TERM_EMPTY,
                            color = c.textLow,
                            fontSize = FontSize.small,
                            modifier = Modifier.padding(Spacing.sm)
                        )
                    }
                    LazyColumn(state = listState) {
                        itemsIndexed(lines) { index, line ->
                            Text(
                                text = if (index == lines.lastIndex) {
                                    line + pending.toString()
                                } else {
                                    line
                                },
                                color = c.textHigh,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.bg2)
                        .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    listOf(
                        "Ctrl+C" to "\u0003",
                        "Ctrl+D" to "\u0004",
                        "Ctrl+L" to "\u000c",
                        "Tab" to "\t",
                        "↑" to "\u001b[A",
                        "↓" to "\u001b[B"
                    ).forEach { (label, seq) ->
                        Box(
                            modifier = Modifier
                                .background(c.bg3, RoundedCornerShape(6.dp))
                                .clickable(enabled = running) { session?.write(seq) }
                                .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (running) c.textMid else c.textLow,
                                fontSize = FontSize.caption,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.bg2)
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$",
                        color = c.success,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(end = Spacing.xs)
                    )
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        enabled = running,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = c.textHigh,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(c.brand),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (input.isNotEmpty()) {
                                    session?.write(input + "\n")
                                    input = ""
                                }
                            }
                        ),
                        decorationBox = { inner ->
                            if (input.isEmpty()) {
                                Text(
                                    text = Txt.TERM_INPUT_HINT,
                                    color = c.textLow,
                                    fontSize = 13.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            inner()
                        }
                    )
                    Box(
                        modifier = Modifier
                            .size(Sizes.buttonSmall)
                            .clickable(enabled = running && input.isNotEmpty()) {
                                session?.write(input + "\n")
                                input = ""
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = Txt.TERM_SEND,
                            color = if (running && input.isNotEmpty()) c.brand else c.textLow,
                            fontSize = FontSize.small
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.bg2)
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    SecondaryButton(
                        text = if (running) Txt.TERM_RESTART else Txt.TERM_START,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (running) {
                                restartSpec = RiskConfirmSpec(
                                    level = RiskLevel.L2,
                                    action = "重开会话",
                                    consequence = "当前会话会被强制结束，正在运行的命令随之中断，" +
                                        "未落盘的输出和进程内状态都会丢失。",
                                    facts = listOf(
                                        "已输出 " + lines.size + " 行，重开后清空",
                                        "会话内的后台进程会被一并终止"
                                    )
                                )
                            } else {
                                start()
                            }
                        }
                    )
                    SecondaryButton(
                        text = Txt.TERM_CLEAR,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            lines.clear()
                            pending.setLength(0)
                        }
                    )
                }
            }
        }
    }

    val spec = restartSpec
    if (spec != null) {
        RiskConfirmSheet(
            spec = spec,
            onConfirm = {
                restartSpec = null
                restart()
            },
            onDismiss = { restartSpec = null }
        )
    }

    val leave = leaveSpec
    if (leave != null) {
        RiskConfirmSheet(
            spec = leave,
            onConfirm = {
                leaveSpec = null
                session?.close()
                session = null
                onBack()
            },
            onDismiss = { leaveSpec = null }
        )
    }
}

internal fun stripAnsi(raw: String): String {
    val out = StringBuilder(raw.length)
    var i = 0
    while (i < raw.length) {
        val ch = raw[i]
        if (ch == '\u001b' && i + 1 < raw.length) {
            when (raw[i + 1]) {
                '[' -> {
                    var j = i + 2
                    while (j < raw.length && raw[j].code !in 0x40..0x7E) j++
                    i = (j + 1).coerceAtMost(raw.length)
                    continue
                }
                ']' -> {
                    var j = i + 2
                    while (j < raw.length) {
                        if (raw[j] == '\u0007') {
                            j++
                            break
                        }
                        if (raw[j] == '\u001b' && j + 1 < raw.length && raw[j + 1] == '\\') {
                            j += 2
                            break
                        }
                        j++
                    }
                    i = j.coerceAtMost(raw.length)
                    continue
                }
                else -> {
                    i += 2
                    continue
                }
            }
        }
        if (ch == '\n' || ch == '\r' || ch == '\t' || ch.code >= 32) {
            out.append(ch)
        }
        i++
    }
    return out.toString()
}

@Composable
private fun TerminalChooser(
    onInstall: () -> Unit,
    onSkip: () -> Unit
) {
    val c = botColors
    Column(
        modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        AppCard(bordered = true) {
            Text(
                text = "Linux 容器环境",
                color = c.textHigh,
                fontSize = FontSize.bodyLarge
            )
            Text(
                text = "安装后，模型可以在这台手机上真正执行 bash、curl、pkg install（apt）" +
                    "等 Linux 命令；不装的话，模型依然能聊天、也能执行 Android 自带的基础命令，" +
                    "只是没有完整的 Linux 工具链。",
                color = c.textMid,
                fontSize = FontSize.small,
                modifier = Modifier.padding(top = Spacing.sm)
            )
        }

        AppCard(bordered = true) {
            Text(
                text = "内置 Termux（推荐）",
                color = c.textHigh,
                fontSize = FontSize.body
            )
            Text(
                text = "随安装包附带，约 32 MB，本机解包，不联网下载。" +
                    "解包位置在应用私有目录（filesDir/rootfs），不占外部存储。",
                color = c.textLow,
                fontSize = FontSize.caption,
                modifier = Modifier.padding(top = Spacing.xs, bottom = Spacing.sm)
            )
            SecondaryButton(
                text = "安装内置环境",
                onClick = onInstall,
                modifier = Modifier.fillMaxWidth()
            )
        }

        AppCard(bordered = true) {
            Text(
                text = "暂不安装",
                color = c.textHigh,
                fontSize = FontSize.body
            )
            Text(
                text = "模型只使用 Android 自带命令（ls / cat / pm 等），没有 apt 与 python3。" +
                    "之后可随时在 设置 → 能力 → 终端环境 里重新开启。",
                color = c.textLow,
                fontSize = FontSize.caption,
                modifier = Modifier.padding(top = Spacing.xs, bottom = Spacing.sm)
            )
            SecondaryButton(
                text = "跳过",
                onClick = onSkip,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
