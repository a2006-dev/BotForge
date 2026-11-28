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

/**
 * 内置 Linux 终端。
 *
 * ## 分三段状态
 *
 * 一、未解包：展示解包进度与说明，此时不能启动会话；
 * 二、已就绪：显示终端输出区与输入栏；
 * 三、未就绪且解包失败：给出失败原因与重试入口。
 *
 * ## 输出渲染
 *
 * 终端输出含 ANSI 控制序列。这里做的是**逐行文本渲染**而非完整 VT100 模拟：
 * 把 `\r` 处理成回到行首，滤掉光标控制与颜色序列，保留可见字符。完整终端
 * 模拟器（终端缓冲区 + 字符网格 + 属性）体积与复杂度都远超当前阶段所需，
 * 而命令行使用场景中绝大多数输出都是顺序流式的，逐行渲染已够用。
 *
 * 全屏交互程序（vim、top）在这种渲染方式下会显示异常，这一点写在界面说明里，
 * 不做隐藏。
 */
@Composable
fun TerminalScreen(onBack: () -> Unit) {
    val c = botColors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // ---------- 环境状态 ----------
    var ready by remember { mutableStateOf(TerminalEnvironment.isReady(context)) }
    var unpacking by remember { mutableStateOf(false) }
    var percent by remember { mutableStateOf(0) }
    var detail by remember { mutableStateOf("") }
    var failure by remember { mutableStateOf<String?>(null) }
    // 用户没做过选择、且环境也没就绪时，先展示选择页，不擅自解包。
    // 这是模仿 Operit 的做法：终端是可选能力，先问再装。
    var showChooser by remember {
        mutableStateOf(!com.ajx.botforge.data.Config.termChosen && !ready)
    }
    // 用户已选过「跳过」却想在原页面继续装时，需要一个能重新打开选择页的入口。
    var rechoose by remember { mutableStateOf(false) }
    // 「跳过」真正的语义是：不要容器，直接用 Android 本机的 sh。
    // 以前跳过只是把 termMode 写成 2，页面仍停在「未就绪」分支，
    // 于是用户点完看不出任何变化——像是按钮坏了。
    var skipped by remember { mutableStateOf(com.ajx.botforge.data.Config.termMode == 2) }

    // ---------- 会话 ----------
    var session by remember { mutableStateOf<TerminalSession?>(null) }
    var running by remember { mutableStateOf(false) }
    // 非空时显示风险确认面板：重开会话会杀掉正在运行的进程。
    var restartSpec by remember { mutableStateOf<RiskConfirmSpec?>(null) }
    val lines = remember { mutableStateListOf<String>() }
    // 当前未换行的半行缓冲。终端输出经常在句子中间分块，直接按块入列表会
    // 把一句话拆成多行，必须等收到换行再落行。
    var pending by remember { mutableStateOf(StringBuilder()) }
    var input by remember { mutableStateOf("") }

    val listState = rememberLazyListState()

    /** 把一块输出并入行列表。 */
    fun feed(chunk: String) {
        val sb = pending
        for (ch in chunk) {
            when (ch) {
                '\n' -> {
                    lines += sb.toString()
                    sb.setLength(0)
                    if (lines.size > 2000) {
                        // 上限保护：内存里只留最近两千行，避免长会话把堆吃满。
                        repeat(lines.size - 2000) { lines.removeAt(0) }
                    }
                }
                '\r' -> {
                    // 回车回到行首。若后面紧跟换行，两者合并即普通换行；
                    // 单独出现时代表覆盖当前行，这里按清空处理。
                    sb.setLength(0)
                }
                '\u0007' -> Unit // 响铃，忽略
                else -> if (ch.code >= 32 || ch == '\t') sb.append(ch)
            }
        }
        // 行数变化后滚到底部。
        scope.launch {
            if (lines.isNotEmpty()) listState.animateScrollToItem(lines.size - 1)
        }
    }

    /** 启动会话。 */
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

    /** 关掉旧会话并立刻开新的；确认面板与「未运行直接启动」都走这里。 */
    fun restart() {
        session?.close()
        session = null
        running = false
        start()
    }

    /** 解包 rootfs。 */
    fun unpack() {
        if (unpacking) return
        // 关键：上一次留下的 "缺少组件" 必须清掉，否则它会把进度条整块盖住，
        // 用户点「安装」看起来就是毫无反应。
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
                // 用真实的失败原因，而不是笼统的「解包失败」：
                // 软链接失败、条目数不足、缺哪个关键文件都会写在这里。
                failure = TerminalEnvironment.lastError() ?: Txt.TERM_UNPACK_FAILED
            }
        }
    }

    // 进入页面时不再无条件解包：
    //  - 用户已选「内置 Termux」且未就绪 → 开始解包
    //  - 用户已跳过 → 什么都不做
    //  - 还没选 → 弹选择页（showChooser）
    LaunchedEffect(Unit) {
        // 原生组件齐全与否不该变成用户面前的死路：
        // 缺了就从 assets 兜底恢复，恢复不了再给明确提示。
        // 以前这里无条件 failure = TERM_NO_BINARY，而 failure 又没有
        // 任何清除路径，于是哪怕环境早就正常，界面也一直挂在报错上。
        val binariesOk = withContext(Dispatchers.IO) {
            TerminalEnvironment.hasBinaries(context)
        }
        if (!binariesOk) {
            failure = Txt.TERM_NO_BINARY
        } else if (!ready && com.ajx.botforge.data.Config.termMode == 1) {
            unpack()
        }
    }

    // 离开页面时结束会话，避免残留进程。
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
                session?.close()
                session = null
                onBack()
            }
        )

        when {
            // ---------- 用户还没选过：先问，不擅自安装 ----------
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
            // ---------- 解包中：进度优先显示 ----------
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
            // ---------- 已跳过：直接给本机终端，不再纠缠容器 ----------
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
            // ---------- 未就绪：说明原因，并且永远给出可点的下一步 ----------
            // 以前 failure 是个死胡同：只把文字摆出来，没有任何按钮，
            // 而它又排在「解包中」前面，于是点「安装」看不出任何反应。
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

            // ---------- 终端 ----------
            else -> Column(modifier = Modifier.fillMaxSize()) {
                // 输出区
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
                                    // 最后一行补上未换行的半行内容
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

                // 快捷键条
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

                // 输入栏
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

                // 操作栏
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
}

/**
 * 剔除 ANSI 转义序列。
 *
 * 终端程序会输出 SGR 颜色、光标移动、清屏等控制序列，纯文本渲染时这些字节
 * 会显示成 `[32m` 一类乱码。这里按 CSI / OSC 两类前缀做状态机剔除，
 * 同时丢弃除 `\n \r \t` 之外的控制字符。
 */
internal fun stripAnsi(raw: String): String {
    val out = StringBuilder(raw.length)
    var i = 0
    while (i < raw.length) {
        val ch = raw[i]
        if (ch == '\u001b' && i + 1 < raw.length) {
            when (raw[i + 1]) {
                '[' -> {
                    // CSI: ESC [ 参数 终止字符(0x40..0x7E)
                    var j = i + 2
                    while (j < raw.length && raw[j].code !in 0x40..0x7E) j++
                    i = (j + 1).coerceAtMost(raw.length)
                    continue
                }
                ']' -> {
                    // OSC: ESC ] ... 以 BEL 或 ESC \ 结束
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

/**
 * 终端环境选择页。
 *
 * 参考 Operit 的设计：终端是「可选能力」，先把选项摆清楚，由用户决定装不装。
 * 直接自动解包会让用户不知道发生了什么，失败了也没处反馈。
 */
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
